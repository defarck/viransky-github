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

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import arena.core.Draft.Hero;
public final class Fighters extends Sasuke {
    static int index(Hero h){return h==Hero.BUTCHER?0:h==Hero.WARRIOR?3:h==Hero.ARCHER?6:-1;}
    final int base;
    Fighters(Hero h){base=index(h);}
    static final String[] names={"Вонь","Жратва","Хук","Вращение","Стальной выпад","Мастер меча","Инвиз","Рывок","Меткость"};
    static final String[] desc={"3 блока • 1 урона/с • себе 0,5","1 блок • 10 укусов • лечение 75%","13 чистого урона, притягивает и оглушает на 2,5 с","Два меча • 5 с без учёта брони","×1,5 урона сквозь броню","Мечи +14%","20 с • лук +35% • слепота 5 с","Рывок по направлению взгляда","Лук +15%"};
    static final int[] cdSec={0,25,30,30,20,-1,65,20,-1};
    static ItemStack item(int i){
        var t=Pain.model("fighter_"+i);Prizes.flag(t,"arena_sasuke");t.set(DataComponents.CUSTOM_NAME,c(names[i]));
        t.set(DataComponents.LORE,new ItemLore(List.of(c(desc[i]),c(cdSec[i]<0?"Пассивная":cdSec[i]==0?"Вкл / выкл":"КД "+cdSec[i]+" с"))));return t;
    }
    @Override void equip(ServerPlayer p){
        var inv=p.getInventory();
        for(int k=0;k<3;k++){
            var old=inv.getItem(9+k);inv.setItem(9+k,item(base+k));
            if(!old.isEmpty()&&!token(old)&&!inv.add(old))p.drop(old,false);
        }
        inv.setChanged();p.inventoryMenu.broadcastFullState();
    }
    static Fighters of(ServerPlayer p){
        var s=worlds.get(p.level().getServer());
        return s!=null&&s.ninja.get(p.getUUID()) instanceof Fighters f?f:null;
    }
    static float sword(ServerPlayer p){
        var f=of(p);return f!=null&&f.base==3&&p.getMainHandItem().is(net.minecraft.tags.ItemTags.SWORDS)?1.14f:1;
    }
    static void arrow(Entity e){
        if(e instanceof AbstractArrow a&&a.getOwner() instanceof ServerPlayer p&&a.getWeaponItem()!=null&&a.getWeaponItem().is(Items.BOW)){
            var store=Shop.of(p);if(store!=null&&store.relic.shots>0&&store.relic.expiry>p.level().getServer().getTickCount()){store.relic.shots--;a.addTag("arena.magicBow");}if(store!=null&&store.count[11]>0)a.addTag("plume."+Math.min(2,a.getDeltaMovement().length()*2/3));var f=of(p);if(f!=null&&f.base==6)a.addTag(f.invis>0?"arena.blind":"arena.bow");
        }
    }
    public static float outgoing(DamageSource src,float damage){
        if(src.getDirectEntity() instanceof AbstractArrow arrow)for(String tag:arrow.entityTags())if(tag.startsWith("frostshot.")){
            try{return Float.parseFloat(tag.substring(10));}catch(NumberFormatException ignored){}
        }
        if(src.getDirectEntity() instanceof AbstractArrow a)return damage*(a.getOwner() instanceof ServerPlayer shooter?Winter.mult(shooter):1)*(a.entityTags().contains("arena.blind")?1.35f:a.entityTags().contains("arena.bow")?1.15f:1);
        if(src.getDirectEntity() instanceof ServerPlayer a&&melee(src))damage*=Winter.mult(a);
        return melee(src)&&src.getDirectEntity() instanceof ServerPlayer p?damage*sword(p):damage;
    }
    @Override int visual(){return invis>0?32:0;}
    int invis,spin,chew,flight,lock,dash,smell;
    LivingEntity eating,caught;
    Vec3 freeze,dir;
    boolean prior;
    Display.ItemDisplay hook,left,right;
    final List<Display.ItemDisplay> links=new ArrayList<>();
    final Set<UUID> pierced=new HashSet<>();
    boolean held(Entity e){return e==eating||e==caught;}
    void grab(LivingEntity e){
        freeze=e.position();
        if(e instanceof Mob m){prior=m.isNoAi();m.setNoAi(true);}
        e.stopUsingItem();
    }
    void release(){
        var q=eating!=null?eating:caught;
        if(q instanceof Mob m)m.setNoAi(prior);
        eating=caught=null;chew=lock=0;
    }
    void chainOff(){Duo.discard(hook);hook=null;links.forEach(Entity::discard);links.clear();}
    @Override void clear(){
        super.clear();release();chainOff();Duo.discard(left);Duo.discard(right);left=right=null;
        invis=spin=dash=smell=flight=0;pierced.clear();
    }
    static void move(LivingEntity q,Vec3 v){
        if(q instanceof ServerPlayer user)hold(user,v);else{q.setDeltaMovement(Vec3.ZERO);q.setPos(v);}
    }
    @Override int cast(Session s,ServerPlayer p,int k){
        if(k<0||k>=3||!combat(s,p)||eating!=null||Duo.stunned(s,p))return 0;
        int now=s.server.getTickCount(),j=base+k;
        if(cdSec[j]<0||cd(k,now)>0)return 0;
        var v=p.getLookAngle();var pos=p.getEyePosition();
        switch(j){
            case 0->{smell=smell==0?1:0;p.sendSystemMessage(c(smell==0?"Вонь выключена":"Вонь включена"),true);}
            case 1->{
                if(caught!=null&&lock==0||hook!=null)return 0;
                var q=p.level().getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(1),e->enemy(s,p,e)&&p.hasLineOfSight(e)&&e.distanceToSqr(p)<=1.0001)
                    .stream().min(Comparator.comparingDouble(e->e.distanceToSqr(p))).orElse(null);
                if(q==null){p.sendSystemMessage(c("Подойди к цели на 1 блок"),true);return 0;}
                if(Wards.block(q))break;release();eating=q;grab(q);Winter.audio(p,"feast");anchor=p.position();chew=Shop.duration(q,100);p.stopUsingItem();
            }
            case 2->{hook=Pain.display(p,"hook",pos,v);if(hook==null)return 0;flight=24;dir=v.scale(1.15);}
            case 3->{
                left=Pain.display(p,"blade",pos,v);right=Pain.display(p,"blade",pos,v);
                if(left==null||right==null){Duo.discard(left);Duo.discard(right);return 0;}
                spin=100;Winter.audio(p,"sword_spin");
            }
            case 4,7->{if(j==4)Winter.audio(p,"lunge");dir=v.scale(1.2);dash=5;pierced.clear();}
            case 6->{Winter.audio(p,"invis");invis=400;p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,400,0,false,false));}
        }
        until[k]=now+Relics.cd(p,cdSec[j]);s.sync(p,false);return 1;
    }
    void bite(Session s,ServerPlayer p,LivingEntity q){
        if(Wards.frozen(q)||Wards.protectedByClock(q)){release();return;}
        if(q instanceof ServerPlayer target&&Core.revivalProtected(target))return;
        float before=q.getHealth();
        q.setHealth(Math.max(0,before-Core.revivalDamage(p.damageSources().playerAttack(p),1)));
        float n=Math.max(0,before-q.getHealth());
        p.level().sendParticles(ParticleTypes.CRIT,q.getX(),q.getY()+.8,q.getZ(),14,.22,.25,.22,.05);
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        p.setHealth(Math.min(p.getMaxHealth(),p.getHealth()+.75f*n));
        if(q.getHealth()<=0&&q instanceof ServerPlayer u&&s.waves.duel(u)&&!s.waves.fight.lethal){
            s.waves.fight.recordDamage(u,p,n);release();u.setHealth(u.getMaxHealth());s.waves.fight.finish(s,u.getUUID());return;
        }
        Shop.reflect(q,p,n);
        if(q.getHealth()<=0){release();q.die(p.damageSources().indirectMagic(p,p));}
    }
    void chain(Session s,ServerPlayer p){
        var w=p.level();var from=hook.position();
        if(caught==null){
            var next=from.add(dir);var q=ray(s,p,from,next,.27);
            if(q!=null){if(Wards.block(q)){Winter.audio(p,"hook_miss");chainOff();return;}
                Winter.audio(p,"hook_hit");ArenaEffects.pure(s,p,q,13);
                if(!combat(s,p)||!enemy(s,p,q)){chainOff();return;}caught=q;grab(q);}
            else if(--flight<=0||w.clip(new ClipContext(from,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()!=HitResult.Type.MISS){Winter.audio(p,"hook_miss");chainOff();return;}
            else hook.setPos(next);
        }
        if(caught!=null){
            var q=caught;var diff=p.position().subtract(q.position());
            if(!enemy(s,p,q)||diff.length()>35){chainOff();release();return;}
            var dest=q.position().add(diff.normalize().scale(Math.min(1.25,Math.max(0,diff.length()-.8))));
            if(w.getBlockCollisions(q,q.getBoundingBox().move(dest.subtract(q.position()))).iterator().hasNext()){chainOff();release();return;}
            move(q,dest);hook.setPos(q.getEyePosition());
            if(dest.distanceTo(p.position())<=.85){chainOff();lock=Shop.duration(caught,50);freeze=dest;return;}
        }
        var start=p.getEyePosition().add(0,-.35,0);var delta=hook.position().subtract(start);
        int n=Math.min(32,(int)(delta.length()/1.0));
        while(links.size()>n)links.remove(links.size()-1).discard();
        for(int i=0;i<n;i++){
            var pt=start.add(delta.scale((i+1.)/(n+1)));
            if(i==links.size()){var link=Pain.display(p,"chain",pt,delta);if(link==null)break;links.add(link);}
            links.get(i).setPos(pt);
        }
    }
    @Override void tick(Session s,ServerPlayer p){
        if(!combat(s,p)){clear();return;}
        var w=p.level();
        if(invis>0)invis--;
        if(Duo.stunned(s,p)){release();chainOff();dash=0;}
        if(eating!=null){
            var q=eating;if(!enemy(s,p,q)){release();return;}
            hold(p,anchor);move(q,freeze);q.stopUsingItem();p.stopUsingItem();
            if(--chew%10==0)bite(s,p,q);
            if(chew<=0)release();return;
        }
        if(hook!=null)chain(s,p);
        if(lock>0){if(!enemy(s,p,caught)||--lock==0)release();else move(caught,freeze);}
        if(smell>0){
            if(smell%3==1)w.sendParticles(ParticleTypes.SNEEZE,p.getX(),p.getY()+.8,p.getZ(),22,1.25,.5,1.25,.005);
            if(++smell>20){
                smell=1;
                for(var e:w.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(3),e->enemy(s,p,e)&&e.distanceToSqr(p)<=9))magic(p,e,1);
                if(combat(s,p)){
                    var velocity=p.getDeltaMovement();
                    int old=p.invulnerableTime;p.invulnerableTime=0;try{p.hurtServer(w,p.damageSources().magic(),.5f);}finally{p.invulnerableTime=old;p.setDeltaMovement(velocity);p.hurtMarked=true;}
                }
            }
        }
        if(spin>0){
            double a=spin*Math.PI/10;
            var v=new Vec3(Math.sin(a)*2,0,Math.cos(a)*2);var center=p.position().add(0,1,0);
            left.setPos(center.add(v));right.setPos(center.subtract(v));
            left.setXRot(0);right.setXRot(0);left.setYRot(180-(float)Math.toDegrees(a));right.setYRot(left.getYRot()+180);
            if(spin%20==0)for(var e:w.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(3),e->enemy(s,p,e)&&e.distanceToSqr(p)<=9&&p.hasLineOfSight(e)))magic(p,e,(float)Traders.damage(p));
            if(--spin<=0){Duo.discard(left);Duo.discard(right);left=right=null;}
        }
        if(dash>0){
            dash--;
            for(int i=0;i<4;i++){
                var step=dir.scale(.25);
                if(w.getBlockCollisions(p,p.getBoundingBox().move(step)).iterator().hasNext()){dash=0;break;}
                hold(p,p.position().add(step));
                w.sendParticles(ParticleTypes.CLOUD,p.getX(),p.getY()+1,p.getZ(),3,.1,.2,.1,.02);
                if(base==3)for(var q:w.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(.65),e->enemy(s,p,e)&&p.hasLineOfSight(e)))
                    if(pierced.add(q.getUUID()))magic(p,q,1.5f*(float)Traders.damage(p));
            }
        }
    }
}
