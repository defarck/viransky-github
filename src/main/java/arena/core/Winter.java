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

import net.minecraft.world.entity.ai.attributes.*;
final class Winter extends Sasuke {
    static final String[] names={"Призыватель","Ледяные удары","Ледяная буря","","Ярость","Топорик"};
    static final int[] cool={45,30,90,0,-1,25};
    static final String[] info={"Два зимогора • 40% ОЗ и урона","Три заряженных удара в одну цель • лёд 3,5 с","Каст 3,5 с • 16×24 • буря 25 с","","До +35% урона и регенерации","4 топора • 7% макс. HP чистым уроном • стан 1,5 с"};
    static final Identifier HP=Identifier.parse("arenacore:frost_hp");
    final boolean rage;
    boolean found;
    Winter(boolean b){rage=b;}
    static Winter of(ServerPlayer p){
        var s=worlds.get(p.level().getServer());return s!=null&&s.ninja.get(p.getUUID()) instanceof Winter a?a:null;
    }
    static boolean eligible(ServerPlayer p){var a=of(p);return a!=null&&!a.rage&&!a.found;}
    static boolean claim(ServerPlayer p){
        if(!eligible(p))return false;
        of(p).found=true;audio(p,"frost_found");float old=p.getMaxHealth();bonus(p);p.setHealth(p.getHealth()+p.getMaxHealth()-old);return true;
    }
    static void bonus(ServerPlayer p){
        var a=of(p);if(a==null||!a.found)return;
        var hp=p.getAttribute(Attributes.MAX_HEALTH);
        hp.removeModifier(HP);hp.addTransientModifier(new AttributeModifier(HP,.05,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    static float mult(ServerPlayer p){
        var a=of(p);return a==null?1:a.rage?HeroRules.fury(p.getHealth(),p.getMaxHealth()):a.found?1.05f:1;
    }
    static ItemStack item(int j){
        var t=Pain.model("winter_"+j);Prizes.flag(t,"arena_sasuke");t.set(DataComponents.CUSTOM_NAME,c(names[j]));
        t.set(DataComponents.LORE,new ItemLore(List.of(c(info[j]),c(cool[j]<0?"Пассивная":"КД "+cool[j]+" с"))));return t;
    }
    @Override void equip(ServerPlayer p){
        var inv=p.getInventory();
        for(int k=0;k<(rage?2:3);k++){
            var old=inv.getItem(9+k);inv.setItem(9+k,item(k+(rage?4:0)));
            if(!old.isEmpty()&&!token(old)&&!inv.add(old))p.drop(old,false);
        }
        inv.setChanged();p.inventoryMenu.broadcastFullState();
    }
    record Lock(Vec3 at,boolean ai,int end,Display.ItemDisplay ice){}
    final Map<LivingEntity,Lock> locks=new HashMap<>();
    final List<Mob> archers=new ArrayList<>();
    final Map<Display.ItemDisplay,Integer> orbit=new HashMap<>();
    final List<Display.ItemDisplay> axes=new ArrayList<>();
    final Map<Entity,Integer> arrows=new HashMap<>();
    static boolean allow(Session s,Entity arrow,LivingEntity victim){
        for(var entry:s.ninja.entrySet())if(entry.getValue() instanceof Winter a&&a.arrows.containsKey(arrow)){
            var p=s.player(entry.getKey());return p!=null&&enemy(s,p,victim);
        }
        return true;
    }
    final Map<LivingEntity,Integer> exposed=new HashMap<>();
    int nextAxe,casting,hits,storm,age,prepared;
    Entity marked,first;
    boolean full;
    Vec3 forward,side;
    static void prepare(ServerPlayer p,Entity e){
        var a=of(p);if(a==null||a.hits==0)return;
        a.prepared=p.level().getServer().getTickCount();a.marked=e;a.full=p.getAttackStrengthScale(.5f)>=.999f;
    }
    boolean strike(Session s,ServerPlayer p,LivingEntity e,float amount){
        if(hits<=0||amount<=0||e!=marked||s.server.getTickCount()!=prepared||!enemy(s,p,e))return false;
        marked=null;if(hits==3)first=e;if(!full||first!=e)first=null;
        hits--;audio(e,"ice_hit");magic(p,e,amount);
        if(hits==0&&first==e&&enemy(s,p,e))lock(p,e,70);
        return true;
    }
    void lock(ServerPlayer p,LivingEntity e,int ticks){
        if(Wards.protectedByClock(e)||Wards.frozen(e))return;var l=locks.get(e);int end=p.level().getServer().getTickCount()+Shop.duration(e,ticks);
        if(l!=null){locks.put(e,new Lock(l.at,l.ai,Math.max(end,l.end),l.ice));return;}
        var ice=rage?null:Pain.display(p,"icefeet",e.position().add(0,.32,0),new Vec3(0,0,1));
        locks.put(e,new Lock(e.position(),e instanceof Mob m&&m.isNoAi(),end,ice));
        if(e instanceof Mob m)m.setNoAi(true);e.stopUsingItem();
    }
    static void thaw(LivingEntity e,Lock l){if(e instanceof Mob m)m.setNoAi(l.ai);Duo.discard(l.ice);}
    static void wipe(List<? extends Entity> list){list.forEach(Entity::discard);list.clear();}
    @Override void clear(){super.clear();wipe(archers);wipe(axes);orbit.clear();arrows.keySet().forEach(Entity::discard);arrows.clear();locks.forEach(Winter::thaw);locks.clear();exposed.clear();casting=hits=storm=0;first=marked=null;}
    @Override int cast(Session s,ServerPlayer p,int k){
        if(k<0||k>=(rage?2:3)||!combat(s,p))return 0;
        int now=s.server.getTickCount(),j=k+(rage?4:0);if(cool[j]<0||cd(k,now)>0)return 0;
        var w=p.level();
        if(j==0){
            archers.removeIf(Entity::isRemoved);int prior=archers.size();
            for(int i:new int[]{-1,1}){
                var m=EntityTypes.STRAY.create(w,EntitySpawnReason.COMMAND);if(m==null)continue;
                m.setNoAi(true);m.setPersistenceRequired();m.addTag("arena.helper");m.addTag("owner."+p.getUUID());
                if(!ArenaEffects.place(p,m,i<0?0:1))continue;
                m.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BOW));
                var helm=new ItemStack(Items.IRON_HELMET);helm.set(DataComponents.UNBREAKABLE,net.minecraft.util.Unit.INSTANCE);m.setItemSlot(EquipmentSlot.HEAD,helm);
                m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Shop.summon(p)*p.getMaxHealth()/2.5);m.setHealth(m.getMaxHealth());
                if(w.addFreshEntity(m))archers.add(m);
            }
            if(archers.size()!=prior+2){while(archers.size()>prior)archers.removeLast().discard();return 0;}
        }else if(j==1){audio(p,"ice_charge");hits=3;first=marked=null;}
        else if(j==2){
            if(casting>0||storm>0)return 0;casting=70;anchor=p.position();p.stopUsingItem();audio(p,"winter_cast");double yaw=Math.toRadians(p.getYRot());
            forward=new Vec3(-Math.sin(yaw),0,Math.cos(yaw));side=new Vec3(forward.z,0,-forward.x);
        }else{
            wipe(axes);orbit.clear();
            for(int i=0;i<4;i++){
                var a=Pain.display(p,"axe",p.getEyePosition(),p.getLookAngle());
                if(a!=null){a.getSlot(0).set(new ItemStack(Items.IRON_AXE));axes.add(a);orbit.put(a,i);}
            }
            if(axes.isEmpty())return 0;audio(p,"axes");
        }
        until[k]=now+Relics.cd(p,cool[j]);s.sync(p,false);return 1;
    }
    static void personal(ServerPlayer p,String key){p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(Identifier.parse("arenacore:"+key))),net.minecraft.sounds.SoundSource.PLAYERS,p.getX(),p.getY(),p.getZ(),1f,1f,p.getRandom().nextLong()));}
    static void audio(LivingEntity e,String name){
        if(e.level() instanceof ServerLevel w)w.playSound(null,e.getX(),e.getY(),e.getZ(),
            net.minecraft.sounds.SoundEvent.createVariableRangeEvent(Identifier.parse("arenacore:"+name)),net.minecraft.sounds.SoundSource.PLAYERS,1f,1f);
    }
    Vec3 point(double x,double z){return anchor.add(forward.scale(z)).add(side.scale(x));}
    @Override void tick(Session s,ServerPlayer p){
        if(!combat(s,p)){clear();return;}
        var w=p.level();age++;
        if(casting>0){
            hold(p,anchor);
            if(casting%5==0){
                p.sendSystemMessage(c(String.format(Locale.ROOT,"Ледяная буря • %.2f с",casting/20.0)),true);
                w.sendParticles(ParticleTypes.SNOWFLAKE,anchor.x,anchor.y+1,anchor.z,12,.6,.9,.6,.02);
            }
            if(--casting==0){storm=500;audio(p,"winter_storm");}
        }
        locks.entrySet().removeIf(a->{
            var e=a.getKey();var l=a.getValue();
            if(s.server.getTickCount()>=l.end||!enemy(s,p,e)){thaw(e,l);return true;}
            Fighters.move(e,l.at);e.stopUsingItem();return false;
        });
        arrows.entrySet().removeIf(x->{if(age>=x.getValue())x.getKey().discard();return x.getKey().isRemoved();});
        archers.removeIf(m->!m.isAlive());
        if(age%25==0)for(var m:List.copyOf(archers)){
            if(Duo.stunned(s,m))continue;
            var q=w.getEntitiesOfClass(LivingEntity.class,m.getBoundingBox().inflate(32),e->enemy(s,p,e)&&m.hasLineOfSight(e)).stream().min(Comparator.comparingDouble(e->e.distanceToSqr(m))).orElse(null);
            if(q==null)continue;
            var v=q.getEyePosition().subtract(m.getEyePosition());m.yHeadRot=m.yBodyRot=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
            var arrow=EntityTypes.ARROW.create(w,EntitySpawnReason.COMMAND);if(arrow==null)continue;
            arrow.setOwner(m);arrow.setPos(m.getEyePosition());arrow.setNoGravity(true);arrow.setDeltaMovement(v.normalize().scale(1.6));
            arrow.addTag("frostshot."+(Shop.summon(p)*(float)Traders.damage(p)/2.5f));if(w.addFreshEntity(arrow))arrows.put(arrow,age+40);
        }
        if(storm>0){
            if(storm%5==0){
                for(int i=0;i<160;i++){
                    double x=i<64?i%32*.5-8:i<112?-8:8,z=i<64?i<32?0:24:(i-64)%48*.5;
                    var v=point(x,z);w.sendParticles(ParticleTypes.END_ROD,v.x,v.y+.08,v.z,1,0,0,0,0);
                }
                for(int i=0;i<100;i++){var v=point(p.getRandom().nextDouble()*16-8,p.getRandom().nextDouble()*24);
                    w.sendParticles(ParticleTypes.SNOWFLAKE,v.x,v.y+3,v.z,0,0,-1,0,.08);}
            }
            var inside=new HashSet<LivingEntity>();
            for(var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(anchor,anchor).inflate(26,5,26),q->enemy(s,p,q))){
                var diff=e.position().subtract(anchor);double z=diff.dot(forward);
                if(ShopRules.inStorm(diff.dot(side),z)){
                    inside.add(e);
                    if(!locks.containsKey(e)&&(!exposed.containsKey(e)||exposed.merge(e,1,Integer::sum)>=41)){
                        lock(p,e,60);
                        if(locks.containsKey(e)){exposed.put(e,0);audio(e,"winter_ice");}
                    }
                    if(storm%20==0)magic(p,e,(float)Traders.damage(p)/3);
                }
            }
            exposed.replaceAll((target,ticks)->inside.contains(target)?ticks:0);if(--storm==0)exposed.clear();
        }
        int n=axes.size();
        for(int i=n-1;i>=0&&i<axes.size();i--){
            var a=axes.get(i);double angle=age*.14+2*Math.PI*orbit.getOrDefault(a,i)/4;
            var v=p.position().add(3*Math.cos(angle),1,3*Math.sin(angle));
            a.setPos(v);a.setXRot(90);a.setYRot((age*32+i*90)%360);
            if(age<nextAxe||Shop.of(p)!=null&&Shop.of(p).astral>0)continue;var list=w.getEntitiesOfClass(LivingEntity.class,new AABB(v,v).inflate(.42),q->enemy(s,p,q)&&p.hasLineOfSight(q));
            if(!list.isEmpty()){
                var e=list.get(0);nextAxe=age+5;orbit.remove(a);axes.remove(i).discard();lock(p,e,30);audio(e,"axe_hit");ArenaEffects.pure(s,p,e,e.getMaxHealth()*.07f);
                w.sendParticles(ParticleTypes.CRIT,v.x,v.y,v.z,10,.15,.15,.15,.1);break;
            }
        }
    }
}
