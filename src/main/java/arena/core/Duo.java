package arena.core;
import net.minecraft.world.entity.ai.attributes.Attributes;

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

final class Duo extends Sasuke {
    int hidden;final boolean eye;
    Duo(boolean eye){this.eye=eye;}
    static final String[] name={"Паутина","Кокон и родство","Родство","Боевой паук","Иллюзия","Шаринган","Катун","Аматерасу"};
    static final String[] info={"3×3 • 1 маг. урона/с на 5 с","5% шанс стана на 5 с • −15% урона от пауков","−15% урона от пауков","45 с • ×3 ОЗ • ×2 урон","0,5 • невидимость и возврат ОЗ","1,5 • слепота II на 25 с","0,5 • 10 + 1,2 × макс. ОЗ","2,5 • чёрный огонь до смерти"};
    static final int[] cool={25,0,0,75,30,60,30,240};
    static ItemStack item(int j){
        var t=Pain.model("duo_"+j);Prizes.flag(t,"arena_sasuke");
        t.set(DataComponents.CUSTOM_NAME,c(name[j]));
        t.set(DataComponents.LORE,new ItemLore(List.of(c(info[j]),c(cool[j]==0?"Пассивная":"КД "+cool[j]+" с"))));return t;
    }
    @Override void equip(ServerPlayer p){
        var inv=p.getInventory();
        for(int k=0;k<(eye?4:3);k++){
            var old=inv.getItem(9+k);inv.setItem(9+k,item(eye?k+4:k==2?3:k));
            if(!old.isEmpty()&&!token(old)&&!inv.add(old))p.drop(old,false);
        }
        inv.setChanged();p.inventoryMenu.broadcastFullState();
    }
    record Trap(Vec3 pos,boolean ai,int end){}
    final Map<LivingEntity,Trap> traps=new HashMap<>();
    static boolean stunned(Session s,Entity e){
        if(e==null||s==null)return false;if(Wards.frozen(e)||s.ninja.get(e.getUUID()) instanceof Winter ice&&ice.casting>0)return true;
        for(var shop:s.stores.values())if(shop.relic.locks.containsKey(e))return true;
        for(var a:s.ninja.values())if(a instanceof Winter winter&&winter.locks.containsKey(e)||a instanceof Fighters f&&f.held(e)||a instanceof Duo d&&d.traps.containsKey(e))return true;
        return false;
    }
    static void hit(Session s,LivingEntity e,DamageSource d){
        if(s==null||!e.isAlive())return;
        if(d.getEntity()!=null&&d.getEntity().getType()==EntityTypes.ENDERMITE&&s.draft.members.contains(e.getUUID())){
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,60,0));
            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,60,0));
        }
        if(melee(d)&&d.getDirectEntity() instanceof ServerPlayer p&&s.ninja.get(p.getUUID()) instanceof Duo a&&!Wards.muted(p)&&!a.eye&&enemy(s,p,e))a.wrap(e,s);
    }
    void wrap(LivingEntity e,Session s){
        if(Wards.protectedByClock(e)||e.getRandom().nextFloat()>=.05||stunned(s,e))return;
        traps.put(e,new Trap(e.position(),e instanceof Mob m&&m.isNoAi(),s.server.getTickCount()+Shop.duration(e,100)));
        if(e instanceof Mob m)m.setNoAi(true);
        e.stopUsingItem();
    }
    static void free(LivingEntity e,Trap t){if(e instanceof Mob m)m.setNoAi(t.ai);}
    @Override float protect(ServerPlayer p,DamageSource d,float amount){
        if(!eye&&d.getEntity() instanceof LivingEntity m&&(m.getType()==EntityTypes.SPIDER||m.getType()==EntityTypes.CAVE_SPIDER||m.entityTags().contains("arena.weaver")||m.getClass().getSimpleName().toLowerCase(Locale.ROOT).contains("spider")))return amount*.85f;
        return amount;
    }
    final Map<Mob,Integer> pets=new HashMap<>();
    final List<Entity> silk=new ArrayList<>();
    int decay,step;
    ServerPlayer strained;
    void strain(ServerPlayer p,int lv){
        if(strained!=null&&step!=lv){
            for(var fx:List.of(MobEffects.BLINDNESS,MobEffects.WEAKNESS)){
                var old=strained.getEffect(fx);
                if(old!=null&&old.getAmplifier()==step-1&&old.getDuration()<=3&&!old.isVisible())strained.removeEffect(fx);
            }
        }
        step=lv;strained=lv>0?p:null;
        if(lv>0)for(var fx:List.of(MobEffects.BLINDNESS,MobEffects.WEAKNESS))p.addEffect(new MobEffectInstance(fx,3,lv-1,false,false));
    }
    void cleanWeb(){silk.forEach(Entity::discard);silk.clear();zones.clear();}
    void addWeb(ServerPlayer p,Vec3 pos){
        var v=ArenaEffects.floor(p,pos);if(v==null)return;
        var layer=Pain.display(p,"silk",v.add(0,.025,0),new Vec3(0,0,1));
        if(layer!=null){silk.add(layer);zones.add(v);}
    }
    int meter,reset,web,show,flight,idx,bats;
    final float[] history=new float[60];
    final List<Vec3> zones=new ArrayList<>();
    final List<Entity> flock=new ArrayList<>();
    final Set<LivingEntity> fire=new HashSet<>();
    Display.ItemDisplay gaze,ball;
    Vec3 speed;
    static void discard(Entity e){if(e!=null)e.discard();}
    @Override void clear(){
        super.clear();hidden=0;pets.keySet().forEach(Entity::discard);pets.clear();strain(null,0);cleanWeb();discard(gaze);discard(ball);ball=gaze=null;
        flock.forEach(Entity::discard);flock.clear();zones.clear();traps.forEach(Duo::free);traps.clear();
        fire.forEach(Entity::clearFire);fire.clear();meter=idx=web=bats=0;
    }
    @Override int cast(Session s,ServerPlayer p,int k){
        if(k<0||k>=4||!combat(s,p))return 0;
        int j=k+(eye?4:0),now=s.server.getTickCount();
        if(cool[j]==0||cd(k,now)>0)return 0;
        var w=p.level();var dir=p.getLookAngle();var start=p.getEyePosition();
        switch(j){
            case 0->{cleanWeb();addWeb(p,p.position());for(var pet:pets.keySet())if(pet.isAlive())addWeb(p,pet.position());if(zones.isEmpty())return 0;web=100;Winter.audio(p,"web");}
            case 3->{
                var m=EntityTypes.SPIDER.create(w,EntitySpawnReason.COMMAND);if(m==null)return 0;
                if(!ArenaEffects.place(p,m,pets.size()))return 0;m.setNoAi(true);m.setPersistenceRequired();m.addTag("arena.helper");m.addTag("owner."+p.getUUID());
                m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(p.getMaxHealth()*3*Shop.summon(p));m.setHealth(m.getMaxHealth());
                if(!w.addFreshEntity(m))return 0;pets.put(m,now+900);
            }
            case 4->{
                if(idx>0)p.setHealth(history[idx>=60?idx%60:0]);
                Winter.audio(p,"invis");p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,132,0,false,false));bats=60;hidden=132;for(var m:w.getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(80),e->e.getTarget()==p)){m.setTarget(null);m.getNavigation().stop();}
                for(int i=0;i<10;i++){
                    var b=EntityTypes.BAT.create(w,EntitySpawnReason.COMMAND);if(b==null)continue;
                    b.setPos(start);b.setSilent(true);b.setInvulnerable(true);b.setNoAi(true);b.setNoGravity(true);
                    b.setDeltaMovement(Math.cos(i*2.4)*.45,.08+i*.025,Math.sin(i*2.4)*.45);
                    if(w.addFreshEntity(b))flock.add(b);
                }
            }
            case 5->{
                var at=start.add(dir.scale(1.6));
                var facing=w.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(32),e->enemy(s,p,e)).stream().min(Comparator.comparingDouble(e->e.distanceToSqr(at))).map(e->e.getEyePosition().subtract(at)).orElse(dir);
                gaze=Pain.display(p,"gaze",at,facing);if(gaze==null)return 0;show=35;
                for(var q:w.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(32),e->enemy(s,p,e))){
                    var to=at.subtract(q.getEyePosition());
                    if(to.length()<=32&&q.getLookAngle().dot(to.normalize())>=.707&&w.clip(new ClipContext(q.getEyePosition(),at,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,q)).getType()==HitResult.Type.MISS)
                        q.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,500,1));
                }
            }
            case 6->{ball=Pain.display(p,"inferno",start,dir);if(ball==null)return 0;speed=dir.scale(.42);flight=90;}
            case 7->{var q=ray(s,p,start,start.add(dir.scale(32)),.05);if(q==null)return 0;Winter.audio(p,"eye_fire");if(!Wards.block(q))fire.add(q);}
        }
        if(eye){
            meter=HeroRules.strain(meter,now,reset,k);reset=now+160;decay=now+Math.max(1,160/meter);strain(p,meter/2);
        }
        until[k]=now+Relics.cd(p,cool[j]);s.sync(p,false);return 1;
    }
    @Override void tick(Session s,ServerPlayer p){
        if(!combat(s,p)){clear();return;}
        int now=s.server.getTickCount();var w=p.level();
        if(eye){
            if(hidden>0)hidden--;history[idx++%60]=p.getHealth();
            if(now>=reset)meter=0;
            else if(meter>1&&now>=decay){meter--;decay=now+Math.max(1,(reset-now)/meter);}
            strain(p,meter/2);
            if(bats>0&&--bats==0){flock.forEach(Entity::discard);flock.clear();}
            if(gaze!=null&&--show==0){discard(gaze);gaze=null;}
            for(var q:List.copyOf(fire)){
                if(Wards.protectedByClock(q)||!enemy(s,p,q)){fire.remove(q);q.clearFire();continue;}
                q.setRemainingFireTicks(40+now%20);
                w.sendParticles(ParticleTypes.SQUID_INK,q.getX(),q.getY()+.8,q.getZ(),5,.24,.45,.24,.01);
                if(now%20==0)magic(p,q,1);
            }
            if(ball!=null){
                var from=ball.position();var next=from.add(speed);
                var targets=w.getEntitiesOfClass(LivingEntity.class,new AABB(next,next).inflate(1.5),e->enemy(s,p,e));
                if(--flight<=0||w.clip(new ClipContext(from,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()!=HitResult.Type.MISS||!targets.isEmpty()){
                    discard(ball);ball=null;
                    for(var q:targets){if(Wards.protectedByClock(q))continue;q.setRemainingFireTicks(200);magic(p,q,HeroRules.katon(p.getMaxHealth()));}
                }else{ball.setPos(next);w.sendParticles(ParticleTypes.FLAME,next.x,next.y,next.z,12,.65,.65,.65,.02);}
            }
            return;
        }
        traps.entrySet().removeIf(a->{
            var e=a.getKey();var t=a.getValue();
            if(now>=t.end||!enemy(s,p,e)){free(e,t);return true;}
            if(e instanceof ServerPlayer q){hold(q,t.pos);q.stopUsingItem();}else{e.setPos(t.pos);e.setDeltaMovement(Vec3.ZERO);}
            w.sendParticles(ParticleTypes.CLOUD,e.getX(),e.getY()+.7,e.getZ(),4,.32,.45,.32,0);return false;
        });
        if(web>0){
            for(var v:List.copyOf(zones)){
                if(web%20==0)for(var q:w.getEntitiesOfClass(LivingEntity.class,new AABB(v.add(-1.5,-.2,-1.5),v.add(1.5,1,1.5)),e->enemy(s,p,e)))magic(p,q,1);
            }
            if(--web<=0)cleanWeb();
        }
        for(var m:List.copyOf(pets.keySet())){
            if(now>=pets.get(m)||!m.isAlive()){discard(m);pets.remove(m);continue;}
            petTick(s,p,m,now);
        }
    }
    void petTick(Session s,ServerPlayer p,Mob m,int now){
        var w=p.level();ArenaEffects.ground(m);
        if(stunned(s,m))return;
        var b=s.bonus.get(p.getUUID());if(now%20==0&&b!=null&&b.regen>0)m.heal(b.regen);
        var q=w.getEntitiesOfClass(LivingEntity.class,m.getBoundingBox().inflate(48),e->enemy(s,p,e)).stream().min(Comparator.comparingDouble(e->e.distanceToSqr(m))).orElse(null);
        
        if(q==null)return;
        var d=q.position().subtract(m.position());
        m.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));m.yBodyRot=m.yHeadRot=m.getYRot();
        if(d.length()>2.2||!m.hasLineOfSight(q)){
            var v=d.horizontal().normalize().scale(.26);
            m.move(MoverType.SELF,v);if(m.horizontalCollision&&m.onGround())m.setDeltaMovement(0,.45,0);
        }else if(now%20==0){
            if(q.hurtServer(w,m.damageSources().mobAttack(m),2*Shop.summon(p)*(float)Traders.damage(p))&&q.isAlive())wrap(q,s);
        }
    }
}
