package arena.core;

import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.*;
import static arena.core.Core.*;

final class Pain extends Sasuke {
    static final String[] names={"Прутья","Призыв адаптера","Шинра Тенсей"};
    static final String[] summons={"Оранжевый • Натиск","Синий • Двойной выстрел","Каменный тотем","Чёрный • Поглощение"};
    static final int[] cooldown={25,45,100};
    static ItemStack model(String id){
        var t=new ItemStack(Items.PAPER);
        t.set(DataComponents.ITEM_MODEL,Identifier.parse("arenacore:"+id));
        return t;
    }
    static ItemStack item(int i){
        var t=model("pain_"+i);
        Prizes.flag(t,"arena_sasuke");t.set(DataComponents.CUSTOM_NAME,c(names[i]));
        t.set(DataComponents.LORE,new ItemLore(List.of(c(new String[]{"5 маг. урона • Слабость II и замедление II на 15 с","Один из четырёх случайных помощников","Подъём на 5 блоков • 2,5 с • Радиус 12 блоков"}[i]),c("КД "+cooldown[i]+" с"))));
        return t;
    }
    @Override void equip(ServerPlayer p){
        var inv=p.getInventory();
        for(int i=0;i<3;i++){
            var old=inv.getItem(9+i);inv.setItem(9+i,item(i));
            if(!old.isEmpty()&&!token(old)&&!inv.add(old))p.drop(old,false);
        }
        inv.setChanged();p.inventoryMenu.broadcastFullState();
    }
    @Override int cd(int slot,int now){return slot<3?Math.max(0,(until[slot]-now+19)/20):0;}
    final List<Pain> extras=new ArrayList<>();
    int castTime,kind,attack,landing;
    boolean gravity;
    ServerPlayer caster;
    Mob helper;
    Display.ItemDisplay statue;
    LivingEntity attached;
    record Shot(Display.ItemDisplay display,Vec3 speed,boolean rod,int life){}
    final List<Shot> flying=new ArrayList<>();
    static Display.ItemDisplay display(ServerPlayer p,String model,Vec3 at,Vec3 v){
        var entity=EntityTypes.ITEM_DISPLAY.create(p.level(),EntitySpawnReason.COMMAND);
        if(entity==null)return null;
        entity.getSlot(0).set(model(model));entity.setNoGravity(true);
        entity.snapTo(at.x,at.y,at.z,(float)Math.toDegrees(Math.atan2(-v.x,v.z)),(float)-Math.toDegrees(Math.atan2(v.y,v.horizontalDistance())));
        entity.addTag("arena.construct");
        return p.level().addFreshEntity(entity)?entity:null;
    }
    boolean shoot(ServerPlayer p,Vec3 start,Vec3 direction,boolean rod){
        var v=direction.normalize().scale(rod?1.55:1.25);
        var obj=display(p,rod?"rod":"dart",start,v);
        if(obj==null)return false;
        flying.add(new Shot(obj,v,rod,25));return true;
    }
    void removeHelper(){
        if(helper!=null){helper.stopRiding();helper.discard();helper=null;}
        if(statue!=null){statue.discard();statue=null;}
        attached=null;
    }
    boolean summon(ServerPlayer p){
        int pick=p.getRandom().nextInt(4);
        var w=p.level();var m=EntityTypes.HUSK.create(w,EntitySpawnReason.COMMAND);
        if(m==null)return false;
        m.setBaby(false);m.setNoAi(true);m.setPersistenceRequired();m.setSilent(true);
        m.addTag("arena.helper");m.addTag("owner."+p.getUUID());
        m.setCustomName(c(summons[pick]));m.setCustomNameVisible(true);
        float hp=Shop.summon(p)*p.getMaxHealth()/3f;
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);m.setHealth(hp);
        if(!ArenaEffects.place(p,m,0))return false;
        if(pick==2){m.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,-1,0,false,false));m.setInvisible(true);m.setCustomNameVisible(false);m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);}
        else{
            int color=pick==0?0xff6707:pick==1?0x167dff:0x121019;
            for(var part:List.of(Items.LEATHER_HELMET,Items.LEATHER_CHESTPLATE,Items.LEATHER_LEGGINGS,Items.LEATHER_BOOTS)){
                var t=new ItemStack(part);t.set(DataComponents.DYED_COLOR,new DyedItemColor(color));
                t.set(DataComponents.UNBREAKABLE,net.minecraft.util.Unit.INSTANCE);
                m.setItemSlot(t.get(DataComponents.EQUIPPABLE).slot(),t);
            }
            if(pick==1)m.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BOW));
            if(pick==3)m.addEffect(new MobEffectInstance(MobEffects.SPEED,999999,1));
        }
        if(!w.addFreshEntity(m))return false;
        removeHelper();helper=m;kind=pick;attack=0;
        if(kind==2){statue=display(p,"totem",m.position().add(0,.95,0),new Vec3(0,0,1));if(statue==null){removeHelper();return false;}}
        return true;
    }
    @Override int cast(Session s,ServerPlayer p,int slot){
        if(slot>=3||!combat(s,p)||castTime>0)return 0;
        int now=s.server.getTickCount();
        if(cd(slot,now)>0){p.sendSystemMessage(c("КД "+cd(slot,now)+" с"),true);return 0;}
        if(slot==0&&!shoot(p,p.getEyePosition(),p.getLookAngle(),true))return 0;
        if(slot==0)Winter.audio(p,"rod");
        if(slot==1&&helper!=null&&helper.isAlive()){
            var extra=new Pain();if(!extra.summon(p))return 0;extras.add(extra);
            until[slot]=now+Relics.cd(p,cooldown[slot]);s.sync(p,false);return 1;
        }
        if(slot==1&&!summon(p)){p.sendSystemMessage(c("Нет свободного места для призыва"),true);return 0;}
        if(slot==2){
            if(!p.level().noCollision(p,p.getBoundingBox().expandTowards(0,5,0))){p.sendSystemMessage(c("Над головой нужно 5 свободных блоков"),true);return 0;}
            anchor=p.position();castTime=50;caster=p;gravity=p.isNoGravity();p.setNoGravity(true);
            p.level().playSound(null,p.getX(),p.getY(),p.getZ(),SoundEvent.createVariableRangeEvent(Identifier.parse("arenacore:shinra")),SoundSource.PLAYERS,1.1f,1f);
        }
        until[slot]=now+Relics.cd(p,cooldown[slot]);p.sendSystemMessage(c(slot==1?summons[kind]:names[slot]),true);s.sync(p,false);return 1;
    }
    void release(){
        if(caster!=null){caster.setNoGravity(gravity);caster.fallDistance=0;caster=null;}
        castTime=0;
    }
    @Override void clear(){
        super.clear();extras.forEach(Pain::clear);extras.clear();release();landing=0;removeHelper();
        for(var f:flying)f.display.discard();flying.clear();
    }
    void strike(Session s,ServerPlayer p){
        var w=p.level();
        double power=Traders.damage(p);
        for(var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(anchor,anchor).inflate(12),q->enemy(s,p,q))){
            double distance=e.position().distanceTo(anchor);
            if(distance<=12)magic(p,e,(float)power*HeroRules.radius(distance));
        }
        for(int r=2;r<=12;r+=2)for(int i=0;i<48;i++){
            double a=i*Math.PI/24;
            w.sendParticles(ParticleTypes.CLOUD,anchor.x+r*Math.sin(a),anchor.y+.45,anchor.z+r*Math.cos(a),1,0,.2,0,.02);
        }
    }
    void wisp(ServerPlayer p,Mob h){
        p.level().sendParticles(ParticleTypes.HAPPY_VILLAGER,h.getX(),h.getY()+1.5,h.getZ(),12,1,.4,1,.02);
    }
    void assist(Session s,ServerPlayer p){
        var h=helper;
        if(Duo.stunned(s,h))return;
        if(h==null)return;
        if(!h.isAlive()||h.level()!=p.level()){removeHelper();return;}
        if(attached==null)ArenaEffects.ground(h);
        if(kind==2){
            h.setInvisible(true);
            statue.setPos(h.position().add(0,.95,0));
            if(h.distanceToSqr(p)<=9&&s.server.getTickCount()%20==0){p.heal(1);wisp(p,h);}
            return;
        }
        var q=attached!=null&&enemy(s,p,attached)?attached:p.level().getEntitiesOfClass(LivingEntity.class,h.getBoundingBox().inflate(48),e->enemy(s,p,e)).stream().min(Comparator.comparingDouble(e->e.distanceToSqr(h))).orElse(null);
        if(q==null){attached=null;return;}
        if(attack>0)attack--;
        var delta=q.position().subtract(h.position());
        float damage=Shop.summon(p)*(float)Traders.damage(p);
        h.setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));h.yHeadRot=h.yBodyRot=h.getYRot();
        if(kind==3&&q==attached){
            h.setPos(q.position().add(0,q.getBbHeight(),0));h.setDeltaMovement(Vec3.ZERO);h.fallDistance=0;
            if(attack==0){attack=10;magic(p,q,damage+(Shop.buff(h,2)?1:0));h.heal(damage);}
            return;
        }
        attached=null;
        if(kind==1&&delta.length()<22&&h.hasLineOfSight(q)){
            if(attack==0){
                attack=30;
                for(double side:new double[]{-.19,.19}){
                    var from=h.getEyePosition().add(side,0,0);
                    shoot(p,from,q.position().add(0,q.getBbHeight()*.55,0).subtract(from),false);
                }
            }
        }else if(kind!=1&&delta.length()<2.3&&h.hasLineOfSight(q)){
            if(kind==3){attached=q;h.setDeltaMovement(0,.55,0);attack=10;}
            else if(attack==0){
                attack=20;var v=delta.horizontal().normalize().scale(1.65);
                if(Wards.protectedByClock(q))return;q.push(v.x,.48,v.z);q.hurtMarked=true;magic(p,q,damage/2+(Shop.buff(h,2)?1:0));
            }
        }else{
            var v=delta.horizontal().normalize().scale(kind==3?.34:.24);
            h.move(MoverType.SELF,v);if(h.horizontalCollision&&h.onGround())h.setDeltaMovement(0,.45,0);
        }
    }
    @Override void tick(Session s,ServerPlayer p){
        if(!combat(s,p)){clear();return;}
        var w=p.level();
        if(castTime>0){
            hold(p,anchor.add(0,Math.min(5,(51-castTime)*.25),0));
            w.sendParticles(ParticleTypes.PORTAL,p.getX(),p.getY()+1,p.getZ(),8,.55,.8,.55,.08);
            if(--castTime==0){release();landing=40;strike(s,p);}
        }
        if(landing>0){p.fallDistance=0;if(p.onGround()||--landing==0)landing=0;}
        if(!combat(s,p)){clear();return;}
        for(var extra:List.copyOf(extras)){extra.tick(s,p);if(extra.helper==null&&extra.flying.isEmpty())extras.remove(extra);}
        assist(s,p);
        for(var it=flying.listIterator();it.hasNext();){
            var f=it.next();var at=f.display.position();var next=at.add(f.speed);
            var q=ray(s,p,at,next,.13);
            if(q!=null||f.life<=1||w.clip(new ClipContext(at,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()!=HitResult.Type.MISS){
                it.remove();f.display.discard();
                if(q!=null){
                    if(f.rod&&Wards.block(q))continue;if(f.rod){
                        q.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,300,1));
                        q.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,300,1));
                    }
                    magic(p,q,f.rod?5:Shop.summon(p)*(float)Traders.damage(p)/3+(Shop.buff(helper,2)?1:0));
                }
            }else{f.display.setPos(next);it.set(new Shot(f.display,f.speed,f.rod,f.life-1));}
        }
    }
}
