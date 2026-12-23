package arena.core;

import java.util.*;

class DuelBetsTest {
    static void check(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args){
        var a=UUID.randomUUID();var b=UUID.randomUUID();
        var x=UUID.randomUUID();var y=UUID.randomUUID();var z=UUID.randomUUID();
        var gold=new MatchGold();var bets=new DuelBets();
        for(var id:List.of(a,b,x,y,z))gold.start(id);
        check(!bets.place(gold,a,a,50));
        check(!bets.place(gold,x,a,501));
        check(!bets.place(gold,x,a,0));
        check(bets.place(gold,x,a,100));
        check(bets.place(gold,x,a,50));
        check(!bets.place(gold,x,b,50));
        check(bets.place(gold,y,a,150));
        check(bets.place(gold,z,b,300));
        check(bets.pool(a)==300&&bets.pool(b)==300);
        check(gold.wallet.get(x)==350&&gold.wallet.get(y)==350&&gold.wallet.get(z)==200);
        var payouts=bets.settle(gold,a);
        check(payouts.get(x)==300&&payouts.get(y)==300&&payouts.get(z)==0);
        check(gold.wallet.get(x)==650&&gold.wallet.get(y)==650&&gold.wallet.get(z)==200);
        check(gold.total(x)==0&&bets.pool(a)==0&&bets.settle(gold,a).isEmpty());
        check(bets.place(gold,x,b,250));
        check(bets.settle(gold,null).get(x)==250&&gold.wallet.get(x)==650);
        check(bets.place(gold,x,a,100));
        check(bets.settle(gold,a).get(x)==150&&gold.wallet.get(x)==700);
        check(bets.place(gold,y,a,100));
        check(bets.settle(gold,b).get(y)==0&&gold.wallet.get(y)==550);
        check(bets.place(gold,z,a,200));gold.remove(z);
        check(bets.settle(gold,a).isEmpty()&&!gold.wallet.containsKey(z));
        for(var id:List.of(x,y))gold.wallet.put(id,Integer.MAX_VALUE);
        check(bets.place(gold,x,a,Integer.MAX_VALUE));
        check(bets.place(gold,y,b,Integer.MAX_VALUE));
        check(bets.settle(gold,a).get(x)==Integer.MAX_VALUE);
        System.out.println("PASS: duel bets, validation, proportional payout, refund, no double settlement, removed account and overflow");
    }
}
