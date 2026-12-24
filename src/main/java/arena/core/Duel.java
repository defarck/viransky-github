package arena.core;

import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import static arena.core.Core.*;

final class Duel {
    final Tribune fans=new Tribune();
    final Map<String,Point> points=new TreeMap<>();
    final Map<UUID,Point> pair=new LinkedHashMap<>();
    final List<UUID> upcoming=new ArrayList<>();
    final Map<UUID,Double> damage=new HashMap<>();
    int prep,time,limit,arena;
    boolean lethal;
    ItemEntity gold;
    Point center;

    boolean active(){return !pair.isEmpty();}
    boolean has(ServerPlayer p){return pair.containsKey(p.getUUID());}
    boolean frozen(ServerPlayer p){return prep>0&&has(p);}

    List<UUID> shown(){
        return active()?List.copyOf(pair.keySet()):List.copyOf(upcoming);
    }

    int countdown(Session s){
        return active()?prep>0?prep:Math.max(0,time):upcoming.isEmpty()?0:DuelPlan.untilFight(s.waves.left);
    }

    boolean betting(Session s,UUID id){return !shown().contains(id)&&eligible(s,id)&&countdown(s)>0;}

    void recordDamage(ServerPlayer victim,net.minecraft.world.entity.Entity source,float lost){
        UUID target=victim.getUUID();
        if(prep>0||!pair.containsKey(target)||source==null||!(lost>0)||!Float.isFinite(lost))return;
        for(UUID id:pair.keySet())if(!id.equals(target)&&(id.equals(source.getUUID())||source.entityTags().contains("owner."+id))){
            damage.merge(id,(double)lost,Double::sum);return;
        }
    }

    boolean eligible(Session s,UUID id){
        var p=s.player(id);
        return s.draft.members.contains(id)&&p!=null&&p.isAlive()&&!p.isSpectator()&&s.lives.getOrDefault(id,0)>0;
    }

    void announce(Session s){
        upcoming.clear();
        fans.settle(s,null);
        var options=available(s);
        if(!DuelPlan.due(s.waves.round,s.waves.plan)||options.isEmpty())return;
        var pool=new ArrayList<>(s.draft.members);
        pool.removeIf(id->!eligible(s,id));
        if(pool.size()<2)return;
        Collections.shuffle(pool);
        upcoming.addAll(pool.subList(0,2));
        Collections.shuffle(options);arena=options.get(0);
        fans.start();
        fans.automatic(s,upcoming);
        s.say("Следующая дуэль • "+s.player(pool.get(0)).getName().getString()+" против "+s.player(pool.get(1)).getName().getString());
        fans.broadcast(s);
    }

    void lobbyTick(Session s){
        if(upcoming.isEmpty())return;
        if(!upcoming.stream().allMatch(id->eligible(s,id))){
            upcoming.clear();
            announce(s);
            fans.broadcast(s);
            return;
        }
        if(s.server.getTickCount()%20==0)fans.broadcast(s);
    }

    List<Integer> available(Session s){
        var options=new ArrayList<Integer>();
        for(int i=1;i<=3;i++){
            Point a=points.get(i+".a"),b=points.get(i+".b"),m=points.get(i+".center");
            if(a!=null&&b!=null&&m!=null&&a.level(s.server)!=null&&a.dim().equals(b.dim())&&a.dim().equals(m.dim())
                &&dist(a,b)>2&&dist(a,m)>1&&dist(b,m)>1)options.add(i);
        }
        return options;
    }

    double dist(Point a,Point b){return Math.hypot(a.x()-b.x(),a.z()-b.z());}

    void start(Session s){
        int n=s.waves.round;
        if(!DuelPlan.due(n,s.waves.plan))return;
        var options=available(s);
        if(options.isEmpty()){fans.settle(s,null);upcoming.clear();fans.broadcast(s);s.say("Дуэль пропущена • настрой /csc setduel");return;}
        var players=new ArrayList<UUID>();
        for(var id:s.draft.members){
            if(eligible(s,id))players.add(id);
        }
        if(players.size()<2){fans.settle(s,null);upcoming.clear();fans.broadcast(s);return;}
        lethal=Balance.lethal(players.size());
        if(upcoming.size()!=2||!players.containsAll(upcoming))announce(s);
        if(upcoming.size()!=2)return;
        players=new ArrayList<>(upcoming);
        if(!options.contains(arena)){Collections.shuffle(options);arena=options.get(0);}
        damage.clear();
        center=points.get(arena+".center");
        pair.put(players.get(0),points.get(arena+".a"));
        pair.put(players.get(1),points.get(arena+".b"));
        upcoming.clear();
        prep=100;time=limit=DuelPlan.seconds(n)*20;
        for(var id:pair.keySet()){
            var p=s.player(id);p.stopUsingItem();p.stopRiding();
            if(!pair.get(id).go(p,s.server)){s.say("Ошибка телепорта на дуэль");s.stop();return;}
            p.setHealth(p.getMaxHealth());
        }
        s.say((lethal?"Дуэль на жизнь №":"Учебная дуэль №")+arena+" • "+s.player(players.get(0)).getName().getString()+" против "+s.player(players.get(1)).getName().getString()+" • "+limit/20+" с");
        fans.broadcast(s);
    }

