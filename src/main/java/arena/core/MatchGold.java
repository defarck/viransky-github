package arena.core;

import java.util.*;

final class MatchGold {
    final Map<UUID,Integer> wallet=new HashMap<>();
    private final Map<UUID,Long> earned=new HashMap<>();
    void start(UUID id){
        wallet.put(id,500);
        earned.put(id,0L);
    }
    void reward(UUID id,int amount){
        wallet.merge(id,Math.max(0,amount),(balance,credit)->(int)Math.clamp((long)balance+credit,0,Integer.MAX_VALUE));
        if(amount>0)earned.merge(id,(long)amount,Long::sum);
    }
    long total(UUID id){return earned.getOrDefault(id,0L);}
    void remove(UUID id){wallet.remove(id);earned.remove(id);}
    void clear(){wallet.clear();earned.clear();}
}
