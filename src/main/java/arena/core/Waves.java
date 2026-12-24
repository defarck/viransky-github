package arena.core;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import static arena.core.Core.*;

final class Waves {
    final Map<UUID,List<Mob>> mobs=new HashMap<>();
    final Map<UUID,Integer> returns=new HashMap<>(),revivals=new HashMap<>();
    int round=1,left,elapsed;
    boolean fighting;
    final Duel fight=new Duel();
    boolean duel(ServerPlayer p){return fight.has(p);}
    String name(){return wave().name();}
    int count(){return wave().count();}
    final Map<Mob,Display.ItemDisplay> stone=new HashMap<>();
    void removeStone(Mob m){var display=stone.remove(m);if(display!=null)display.discard();}
    void dismiss(Mob owner){
        var tag="arena.owner."+owner.getUUID();
        for(var team:mobs.values()){
            if(!team.contains(owner))continue;
            for(var child:List.copyOf(team)){
                if(child.isAlive()&&(child.entityTags().contains(tag)||
                    child instanceof net.minecraft.world.entity.monster.Vex vex&&vex.getOwner()==owner)){
                    child.discard();team.remove(child);
                }
            }
            return;
        }
    }
    void clear(UUID id){
        returns.remove(id);revivals.remove(id);
        var list=mobs.remove(id);
        if(list!=null)for(var m:list){removeStone(m);if(m.isAlive())m.discard();}
    }
    boolean boosted(ServerPlayer p){return WaveRevival.active(revivals.get(p.getUUID()),p.level().getServer().getTickCount());}
    boolean revive(Session s,ServerPlayer p){
        UUID id=p.getUUID();
        if(!fighting||!mobs.containsKey(id)||returns.containsKey(id)||!WaveRevival.allowed(s.lives.getOrDefault(id,0),left))return false;
        var spot=s.arenas.get(s.assigned.get(id));
        if(spot==null||!spot.go(p,s.server))return false;
        int lives=s.lives.compute(id,(k,v)->v-1);
        var store=s.stores.get(id);
        if(store!=null){
            store.endSupport();store.relic.clear();store.ward.clear(p);
            Arrays.fill(store.until,10,77,0);store.nextMidas=0;
        }
        var hero=s.ninja.get(id);
        if(hero!=null){hero.clear();Arrays.fill(hero.until,0);if(hero instanceof Trio t)t.escapeUntil=0;}
        s.ready.remove(id);
        p.stopUsingItem();p.stopRiding();p.removeAllEffects();p.clearFire();p.fallDistance=0;
        p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);p.setHealth(p.getMaxHealth());
        revivals.put(id,s.server.getTickCount()+WaveRevival.TICKS);
        p.sendSystemMessage(c("−1 жизнь • Осталось "+lives+". Возрождение на арене: способности готовы, 5 с двойного урона и неуязвимости!"));
        s.sync(p,false);
        return true;
    }
    void defeat(Session s,UUID id){
        if(fight.pair.containsKey(id)){fight.finish(s,id);return;}
        if(!mobs.containsKey(id))return;
        clear(id);
        int lives=s.lives.compute(id,(k,v)->Math.max(0,(v==null?0:v)-1));
        if(Balance.reward(round,lives))s.afterLoss.add(id);
        var p=s.player(id);
        if(p!=null)p.sendSystemMessage(c("Поражение • −1 жизнь • Осталось "+lives));
    }
    static final net.minecraft.resources.Identifier RUSH=net.minecraft.resources.Identifier.parse("arenacore:rush");
    void accelerate(Mob mob){
        var a=mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if(a==null)return;
        var old=a.getModifier(RUSH);
        if(old!=null&&old.amount()==Overtime.speed(left))return;
        a.removeModifier(RUSH);
        a.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(RUSH,Overtime.speed(left),
            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    void reset(){stone.values().forEach(Entity::discard);stone.clear();
        fight.reset();fight.fans.clear();
        for(var id:List.copyOf(mobs.keySet()))clear(id);
        plan=new RoundPlan(new Random());round=1;left=elapsed=0;fighting=false;
    }
    String info(Session s,ServerPlayer viewer){
        if(duel(viewer)||fight.active()&&mobs.isEmpty()){
            boolean wait=fight.prep>0;
            return round+";Дуэль №"+fight.arena+";"+((wait?fight.prep:fight.time)+19)/20+";"+(wait?5:fight.limit/20)+";2;"+elapsed/20+";true";
        }
        boolean preparing=s.draft.phase==Draft.Phase.PREPARE;
        int seconds=preparing?s.draft.seconds():fighting?Overtime.seconds(left):Math.max(0,(left+19)/20);
        int amount=fighting?mobs.values().stream().mapToInt(List::size).sum():count();
        return round+";"+name()+";"+seconds+";"+(fighting?(left<=0?30:90):s.draft.rules.prepare())+";"+amount+";"+elapsed/20+";"+fighting;
    }
    RoundPlan plan=new RoundPlan(new Random());
    int start;
    RoundPlan.Wave wave(){return plan.at(round);}
    boolean present(Session s,ServerPlayer p){
        var a=s.arenas.get(s.assigned.get(p.getUUID()));
        return a!=null&&p.level()==a.level(s.server)&&Math.abs(p.getY()-a.y())<=24&&
            Math.hypot(p.getX()-a.x(),p.getZ()-a.z())<=64;
    }
    void scale(Mob unit){
        int hp=Balance.hp(round,unit.getRandom().nextInt(3),unit.entityTags().contains("arena.boss"));
        if(round>1&&!unit.entityTags().contains("arena.boss")){
            int size=java.util.Arrays.stream(wave().packs()).mapToInt(pack->pack.split(" ").length).sum();
            hp=Math.max(1,(int)Math.round(hp*Math.clamp(Math.sqrt(8.0/size),.8,1.25)));
        }
        if(unit.entityTags().contains("arena.stone"))hp=Math.max(20,3*hp);unit.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(hp);
        unit.setHealth(hp);
    }
    boolean spawn(ServerPlayer p,List<Mob> team,String id,net.minecraft.world.phys.Vec3 origin){
        var w=p.level();
        if(id.equals("mix"))id=Spawns.roll(w,false);
        var group=Spawns.build(w,id);if(group.isEmpty())return false;
        var m=group.get(0);
        for(int k=0;k<96;k++){
            double a=k*2.4,r=.56*Math.sqrt(k);
            var v=origin.add(r*Math.cos(a),0,r*Math.sin(a));
            var hit=w.clip(new ClipContext(v.add(0,1.5,0),v.add(0,-3,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
            if(hit.getType()!=HitResult.Type.BLOCK)continue;
            for(var unit:group){unit.setPos(hit.getLocation());unit.addTag("arena.wave");unit.setPersistenceRequired();}
            if(!w.noCollision(m)||!w.isUnobstructed(m)||m.distanceToSqr(p)<1.5)continue;
            if(group.size()==2&&!w.noCollision(m,m.getBoundingBox().expandTowards(0,1.9,0)))continue;
            for(var unit:group)scale(unit);
            if(!Spawns.add(w,group,p))return false;
            if(id.equals("stone")){
                var statue=Pain.display(p,"granite",m.position().add(0,1.35,0),m.getLookAngle());
                if(statue!=null){stone.put(m,statue);m.setInvisible(true);}
            }
            team.addAll(group);return true;
        }
        return false;
    }
    boolean batch(Session s,ServerPlayer p,int index){
        var id=p.getUUID();var name=s.assigned.get(id);
        var origin=s.spawns.get(name);var point=s.arenas.get(name);
        if(origin!=null&&origin.level(s.server)!=p.level())return false;
        var v=origin==null?new net.minecraft.world.phys.Vec3(point.x()+5,point.y(),point.z()):
            new net.minecraft.world.phys.Vec3(origin.x(),origin.y(),origin.z());
        for(String kind:wave().packs()[index].split(" "))if(!spawn(p,mobs.get(id),kind,v))return false;
        return true;
    }
    void begin(Session s){
        fighting=true;left=Overtime.NORMAL;start=elapsed;
        for(var id:s.draft.members)s.shop(id).expire(s,id);fight.start(s);if(!fighting)return;
        for(UUID id:List.copyOf(s.draft.members)){
            var p=s.player(id);if(p==null||!p.isAlive()||s.lives.getOrDefault(id,0)<=0)continue;
            var point=s.arenas.get(s.assigned.get(id));
            var pending=s.prizes.offers.get(id);
            if(pending!=null)s.prizes.choose(p,pending.token(),0);
            if(!Bots.fake(p)&&net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p,Panel.ID))net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,new Panel("rewardEnd"));
            p.closeContainer();
            if(duel(p))continue;
            if(point==null||!point.go(p,s.server)){s.say("Арена недоступна");s.stop();return;}
            if(round==1)Winter.personal(p,"first_wave");
            var team=new ArrayList<Mob>();mobs.put(id,team);
            if(!present(s,p)||!batch(s,p,0)){s.say("Не удалось создать волну. Проверь площадку и /csc setmobspawn.");s.stop();return;}
            for(var owner:s.draft.members)if(!owner.equals(id))s.shop(owner).send(s,p,team);
        }
        if(mobs.isEmpty()&&fight.active())return;
        if(mobs.isEmpty()){fighting=false;left=100;return;}
        s.say("Волна "+round+" • "+name());
    }
    void tick(Session s){
        Shop.slowTick(s);elapsed++;
        if(!fighting){if(--left<=0)begin(s);else fight.lobbyTick(s);return;}
        fight.tick(s);
        left--;
        for(UUID id:List.copyOf(mobs.keySet())){
            var p=s.player(id);
            if(p==null||duel(p)||!s.draft.members.contains(id)){clear(id);continue;}
            var list=mobs.get(id);
            if(!p.isAlive()||!present(s,p)){
                if(!p.isAlive())defeat(s,id);
                clear(id);continue;
            }
            int age=elapsed-start;
            int batch=wave().batchAt(age);
            if(batch>0&&!batch(s,p,batch)){
                s.say("Нет места для подкрепления. Проверь точку мобов.");s.stop();return;
            }
            for(var m:List.copyOf(list)){
                if(!m.isAlive()){
                    removeStone(m);dismiss(m);list.remove(m);
                    if(m.getType()==EntityTypes.SLIME&&m.isDeadOrDying()&&
                        !spawn(p,list,Spawns.roll(p.level(),true),m.position())){
                        s.say("Не удалось создать моба из слизня.");s.stop();return;
                    }
                }else{
                    var statue=stone.get(m);
                    if(statue!=null){m.setInvisible(true);statue.setPos(m.position().add(0,1.35,0));statue.setYRot(m.getYRot());}
                    if(m.entityTags().contains("arena.puppet"))continue;
                    LivingEntity target=p;
                    if(s.ninja.get(id) instanceof Trio t){
                        for(var pet:t.pets)if(pet.mob().isAlive()&&m.distanceToSqr(pet.mob())<m.distanceToSqr(target)&&m.hasLineOfSight(pet.mob()))target=pet.mob();
                        if(t.puppet!=null&&t.puppet.isAlive()&&m.distanceToSqr(t.puppet)<m.distanceToSqr(target))target=t.puppet;
                        if(target==p&&t.hero!=Draft.Hero.SPIRIT&&t.visual()!=0){target=null;m.getNavigation().stop();}
                    }
                    if(s.ninja.get(id) instanceof Pain pain&&pain.helper!=null&&pain.helper.isAlive()
                        &&pain.attached==null&&m.distanceToSqr(pain.helper)<m.distanceToSqr(p)&&m.hasLineOfSight(pain.helper))target=pain.helper;
                    if(s.ninja.get(id) instanceof Duo duo)for(var pet:duo.pets.keySet())if(pet.isAlive()&&m.distanceToSqr(pet)<m.distanceToSqr(target))target=pet;
                    if(s.ninja.get(id) instanceof Winter winter)for(var a:winter.archers)if(a.isAlive()&&m.distanceToSqr(a)<m.distanceToSqr(target)&&m.hasLineOfSight(a))target=a;
                    if(s.ninja.get(id) instanceof Duo it&&it.hidden>0&&target==p){target=null;m.getNavigation().stop();}
                    if(m.getTarget()!=target&&!m.isNoAi())m.setTarget(target);
                    if(left<=0)accelerate(m);
                }
            }
            if(!wave().complete(age))continue;
            if(list.isEmpty()){
                if(!returns.containsKey(id)){
                    p.clearFire();p.setHealth(p.getMaxHealth());returns.put(id,elapsed+100);
                    int reward=HeroRules.victory(round);s.funds.reward(id,reward);
                    p.sendSystemMessage(c("Волна пройдена • +"+reward+" золота • Возврат через 5 с"));
                }
                int remaining=returns.get(id)-elapsed;
                if(remaining>0){
                    if(remaining%20==0)p.sendSystemMessage(c("В лобби через "+remaining/20+" с"),true);
                    continue;
                }
            }else{
                if(Overtime.expired(left)){
                    p.sendSystemMessage(c("Время вышло • Волна не зачищена"));
                    defeat(s,id);Gear.recover(p);s.lobby.go(p,s.server);
                }else if(left==0){
                    p.sendSystemMessage(c("Ярость • 30 секунд до поражения!"));
                    s.sync(p,false);
                }
                continue;
            }
            boolean won=list.isEmpty();
            clear(id);Gear.recover(p);s.lobby.go(p,s.server);
            if(won&&PrizePlan.due(round))s.prizes.offer(p);
        }
        if(mobs.isEmpty()&&!fight.active()){
            round++;fighting=false;left=s.draft.rules.prepare()*20;
            s.say("Следующая волна "+round+" • "+name());
            fight.announce(s);
        }
    }
}
