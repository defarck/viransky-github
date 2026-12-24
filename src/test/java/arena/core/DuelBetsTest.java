package arena.core;

import java.util.*;

class DuelBetsTest {
    static void check(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args){
        var a=UUID.randomUUID();var b=UUID.randomUUID();
        var x=UUID.randomUUID();var y=UUID.randomUUID();var z=UUID.randomUUID();
        var gold=new MatchGold();var bets=new DuelBets();
        for(var id:List.of(a,b,x,y,z))gold.start(id);
        check(DuelBets.mandatory(1)==50&&DuelBets.mandatory(5)==50&&DuelBets.mandatory(6)==100);
        check(DuelBets.mandatory(10)==100&&DuelBets.mandatory(11)==150&&DuelBets.mandatory(16)==200);
        check(bets.automatic(gold,a,3)==50&&bets.automatic(gold,b,3)==50);
        check(bets.automatic(gold,a,3)==0&&gold.wallet.get(a)==450);
        check(!bets.place(gold,a,b,50));
        check(!bets.place(gold,x,a,501)&&!bets.place(gold,x,a,0));
        check(bets.place(gold,x,a,100)&&bets.place(gold,x,a,50));
        check(!bets.place(gold,x,b,50));
        check(bets.place(gold,y,a,150)&&bets.place(gold,z,b,300));
        check(bets.pool(a)==350&&bets.pool(b)==350);
        var payouts=bets.settle(gold,a);
        check(payouts.get(a)==100&&payouts.get(x)==300&&payouts.get(y)==300&&payouts.get(b)==0&&payouts.get(z)==0);
        check(payouts.values().stream().mapToLong(Integer::longValue).sum()==700);
        check(gold.total(x)==0&&bets.pool(a)==0&&bets.settle(gold,a).isEmpty());
        check(bets.place(gold,x,b,250));
        check(bets.settle(gold,null).get(x)==250&&gold.wallet.get(x)==650);
        check(bets.place(gold,x,a,1)&&bets.place(gold,y,a,2)&&bets.place(gold,z,b,2));
        payouts=bets.settle(gold,a);
        check(payouts.get(x)==2&&payouts.get(y)==3&&payouts.get(z)==0);
        check(bets.place(gold,x,a,100));
        check(bets.settle(gold,a).get(x)==100); // no external money is created
        int before=gold.wallet.get(x);
        check(bets.place(gold,x,b,100));
        check(bets.settle(gold,a).get(x)==0&&gold.wallet.get(x)==before-100); // all losing stakes burn when no one backed the winner
        gold.wallet.put(z,0);
        check(bets.automatic(gold,z,15)==0&&gold.wallet.get(z)==0&&bets.get(z)==null);
        gold.wallet.put(z,-10);
        check(bets.automatic(gold,z,15)==0&&gold.wallet.get(z)==-10&&bets.get(z)==null);
        gold.wallet.put(z,10);
        check(bets.automatic(gold,z,15)==10&&gold.wallet.get(z)==0);
        check(bets.automatic(gold,z,15)==0);
        gold.wallet.put(z,30);
        check(bets.automatic(gold,z,15)==30);
        check(bets.settle(gold,null).get(z)==40&&gold.wallet.get(z)==40);
        check(bets.place(gold,z,a,40));gold.remove(z);
        check(bets.settle(gold,a).isEmpty()&&!gold.wallet.containsKey(z));
        for(var id:List.of(x,y))gold.wallet.put(id,Integer.MAX_VALUE);
        check(bets.place(gold,x,a,Integer.MAX_VALUE)&&bets.place(gold,y,b,Integer.MAX_VALUE));
        check(bets.settle(gold,a).get(x)==Integer.MAX_VALUE);
        System.out.println("PASS: automatic stakes, locked side, full bank, exact rounding, refunds, wallet limits, no winner and no double settlement");
    }
}
