package arena.core;

import java.util.*;

final class Applause {
    static final int LIMIT=5000;
    private final Map<UUID,Integer> remaining=new HashMap<>();
    private final Map<UUID,Map<UUID,Integer>> cheers=new HashMap<>();
    int left(UUID id){return remaining.getOrDefault(id,LIMIT);}
    boolean send(UUID sender,UUID recipient,int amount){
        if(sender.equals(recipient)||amount<=0||amount>left(sender)||amount%50!=0)return false;
        remaining.put(sender,left(sender)-amount);
        cheers.computeIfAbsent(recipient,k->new LinkedHashMap<>()).merge(sender,amount,Integer::sum);
        return true;
    }
    Map<UUID,Integer> names(UUID id){return Collections.unmodifiableMap(cheers.getOrDefault(id,Map.of()));}
    void cancel(){
        for(var group:cheers.values())group.forEach((id,count)->remaining.merge(id,count,Integer::sum));
        next();
    }
    void next(){cheers.clear();}
    void clear(){remaining.clear();next();}
}
