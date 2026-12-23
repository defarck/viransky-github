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
        if(seq!=sequence||!d.eligible(s,id)||d.countdown(s)<=0||
            list.size()!=2||side<0||side>=2||list.contains(id)&&!id.equals(list.get(side))||
            !bets.place(s.funds,id,list.get(side),amount)){
            viewer.sendSystemMessage(c("Ставка недоступна • проверь золото, время и выбранную сторону"));
            return 0;
        }
        viewer.sendSystemMessage(c("Ставка принята • "+amount+" золота"));
        s.sync(viewer,false);broadcast(s);
        return 1;
    }

    void settle(Session s,UUID winner){
        if(winner!=null&&!bets.hasWinner(s.funds,winner))winner=null;
        for(var entry:bets.settle(s.funds,winner).entrySet()){
            var p=s.player(entry.getKey());
            if(p==null)continue;
            int paid=entry.getValue();
            p.sendSystemMessage(c(winner==null?"Ставка возвращена • +"+paid+" золота":
                paid>0?"Ставка выиграла • +"+paid+" золота":"Ставка проиграла"));
            s.sync(p,false);
        }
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
            sb.append(';').append(bet==null?-1:list.indexOf(bet.target()))
              .append(';').append(bet==null?0:bet.amount())
              .append(';').append(bets.pool(list.get(0)))
              .append(';').append(bets.pool(list.get(1)))
              .append(';').append(d.eligible(s,viewer.getUUID())?1:0)
              .append(';').append(s.waves.round);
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
