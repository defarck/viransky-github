package arena.core;

import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import static arena.core.Core.*;

final class Tribune {
    final Map<UUID,Integer> wins=new HashMap<>();
    final Map<UUID,Integer> losses=new HashMap<>();
    final Applause hearts=new Applause();
    final DuelBets bets=new DuelBets();
    int sequence;

    void start(){
        sequence++;
    }

    void clear(){
        hearts.clear();bets.clear();wins.clear();
        losses.clear();
    }

    void record(List<UUID> ids,UUID loser){
        if(loser==null||!ids.contains(loser))return;
        for(UUID id:ids){
            if(id.equals(loser))losses.merge(id,1,Integer::sum);
            else wins.merge(id,1,Integer::sum);
        }
    }

    int send(Session s,ServerPlayer viewer,int seq,int slot,int amount){
        Duel d=s.waves.fight;
        if(seq!=sequence||!s.draft.members.contains(viewer.getUUID()))return 0;
        var list=d.shown();
        if(d.countdown(s)<=0||slot<0||slot>=list.size()||list.contains(viewer.getUUID()))return 0;
        if(!hearts.send(viewer.getUUID(),list.get(slot),amount))return 0;
        broadcast(s);
        return 1;
    }

    int bet(Session s,ServerPlayer viewer,int seq,int side,int amount){
        Duel d=s.waves.fight;
        UUID id=viewer.getUUID();
        var list=d.shown();
        if(seq!=sequence||!d.eligible(s,id)||d.countdown(s)<=0||
            list.size()!=2||side<0||side>=2||list.contains(id)||!bets.place(s.funds,id,list.get(side),amount)){
            viewer.sendSystemMessage(c("Ставка недоступна • проверь золото, время и выбранную сторону"));
            return 0;
        }
        viewer.sendSystemMessage(c("Ставка принята • "+amount+" золота"));
        s.sync(viewer,false);broadcast(s);
        return 1;
    }

    void settle(Session s,UUID winner){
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
        if(!ServerPlayNetworking.canSend(viewer,Panel.ID))return;
        Duel d=s.waves.fight;
        var sb=new StringBuilder(open?"fans;1":"fans;0");
        var list=d.shown();
        if(list.size()>=2){
            sb.append(';').append(list.contains(viewer.getUUID())?1:0)
              .append(';').append(sequence)
              .append(';').append(d.arena)
              .append(';').append(d.countdown(s))
              .append(';').append(hearts.left(viewer.getUUID()));
            for(UUID id:list){
                var p=s.player(id);
                if(p==null)return;
                var hero=s.draft.picks.get(id);
                sb.append(';').append(p.getName().getString())
                  .append(',').append(hero==null?"—":hero.title)
                  .append(',').append((int)Math.ceil(p.getHealth()))
                  .append(',').append((int)Math.ceil(p.getMaxHealth()))
                  .append(',').append(String.format(Locale.ROOT,"%.1f,%.1f",Traders.damage(p),s.regen(p)))
                  .append(',').append(wins.getOrDefault(id,0))
                  .append(',').append(losses.getOrDefault(id,0))
                  .append(',').append(hearts.names(id).values().stream().mapToInt(Integer::intValue).sum());
            }
            var bet=bets.get(viewer.getUUID());
            sb.append(';').append(s.gold.getOrDefault(viewer.getUUID(),0))
              .append(';').append(bet==null?-1:list.indexOf(bet.target()))
              .append(';').append(bet==null?0:bet.amount())
              .append(';').append(bets.pool(list.get(0)))
              .append(';').append(bets.pool(list.get(1)))
              .append(';').append(d.eligible(s,viewer.getUUID())?1:0);
        }
        ServerPlayNetworking.send(viewer,new Panel(sb.toString()));
    }

    void broadcast(Session s){
        for(UUID id:s.draft.members){
            var p=s.player(id);
            if(p!=null)update(s,p,false);
        }
    }
}
