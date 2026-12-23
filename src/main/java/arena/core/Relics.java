package arena.core;
import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.phys.Vec3;
import static arena.core.Core.*;
import static arena.core.Shop.*;
import static arena.core.Sasuke.*;
final class Relics {
    int shots,expiry,crush,life;
    boolean convert,splash;
    final Map<Mob,Integer> expires=new HashMap<>();
    final List<Mob> army=new ArrayList<>();
    final Map<Entity,Integer> arrows=new HashMap<>();
    final Map<LivingEntity,Integer> curse=new HashMap<>(),frost=new HashMap<>(),locks=new HashMap<>();
    final Map<LivingEntity,Mob> sheep=new HashMap<>();
    record Bolt(LivingEntity target,Display.ItemDisplay model,Vec3 velocity,Vec3 last,boolean tracking,int end){}
    final List<Bolt> bolts=new ArrayList<>();
    static boolean sure(DamageSource d){return d.getEntity() instanceof ServerPlayer p&&of(p)!=null&&of(p).count[46]>0;}
    static int cd(ServerPlayer p,int seconds){return seconds*(of(p)!=null&&of(p).count[57]>0?15:20);}
    static float regen(Session s,ServerPlayer p){
        for(var a:s.stores.values())if(a.relic.frost.containsKey(p))return .6f;
        return 1;
    }
    static void transfer(Session s,UUID loser,Collection<UUID> ids){
        if(loser==null)return;
        var p=s.player(loser);var a=s.stores.get(loser);
        if(p==null||a==null||a.count[51]==0)return;
        for(var uid:ids)if(!uid.equals(loser)){
            var q=s.player(uid);if(q==null)return;
            var b=s.shop(uid);
            int free=0;for(int j=0;j<36;j++)if(q.getInventory().getItem(j).isEmpty())free++;
            if(free<a.count[51]){note(q,"Нет места для Меча богов");return;}
            for(int j=0;j<a.count[51];j++)q.getInventory().add(Shop.icon(51));
            for(int j=0;j<=40;j++)if(key(p.getInventory().getItem(j))==51)p.getInventory().setItem(j,ItemStack.EMPTY);
            b.count[51]+=a.count[51];b.used+=a.count[51];a.used-=a.count[51];a.count[51]=0;a.relic.convert=false;
            a.apply(p);b.apply(q);note(q,"Получен Меч богов");return;
        }
    }
    LivingEntity near(Session s,ServerPlayer p,LivingEntity origin){
        return p.level().getEntitiesOfClass(LivingEntity.class,origin.getBoundingBox().inflate(48),e->enemy(s,p,e)&&origin.hasLineOfSight(e)).stream().min(Comparator.comparingDouble(e->origin.distanceToSqr(e))).orElse(null);
    }
    boolean use(Session s,ServerPlayer p,int k,int now){
        var w=p.level();
        switch(k){
            case 43->{shots=4;expiry=now+120;}

            case 51->{convert=!convert;note(p,convert?"Магический урон":"Физический урон");}
            case 53->{var e=near(s,p,p);if(e==null)return false;var start=p.getEyePosition();var dir=e.getEyePosition().subtract(start).normalize();
                var ball=Pain.display(p,"dart",start,dir);if(ball==null)return false;
                ball.getSlot(0).set(new ItemStack(net.minecraft.world.item.Items.SNOWBALL));
                bolts.add(new Bolt(e,ball,dir,e.position(),true,now+80));}
            case 55->{
                var spawned=new ArrayList<Mob>();
                for(var name:List.of("zombified_piglin","skeleton")){
                    var m=Spawns.build(w,name).getFirst();m.setNoAi(true);m.setPersistenceRequired();m.addTag("arena.helper");m.addTag("owner."+p.getUUID());
                    m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(of(p).best(55)*summon(p)*(name.equals("skeleton")?80+.5*p.getMaxHealth():120+.7*p.getMaxHealth()));m.setHealth(m.getMaxHealth());
                    if(!ArenaEffects.place(p,m,spawned.size())||!w.addFreshEntity(m)){spawned.forEach(Entity::discard);return false;}
                    spawned.add(m);
                }
                for(var m:spawned){army.add(m);expires.put(m,now+600);}life=600;
            }
            case 56->{
                var v=p.getEyePosition();var e=ray(s,p,v,v.add(p.getLookAngle().scale(5)),.1);
                if(e==null||Duo.stunned(s,e))return false;if(Wards.block(e))return true;
                var m=EntityTypes.SHEEP.create(w,EntitySpawnReason.COMMAND);if(m==null)return false;
                m.setNoAi(true);m.setInvulnerable(false);m.setNoGravity(true);m.setPos(e.position());m.addTag("arena.construct");
                m.getAttribute(Attributes.SCALE).setBaseValue(1.0);if(!w.addFreshEntity(m))return false;
                var oldSheep=sheep.put(e,m);if(oldSheep!=null)oldSheep.discard();locks.put(e,now+duration(e,50));mod(e,Attributes.MOVEMENT_SPEED,id("hex"),-.8);
                e.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,duration(e,50),0,false,false));
            }
            default->{return false;}
        }
        return true;
    }
    void wipe(){army.forEach(Entity::discard);army.clear();expires.clear();arrows.keySet().forEach(Entity::discard);arrows.clear();}
    void unlock(LivingEntity e){
        var m=sheep.remove(e);if(m!=null)m.discard();
        mod(e,Attributes.MOVEMENT_SPEED,id("hex"),0);
    }
    void clear(){
        wipe();for(var b:bolts)b.model.discard();bolts.clear();shots=0;
        for(var e:locks.keySet())unlock(e);locks.clear();
        for(var e:frost.keySet())mod(e,Attributes.MOVEMENT_SPEED,id("king"),0);
        frost.clear();curse.clear();
    }
    void tick(Session s,ServerPlayer p){
        int now=s.server.getTickCount();var w=p.level();
        curse.values().removeIf(t->t<=now);
        frost.entrySet().removeIf(x->{if(x.getValue()>now)return false;mod(x.getKey(),Attributes.MOVEMENT_SPEED,id("king"),0);return true;});
        locks.entrySet().removeIf(x->{
            var e=x.getKey();
            if(x.getValue()<=now||!e.isAlive()){unlock(e);return true;}
            if(sheep.containsKey(e))sheep.get(e).setPos(e.position());else e.setDeltaMovement(Vec3.ZERO);
            return false;
        });
        for(var b:List.copyOf(bolts)){
            bolts.remove(b);
            var e=b.target;var v=b.model.position();
            if(now>=b.end||!enemy(s,p,e)||b.model.isRemoved()){b.model.discard();continue;}
            var delta=e.getEyePosition().subtract(v);
            var shift=e.position().subtract(b.last);
            boolean tracking=b.tracking&&shift.lengthSqr()<4&&shift.cross(b.velocity).lengthSqr()<.64;
            var dir=tracking?delta.normalize():b.velocity;
            var next=v.add(dir.scale(1.1));
            var wall=w.clip(new net.minecraft.world.level.ClipContext(v,next,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,p));
            var box=e.getBoundingBox().inflate(.15);
            if(box.contains(v)||box.clip(v,wall.getLocation()).isPresent()){
                b.model.discard();if(!Wards.block(e))magic(p,e,(float)(20*of(p).best(53)));
            }else if(wall.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)b.model.discard();
            else{b.model.setPos(next);bolts.add(new Bolt(e,b.model,dir,e.position(),tracking,b.end));}
        }
        arrows.entrySet().removeIf(x->{if(x.getValue()<=now)x.getKey().discard();return x.getKey().isRemoved();});
        if(life<=0)return;
        if(--life==0){wipe();return;}
        for(var m:List.copyOf(army)){
            if(!m.isAlive()||now>=expires.getOrDefault(m,0)){m.discard();army.remove(m);expires.remove(m);continue;}
            ArenaEffects.ground(m);if(Duo.stunned(s,m))continue;
            var e=near(s,p,m);if(e==null)continue;
            var v=e.getEyePosition().subtract(m.getEyePosition());boolean bow=m.getType()==EntityTypes.SKELETON;
            float yaw=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
            m.setYRot(yaw);m.setYHeadRot(yaw);m.yBodyRot=yaw;m.setXRot((float)-Math.toDegrees(Math.atan2(v.y,v.horizontalDistance())));
            if(bow&&v.length()<=14){
                var side=new Vec3(-v.z,0,v.x).normalize().scale(life%80<40?.09:-.09);
                m.move(MoverType.SELF,side.add(v.horizontal().normalize().scale(v.length()<5?-.12:v.length()>10?.12:0)));
            }
            if(v.length()>(bow?14:1.8)){
                m.move(MoverType.SELF,v.horizontal().normalize().scale(bow?.2205:.21));if(m.horizontalCollision&&m.onGround())m.setDeltaMovement(0,.45,0);
            }else if(life%20==0){
                if(!bow){
                    if(e.hurtServer(w,m.damageSources().mobAttack(m),(float)((5+.35*Traders.damage(p))*summon(p)*of(p).best(55))))e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,20,0));
                }else{
                    var arrow=EntityTypes.ARROW.create(w,EntitySpawnReason.COMMAND);if(arrow==null)continue;
                    arrow.setOwner(m);arrow.setPos(m.getEyePosition());var aim=v.add(0,.025*Math.pow(v.length()/1.6,2),0);
                    arrow.shoot(aim.x,aim.y,aim.z,1.6f,0);
                    arrow.addTag("frostshot."+((7+.45*Traders.damage(p))*summon(p)*of(p).best(55)));if(w.addFreshEntity(arrow))arrows.put(arrow,now+40);
                }
            }
        }
    }
    static void fallen(LivingEntity e,DamageSource d){
        if(e.getType()!=EntityTypes.SKELETON||!(e.level() instanceof ServerLevel w)||!(d.getEntity() instanceof LivingEntity killer))return;
        var s=worlds.get(w.getServer());if(s==null)return;
        for(var x:s.stores.entrySet())if(x.getValue().relic.army.remove(e)){
            var p=s.player(x.getKey());if(p!=null&&enemy(s,p,killer))magic(p,killer,(float)(45*x.getValue().best(55)));return;
        }
    }
    void hit(Shop a,ServerPlayer p,LivingEntity e,DamageSource d,float n){
        var s=worlds.get(p.level().getServer());if(s==null||splash)return;
        int now=s.server.getTickCount();var c=a.count;
        if(d.is(DamageTypes.INDIRECT_MAGIC)||d.is(DamageTypes.MAGIC)){if(c[54]>0)p.setHealth(p.getHealth()+n*a.drainMagic());return;}
        if(!physical(d))return;
        if(Wards.protectedByClock(e))return;
        if(c[42]>0)curse.put(e,now+duration(e,100));
        if(c[45]>0){frost.put(e,now+duration(e,60));mod(e,Attributes.MOVEMENT_SPEED,id("king"),-.18);}
        if(c[49]>0&&crush<=now&&p.getRandom().nextFloat()<.09f&&!Duo.stunned(s,e)){
            Winter.audio(e,"crush");crush=now+30;locks.put(e,now+duration(e,10));mod(e,Attributes.MOVEMENT_SPEED,id("hex"),-1);
            secondary(p,e,5);
        }
    }
    void cleave(Shop a,ServerPlayer p,LivingEntity e,float n){
        if(splash||n<=0||Wards.muted(p))return;
        var s=worlds.get(p.level().getServer());if(s==null||!combat(s,p))return;
        float f=a.cleaveRate();
        if(f>0)for(var q:p.level().getEntitiesOfClass(LivingEntity.class,e.getBoundingBox().inflate(2.5),q->q!=e&&q.distanceToSqr(e)<=6.25&&enemy(s,p,q))){
            secondary(p,q,n*f);
            p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,q.getX(),q.getY()+.8,q.getZ(),1,0,0,0,0);
        }
    }
    void secondary(ServerPlayer p,LivingEntity q,float n){
        int old=q.invulnerableTime;q.invulnerableTime=0;splash=true;
        try{q.hurtServer(p.level(),p.damageSources().playerAttack(p),n);}finally{splash=false;q.invulnerableTime=old;}
    }
}
