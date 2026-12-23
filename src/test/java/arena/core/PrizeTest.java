package arena.core;
import java.util.*;
public class PrizeTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        var expected=Set.of(1,2,5,6,9,10,12,13,16,19,21,23,25,27,29);
        for(int i=0;i<=30;i++)check(PrizePlan.due(i)==expected.contains(i));
        var rng=new Random(9);
        var all=new HashSet<Integer>();
        int[] prev=null;
        for(int i=0;i<10000;i++){
            int[] offer=PrizePlan.choices(rng,prev);check(offer.length==8);
            var seen=new HashSet<Integer>();
            for(int v:offer){
                check(v>=0&&v/100<=30&&v%100<61);
                check(seen.add(v%100));all.add(v%100);
                if(prev!=null)for(int old:prev)check(old%100!=v%100);
            }
            prev=offer;
        }
        check(all.size()==61);
        check(Draft.Hero.values().length==18);
        for(var h:Draft.Hero.values()){
            check(h.skill>=0&&h.skill<6);
            var d=DraftTest.create();
            UUID a=UUID.randomUUID(),b=UUID.randomUUID();
            d.join(a);d.join(b);DraftTest.advance(d,21,true);
            check(d.vote(a,h));DraftTest.advance(d,20,true);
            check(d.banned.contains(h)&&!d.pick(b,h));
        }
        int count=0;
        for(int r=0;r<10000;r++){
            int[] pool=new int[8];
            PrizePlan.frost(rng,pool,null,false);check(Arrays.stream(pool).sum()==0);
            PrizePlan.frost(rng,pool,new int[]{61},true);check(Arrays.stream(pool).sum()==0);
            PrizePlan.frost(rng,pool,null,true);if(Arrays.stream(pool).sum()==61)count++;
        }
        check(count>400&&count<600);
        System.out.println("PASS: schedule, 61 item types, 10000 non-repeating offers, 18 hero bans");
    }
}
