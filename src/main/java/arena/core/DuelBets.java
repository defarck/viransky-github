package arena.core;

import java.math.BigInteger;
import java.util.*;

final class DuelBets {
    record Bet(UUID target,int amount){}
    private final Map<UUID,Bet> bets=new LinkedHashMap<>();

    Bet get(UUID id){return bets.get(id);}
    long pool(UUID target){
        return bets.values().stream().filter(b->b.target().equals(target)).mapToLong(Bet::amount).sum();
    }
    boolean place(MatchGold gold,UUID viewer,UUID target,int amount){
        var old=bets.get(viewer);
        int balance=gold.wallet.getOrDefault(viewer,0);
        if(viewer.equals(target)||amount<=0||amount>balance||
            old!=null&&(!old.target().equals(target)||amount>Integer.MAX_VALUE-old.amount()))return false;
        gold.wallet.put(viewer,balance-amount);
        bets.put(viewer,new Bet(target,amount+(old==null?0:old.amount())));
        return true;
    }
    Map<UUID,Integer> settle(MatchGold gold,UUID winner){
        long bank=bets.values().stream().mapToLong(Bet::amount).sum();
        long winners=winner==null?0:pool(winner);
        var paid=new LinkedHashMap<UUID,Integer>();
        for(var entry:bets.entrySet()){
            UUID id=entry.getKey();var bet=entry.getValue();
            if(!gold.wallet.containsKey(id))continue;
            long payout=winner==null?bet.amount():!winner.equals(bet.target())?0:
                winners==bank?bet.amount()+(bet.amount()+1L)/2:
                BigInteger.valueOf(bank).multiply(BigInteger.valueOf(bet.amount()))
                    .divide(BigInteger.valueOf(winners)).longValueExact();
            int balance=gold.wallet.get(id);
            int credit=(int)Math.min(payout,(long)Integer.MAX_VALUE-balance);
            gold.wallet.put(id,balance+credit);
            paid.put(id,credit);
        }
        bets.clear();
        return paid;
    }
    void clear(){bets.clear();}
}
