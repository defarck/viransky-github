package arena.core;

import java.math.BigInteger;
import java.util.*;

final class DuelBets {
    record Bet(UUID target,int amount){}
    private final Map<UUID,Bet> bets=new LinkedHashMap<>();

    static int mandatory(int wave){return (int)Math.min(Integer.MAX_VALUE,((Math.max(1,wave)-1L)/5+1)*50);}
    Bet get(UUID id){return bets.get(id);}
    long pool(UUID target){
        return bets.values().stream().filter(b->b.target().equals(target)).mapToLong(Bet::amount).sum();
    }
    boolean place(MatchGold gold,UUID viewer,UUID target,int amount){
        var old=bets.get(viewer);
        int balance=gold.wallet.getOrDefault(viewer,0);
        if(amount<=0||amount>balance||
            old!=null&&(!old.target().equals(target)||amount>Integer.MAX_VALUE-old.amount()))return false;
        gold.wallet.put(viewer,balance-amount);
        bets.put(viewer,new Bet(target,amount+(old==null?0:old.amount())));
        return true;
    }
    int automatic(MatchGold gold,UUID fighter,int wave){
        var old=bets.get(fighter);
        int amount=Math.min(gold.wallet.getOrDefault(fighter,0),mandatory(wave)-(old==null?0:old.amount()));
        return amount>0&&place(gold,fighter,fighter,amount)?amount:0;
    }
    boolean hasWinner(MatchGold gold,UUID winner){
        return bets.entrySet().stream().anyMatch(e->gold.wallet.containsKey(e.getKey())&&e.getValue().target().equals(winner));
    }
    Map<UUID,Integer> settle(MatchGold gold,UUID winner){
        long bank=bets.values().stream().mapToLong(Bet::amount).sum();
        var paid=new LinkedHashMap<UUID,Integer>();
        var shares=new LinkedHashMap<UUID,Long>();
        var remainders=new LinkedHashMap<UUID,Long>();
        long winners=0;
        for(var e:bets.entrySet())if(gold.wallet.containsKey(e.getKey())&&e.getValue().target().equals(winner))winners+=e.getValue().amount();
        long remainder=bank;
        for(var e:bets.entrySet()){
            UUID id=e.getKey();var bet=e.getValue();
            if(!gold.wallet.containsKey(id))continue;
            long payout=0;
            if(winner==null||winners==0)payout=bet.amount();
            else if(winner.equals(bet.target())){
                var div=BigInteger.valueOf(bank).multiply(BigInteger.valueOf(bet.amount())).divideAndRemainder(BigInteger.valueOf(winners));
                payout=div[0].longValueExact();
                remainders.put(id,div[1].longValueExact());
                remainder-=payout;
            }
            shares.put(id,payout);
        }
        // Whole coins left by division go to the largest fractional shares, not a commission.
        if(winner!=null&&winners>0){
            var order=new ArrayList<>(remainders.keySet());
            order.sort(Comparator.comparingLong((UUID id)->remainders.get(id)).reversed());
            for(int i=0;i<remainder;i++)shares.merge(order.get(i),1L,Long::sum);
        }
        for(var e:shares.entrySet()){
            int balance=gold.wallet.get(e.getKey());
            int credit=(int)Math.min(e.getValue(),(long)Integer.MAX_VALUE-balance);
            gold.wallet.put(e.getKey(),balance+credit);
            paid.put(e.getKey(),credit);
        }
        bets.clear();
        return paid;
    }
    void clear(){bets.clear();}
}
