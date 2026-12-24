package arena.core;

import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import static arena.core.Core.*;

final class Tribune {
    final Map<UUID,Integer> wins=new HashMap<>();
    final Map<UUID,Integer> losses=new HashMap<>();
    final DuelBets bets=new DuelBets();
    int sequence;

    void start(){sequence++;}
    void clear(){bets.clear();wins.clear();losses.clear();}

    void record(List<UUID> ids,UUID loser){
        if(loser==null||!ids.contains(loser))return;
        for(UUID id:ids){
            if(id.equals(loser))losses.merge(id,1,Integer::sum);
            else wins.merge(id,1,Integer::sum);
        }
    }
    void automatic(Session s,List<UUID> fighters){
        for(UUID id:fighters){
            int amount=bets.automatic(s.funds,id,s.waves.round);
            var p=s.player(id);
            if(p!=null&&amount>0){
                p.sendSystemMessage(c("Автоматическая ставка на себя • "+amount+" золота"));
                s.sync(p,false);
            }
        }
    }

    int bet(Session s,ServerPlayer viewer,int seq,int side,int amount){
        Duel d=s.waves.fight;
        UUID id=viewer.getUUID();
        var list=d.shown();
        if(seq!=sequence||!d.betting(s,id)||list.size()!=2||side<0||side>=2||
            !bets.place(s.funds,id,list.get(side),amount)){
            viewer.sendSystemMessage(c("Ставка недоступна • проверь золото, время и выбранную сторону"));
            return 0;
        }
        viewer.sendSystemMessage(c("Ставка принята • "+amount+" золота"));
        s.sync(viewer,false);broadcast(s);
        return 1;
    }

    void settle(Session s,UUID winner){
        var stakes=bets.snapshot();
        var payouts=bets.settle(s.funds,winner);
        for(var entry:payouts.entrySet()){
            var p=s.player(entry.getKey());
            if(p==null)continue;
            int paid=entry.getValue(),stake=stakes.get(entry.getKey()).amount();
            var target=s.player(stakes.get(entry.getKey()).target());
            String side=target==null?"дуэлянт":target.getName().getString();
            if(winner==null)p.sendSystemMessage(c("Ставка возвращена • +"+paid+" золота"));
            else if(winner.equals(stakes.get(entry.getKey()).target())){
                int profit=paid-stake;
                s.say(p.getName().getString()+" → "+side+" • ставка "+stake+" золота • выплата "+paid+" золота • прибыль "+(profit>=0?"+":"")+profit+" золота");
                if(!Bots.fake(p)&&ServerPlayNetworking.canSend(p,Panel.ID))
                    ServerPlayNetworking.send(p,new Panel("betProfit;"+Math.max(0,profit)));
            }else s.say(p.getName().getString()+" → "+side+" • ставка проиграла • −"+stake+" золота");
            s.sync(p,false);
        }
    }

    String bettors(Session s,UUID target){
        var rows=new ArrayList<String>();
        bets.snapshot().entrySet().stream().filter(e->e.getValue().target().equals(target))
            .sorted(Comparator.comparingInt((Map.Entry<UUID,DuelBets.Bet> e)->e.getValue().amount()).reversed())
            .forEach(e->{var p=s.player(e.getKey());if(p!=null)rows.add(p.getName().getString()+":"+e.getValue().amount());});
        return String.join(",",rows);
    }

    void update(Session s,ServerPlayer viewer,boolean open){
        if(Bots.fake(viewer)||!s.draft.members.contains(viewer.getUUID())||!ServerPlayNetworking.canSend(viewer,Panel.ID))return;
        Duel d=s.waves.fight;
        var sb=new StringBuilder(open?"fans;1":"fans;0");
        var list=d.shown();
        if(list.size()==2&&s.player(list.get(0))!=null&&s.player(list.get(1))!=null){
            sb.append(';').append(list.indexOf(viewer.getUUID()))
              .append(';').append(sequence)
              .append(';').append(d.arena)
              .append(';').append(d.countdown(s))
              .append(';').append(s.gold.getOrDefault(viewer.getUUID(),0));
            for(UUID id:list){
                var p=s.player(id);
                var hero=s.draft.picks.get(id);
                sb.append(';').append(p.getName().getString())
                  .append(',').append(hero==null?"—":hero.title)
                  .append(',').append((int)Math.ceil(p.getHealth()))
                  .append(',').append((int)Math.ceil(p.getMaxHealth()))
                  .append(',').append(String.format(Locale.ROOT,"%.1f,%.1f",Traders.damage(p),s.regen(p)))
                  .append(',').append(wins.getOrDefault(id,0))
                  .append(',').append(losses.getOrDefault(id,0))
                  .append(',').append(s.funds.total(id));
            }
            var bet=bets.get(viewer.getUUID());
            boolean duelist=list.contains(viewer.getUUID());
            sb.append(';').append(bet==null?-1:list.indexOf(bet.target()))
              .append(';').append(bet==null?0:bet.amount())
              .append(';').append(duelist?0:bets.pool(list.get(0)))
              .append(';').append(duelist?0:bets.pool(list.get(1)))
              .append(';').append(d.betting(s,viewer.getUUID())?1:0)
              .append(';').append(s.waves.round)
              .append(';').append(duelist?"":bettors(s,list.get(0)))
              .append(';').append(duelist?"":bettors(s,list.get(1)))
              .append(';').append(d.active()&&d.prep==0?1:0);
        }
        ServerPlayNetworking.send(viewer,new Panel(sb.toString()));
        if(list.size()==2&&s.player(list.get(0))!=null&&s.player(list.get(1))!=null&&ServerPlayNetworking.canSend(viewer,DuelInventory.ID))
            ServerPlayNetworking.send(viewer,new DuelInventory(sequence,
                DuelInventory.snapshot(s,s.player(list.get(0))),DuelInventory.snapshot(s,s.player(list.get(1)))));
    }

    void broadcast(Session s){
        for(UUID id:s.draft.members){
            var p=s.player(id);
            if(p!=null)update(s,p,false);
        }
    }
}
