package arena.core;

import java.util.*;

final class BotRules {
    static final int MAX=16;
    static int additions(int requested,int bots,int members,int capacity){
        return Math.max(0,Math.min(Math.min(requested,MAX-bots),capacity-members));
    }
    static int stake(int balance){
        return balance<50?0:Math.min(balance,Math.max(50,balance/5/50*50));
    }
    static void draft(Draft d,UUID id,Random random){
        if(d.phase==Draft.Phase.BAN&&!d.votes.containsKey(id)){
            var pool=new ArrayList<>(List.of(Draft.Hero.values()));
            pool.removeAll(d.votes.values());
            if(!pool.isEmpty())d.vote(id,pool.get(random.nextInt(pool.size())));
        }else if(d.phase==Draft.Phase.PICK&&!d.locked.contains(id)){
            var pool=d.offer(id,4);
            if(!pool.isEmpty()&&d.pick(id,pool.get(random.nextInt(pool.size()))))d.confirm(id);
        }
    }
}
