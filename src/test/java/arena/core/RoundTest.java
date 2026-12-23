package arena.core;
import java.util.*;
public class RoundTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        for(int k=0;k<=40;k++)check((RoundPlan.price(k)>0)==(k>=28&&k<=30));
        int hits=0;
        for(int i=0;i<100;i++)if(RoundPlan.bookRoll(i))hits++;
        check(hits==1);
        int[][] counts={{2,2,2},{5,5,1},{5,5,5},{4,4,4},{2,2,2},{5,5,5},{2,2,2},{2,2,1},{3,3},{2,2},{2,2},{3,3},{2,2,2},{3,3}};
        var rng=new Random(231);
        var first=new HashSet<String>();for(int x=0;x<500;x++){var plan=new RoundPlan(rng);first.add(plan.at(1).name());var seen=new HashSet<String>();for(int j=1;j<=14;j++){check(plan.at(j)==plan.at(j));check(seen.add(plan.at(j).name()));}check(plan.at(14)!=plan.at(15));}check(first.size()==14);
        for(int i=0;i<counts.length;i++){
            var w=RoundPlan.waves[i];
            check(w.packs().length==counts[i].length);
            int total=0;
            for(int t=0;t<=1800;t++){
                int j=w.batchAt(t);
                check(j==(t%40==0&&t/40<counts[i].length?t/40:-1));
                if(j>=0){check(w.size(j)==counts[i][j]);total+=w.size(j);}
                check(w.complete(t)==(t>=40*(counts[i].length-1)));
            }
            check(total==w.count());
        }
        for(int i=0;i<10000;i++){
            var p=new RoundPlan(rng);
            check(p.golem>=25&&p.golem<=30&&p.athena>=38&&p.athena<=42&&p.mage>=50&&p.mage<=52);
            int bosses=0;
            for(int j=1;j<=100;j++){
                var wave=p.at(j);
                if(wave.count()==1)bosses++;
                if(j==p.golem)check(wave.kind(0).equals("iron_golem"));
                if(j==p.athena)check(wave.kind(0).equals("athena"));
                if(j==p.mage)check(wave.kind(0).equals("illusionist"));
            }
            check(bosses==3);
        }
        System.out.println("PASS: 14 timed waves, 10,000 boss schedules, shop and drops");
    }
}