    void reset(){
        if(gold!=null)gold.discard();
        gold=null;pair.clear();upcoming.clear();damage.clear();prep=time=0;
    }

    void finish(Session s,UUID loser){finish(s,loser,false);}
    void finish(Session s,UUID loser,boolean cancelled){
        var ids=List.copyOf(pair.keySet());
        UUID winner=cancelled||loser==null||ids.size()!=2||!ids.contains(loser)?null:
            ids.get(0).equals(loser)?ids.get(1):ids.get(0);
        fans.settle(s,winner);
        if(!cancelled){fans.record(ids,loser);Relics.transfer(s,loser,ids);}
        reset();
        fans.broadcast(s);
        if(cancelled||loser==null)s.say("Дуэль отменена • ставки возвращены");
        for(var id:ids){
            var p=s.player(id);
            if(id.equals(loser)&&!cancelled){
                if(lethal){
                    int lives=s.lives.compute(id,(k,v)->Math.max(0,(v==null?0:v)-1));
                    if(p!=null)p.sendSystemMessage(c("Дуэль проиграна • −1 жизнь • Осталось "+lives));
                    if(Balance.reward(s.waves.round,lives))s.afterLoss.add(id);
                }else if(p!=null){
                    p.sendSystemMessage(c("Дуэль проиграна • Жизнь сохранена"));
                }
            }else if(!cancelled&&loser!=null&&p!=null)s.say("Победа в дуэли • "+p.getName().getString());
            if(p==null||!p.isAlive())continue;
            Gear.recover(p);s.lobby.go(p,s.server);
            if((cancelled||!id.equals(loser)||!lethal)&&PrizePlan.due(s.waves.round))s.prizes.offer(p);
        }
    }

    void tick(Session s){
        if(!active())return;
        for(var id:pair.keySet()){
            var p=s.player(id);var a=pair.get(id);
            if(p==null||!p.isAlive()||p.level()!=a.level(s.server)){finish(s,id,p==null||p.level()!=a.level(s.server));return;}
            if(prep>0){
                p.setDeltaMovement(Vec3.ZERO);
                if(p.distanceToSqr(a.x(),a.y(),a.z())>0.000001)
                    new Point(a.dim(),a.x(),a.y(),a.z(),p.getYRot(),p.getXRot()).go(p,s.server);
                if(prep%20==0)p.sendSystemMessage(c("Приготовься • "+prep/20+" с"),true);
            }
        }
        if(prep>0){
            --prep;if(prep%20==0)fans.broadcast(s);if(prep>0)return;
            var t=new ItemStack(Items.GOLD_NUGGET);
            t.set(net.minecraft.core.component.DataComponents.ITEM_MODEL,net.minecraft.resources.Identifier.parse("arenacore:duel_gold"));
            var w=center.level(s.server);
            gold=new ItemEntity(w,center.x(),center.y()+0.8,center.z(),t);
            gold.setDeltaMovement(Vec3.ZERO);gold.setNoGravity(true);gold.setNeverPickUp();gold.setInvulnerable(true);
            w.addFreshEntity(gold);
            for(var id:pair.keySet())s.player(id).sendSystemMessage(c("Бой! • Самородок даёт "+HeroRules.coin(s.waves.round)+" золота"),true);
            return;
        }
        if(gold!=null&&gold.isRemoved())gold=null;
        if(gold!=null){
            gold.setDeltaMovement(Vec3.ZERO);gold.setPos(center.x(),center.y()+0.8,center.z());
            for(var id:pair.keySet()){
                var p=s.player(id);
                if(!p.getBoundingBox().inflate(0.15).intersects(gold.getBoundingBox()))continue;
                gold.discard();gold=null;s.funds.reward(id,HeroRules.coin(s.waves.round));
                s.say(p.getName().getString()+" подобрал самородок • +"+HeroRules.coin(s.waves.round)+" золота");s.sync(p,false);break;
            }
        }
        if(--time<=0){
            var ids=List.copyOf(pair.keySet());
            double a=damage.getOrDefault(ids.get(0),0.0),b=damage.getOrDefault(ids.get(1),0.0);
            boolean tie=a==b;
            s.say(tie?"Дуэль • равный урон, случайный исход":"Дуэль • время вышло, победитель по нанесённому урону");
            finish(s,ids.get(DuelPlan.loser(a,b,tie&&new Random().nextBoolean())));
        }
        else if(s.server.getTickCount()%20==0)fans.broadcast(s);
    }
}
