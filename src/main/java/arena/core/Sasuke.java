package arena.core;

import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ItemLore;
import static arena.core.Core.*;

class Sasuke {
    static final String[] titles={"3 томоэ","Сусано","Аматерасу","Проклятая печать","Колючие перья","Бочка","Молния","Возврат"};
    static final String[] help={"10 с • Скорость I, 50% уворота от мечей и стрел","20 с • −20% физ. урона спереди, −80% сзади","30 с • 1 чистого урона/с, огонь, замедление, слабость и темнота","Перейти во вторую форму","8 перьев • 1 маг. урона и иссушение I на 5 с","2 с защиты от физ. урона, затем отбрасывание и 15/10/5 маг. урона","3 удара • дополнительно ⅓ урона в виде магии","Вернуться в первую форму"};
    boolean alt;
    Vec3 anchor;
    static void hold(ServerPlayer p,Vec3 v){
        p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        if(p.position().distanceToSqr(v)>.00001)p.teleportTo(p.level(),v.x,v.y,v.z,Set.of(),p.getYRot(),p.getXRot(),true);
    }
    int dodge,ribs,wings,spread,charges;
    final int[] until=new int[7];
    final List<Feather> shots=new ArrayList<>();
    LivingEntity burn;
    int ends;
    record Feather(Vec3 pos,Vec3 speed,int life){}
    static ItemStack icon(int i){
        var t=new ItemStack(Items.PAPER);
        Prizes.flag(t,"arena_sasuke");
        t.set(DataComponents.ITEM_MODEL,Identifier.parse("arenacore:sasuke_"+i));
        t.set(DataComponents.CUSTOM_NAME,c(titles[i]));
        t.set(DataComponents.LORE,new ItemLore(List.of(c(help[i]),c("КД "+HeroRules.cooldown[i]+" с"))));
        return t;
    }
    static int binding(ItemStack t){
        if(!token(t))return -1;
        for(int i=0;i<5;i++)if(Prizes.has(t,"trio_"+i))return i;
        var model=t.get(DataComponents.ITEM_MODEL);
        if(model==null)return -1;
        String id=model.getPath();
        int k=Character.digit(id.charAt(id.length()-1),10);
        return k<0?-1:id.startsWith("fighter_")?k%3:k%4;
    }
    static boolean token(ItemStack t){return t.is(Items.PAPER)&&Prizes.has(t,"arena_sasuke");}
    void equip(ServerPlayer p){
        var inv=p.getInventory();
        var old=new ArrayList<ItemStack>();
        for(int i=0;i<4;i++){
            var t=inv.getItem(i+9);
            if(!t.isEmpty()&&!token(t))old.add(t);
            inv.setItem(i+9,icon(HeroRules.index(alt,i)));
        }
        for(var t:old)if(!inv.add(t)&&!t.isEmpty())p.drop(t,false);
        inv.setChanged();p.inventoryMenu.broadcastFullState();
    }
    int cd(int slot,int now){return slot>=4?0:Math.max(0,(until[HeroRules.timer(HeroRules.index(alt,slot))]-now+19)/20);}
    int visual(){return (alt?1:0)|(ribs>0?2:0)|(wings>0?4:0)|(spread>0?8:0)|(charges>0?16:0);}
    static boolean combat(Session s,ServerPlayer p){
        return s.waves.mobs.containsKey(p.getUUID())&&!s.waves.returns.containsKey(p.getUUID())||s.waves.duel(p)&&!s.waves.fight.frozen(p);
    }
    static boolean enemy(Session s,ServerPlayer p,LivingEntity e){
        if(e==p||!e.isAlive()||e.level()!=p.level())return false;
        if(e.entityTags().contains("arena.helper"))return s.waves.duel(p)&&!e.entityTags().contains("owner."+p.getUUID());
        if(e instanceof ServerPlayer q)return s.waves.duel(p)&&s.waves.duel(q)&&!s.waves.fight.frozen(p);
        var team=s.waves.mobs.get(p.getUUID());return team!=null&&team.contains(e);
    }
    static LivingEntity ray(Session s,ServerPlayer p,Vec3 start,Vec3 end,double margin){
        var w=p.level();
        var block=w.clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        double nearest=start.distanceToSqr(block.getLocation());
        LivingEntity found=null;
        for(var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(start,end).inflate(1),q->enemy(s,p,q))){
            var box=e.getBoundingBox().inflate(margin);
            var hit=box.clip(start,end);
            if(!box.contains(start)&&hit.isEmpty())continue;
            double d=box.contains(start)?0:start.distanceToSqr(hit.get());
            if(d<nearest){nearest=d;found=e;}
        }
        return found;
    }
    static void magic(ServerPlayer p,LivingEntity target,float amount){
        int old=target.invulnerableTime;target.invulnerableTime=0;
        try{target.hurtServer(p.level(),p.damageSources().indirectMagic(p,p),amount);}
        finally{target.invulnerableTime=old;}
    }
    int cast(Session s,ServerPlayer p,int slot){
        if(slot>=4||!combat(s,p))return 0;
        int now=s.server.getTickCount(),skill=HeroRules.index(alt,slot);
        if(cd(slot,now)>0){p.sendSystemMessage(c("КД "+cd(slot,now)+" с"),true);return 0;}
        switch(skill){
            case 0->{dodge=200;p.addEffect(new MobEffectInstance(MobEffects.SPEED,200,0));}
            case 1->ribs=400;
            case 2->{
                var start=p.getEyePosition();
                burn=ray(s,p,start,start.add(p.getLookAngle().scale(32)),.05);
                if(burn==null){p.sendSystemMessage(c("Наведи прицел на врага в пределах 32 блоков"),true);return 0;}
                if(Wards.block(burn)){burn=null;break;}Winter.audio(p,"blackfire");ends=Shop.duration(burn,600);burn.setRemainingFireTicks(ends);
                for(var effect:List.of(MobEffects.SLOWNESS,MobEffects.WEAKNESS,MobEffects.DARKNESS))
                    burn.addEffect(new MobEffectInstance(effect,600,0));
            }
            case 3,7->{alt=!alt;
                var inv=p.getInventory();
                for(int n=0;n<=40;n++){
                    int k=binding(inv.getItem(n));
                    if(k>=0)inv.setItem(n,icon(HeroRules.index(alt,k)));
                }
                var menu=p.containerMenu;int k=binding(menu.getCarried());
                if(k>=0)menu.setCarried(icon(HeroRules.index(alt,k)));
                menu.broadcastFullState();}
            case 4->{
                var r=p.getRandom();
                for(int j=0;j<8;j++){
                    var v=p.getLookAngle().add(r.nextGaussian()*.04,r.nextGaussian()*.04,r.nextGaussian()*.04);
                    shots.add(new Feather(p.getEyePosition(),v.normalize().scale(1.6),20));
                }
            }
            case 5->{wings=40;anchor=p.position();}
            case 6->{if(charges>0)return 0;charges=3;}
        }
        until[HeroRules.timer(skill)]=now+Relics.cd(p,HeroRules.cooldown[skill]);
        p.sendSystemMessage(c(titles[skill]),true);s.sync(p,false);return 1;
    }
    void clear(){
        dodge=ribs=wings=spread=charges=ends=0;shots.clear();burn=null;
    }
    void tick(Session s,ServerPlayer p){
        var w=p.level();
        if(alt&&s.server.getTickCount()%5==0)w.sendParticles(ParticleTypes.SMOKE,p.getX(),p.getY()+1,p.getZ(),2,.35,.5,.35,.005);
        if(!combat(s,p)){clear();return;}
        if(dodge>0)dodge--;if(ribs>0)ribs--;if(spread>0)spread--;
        if(wings>0)hold(p,anchor);
        if(wings>0&&--wings==0){
            spread=10;
            for(var q:w.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(6),e->enemy(s,p,e)&&e.distanceToSqr(p)<=36&&p.hasLineOfSight(e))){
                Vec3 delta=q.position().subtract(p.position());
                var v=delta.horizontal().normalize().scale(1.4);
                q.push(v.x,.55,v.z);q.hurtMarked=true;
                magic(p,q,HeroRules.blast(delta.length()));
            }
            s.sync(p,false);
        }
        if(burn!=null){
            if(!enemy(s,p,burn)||Wards.protectedByClock(burn)){burn=null;ends=0;}
            else{
                var target=burn;
                if(--ends%4==0)w.sendParticles(ParticleTypes.SQUID_INK,target.getX(),target.getY()+1,target.getZ(),3,.2,.35,.2,.015);
                if(ends%20==0&&!(target instanceof ServerPlayer q&&Core.revivalProtected(q))){
                    float before=target.getHealth();
                    target.setHealth(Math.max(0,before-Core.revivalDamage(p.damageSources().playerAttack(p),1)));
                    float lost=Math.max(0,before-target.getHealth());
                    if(target.getHealth()<=0&&target instanceof ServerPlayer q&&s.waves.duel(q)&&!s.waves.fight.lethal){
                        s.waves.fight.recordDamage(q,p,lost);q.setHealth(q.getMaxHealth());s.waves.fight.finish(s,q.getUUID());
                    }else{
                        Shop.reflect(target,p,lost);
                        if(target.getHealth()<=0)target.die(p.damageSources().indirectMagic(p,p));
                    }
                }
                if(ends==0)burn=null;
            }
        }
        for(var it=shots.listIterator();it.hasNext();){
            var f=it.next();var next=f.pos.add(f.speed);
            var q=ray(s,p,f.pos,next,.12);
            w.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM,Items.FEATHER),f.pos.x,f.pos.y,f.pos.z,1,0,0,0,0);
            for(int i=0;i<4;i++){
                var a=f.pos.add(f.speed.scale(i*.25));
                w.sendParticles(ParticleTypes.END_ROD,a.x,a.y,a.z,1,0,0,0,0);
            }
            if(q!=null){
                it.remove();if(Wards.block(q))continue;q.addEffect(new MobEffectInstance(MobEffects.WITHER,100,0));magic(p,q,1);
            }else if(f.life<=1||w.clip(new ClipContext(f.pos,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()!=HitResult.Type.MISS)it.remove();
            else it.set(new Feather(next,f.speed,f.life-1));
        }
    }
    static boolean melee(DamageSource d){
        return d.is(DamageTypes.MOB_ATTACK)||d.is(DamageTypes.MOB_ATTACK_NO_AGGRO)||d.is(DamageTypes.PLAYER_ATTACK)||d.is(DamageTypes.MACE_SMASH)||d.is(DamageTypes.SPEAR);
    }
    static boolean physical(DamageSource d){return melee(d)||d.is(DamageTypes.ARROW)||d.is(DamageTypes.TRIDENT)||d.is(DamageTypes.MOB_PROJECTILE);}
    boolean avoid(ServerPlayer p,DamageSource d){
        if(wings>0&&physical(d))return true;
        if(Relics.sure(d)||dodge<=0)return false;
        boolean sword=melee(d)&&d.getEntity() instanceof LivingEntity e&&e.getMainHandItem().is(net.minecraft.tags.ItemTags.SWORDS);
        if(!(sword||d.is(DamageTypes.ARROW))||!p.getRandom().nextBoolean())return false;
        p.level().sendParticles(ParticleTypes.PORTAL,p.getX(),p.getY()+1,p.getZ(),12,.3,.5,.3,.1);return true;
    }
    float protect(ServerPlayer p,DamageSource d,float damage){
        if(ribs<=0||!physical(d))return damage;
        var from=d.getSourcePosition();
        Vec3 dir=d.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile a?a.getDeltaMovement().scale(-1):from==null?Vec3.ZERO:from.subtract(p.position());
        return damage*HeroRules.shield(p.getLookAngle().horizontal().dot(dir.horizontal())<0);
    }
}
