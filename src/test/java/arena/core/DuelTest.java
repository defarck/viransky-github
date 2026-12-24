package arena.core;
import java.util.*;
class DuelTest {
 public static void main(String[] args){
    Random rng=new Random(13);
    for(int k=0;k<10000;k++){
        var plan=new RoundPlan(rng);
        for(int n=1;n<=120;n++){
            boolean expected=(List.of(3,4,5,8,9,11,14,15).contains(n)||n>=19&&n%2==1)&&!plan.at(n).name().startsWith("Босс");
            if(DuelPlan.due(n,plan)!=expected)throw new AssertionError(n);
            int duration=DuelPlan.seconds(n);
            if(duration<60||duration>180||duration<DuelPlan.seconds(n-1))throw new AssertionError(n);
        }
    }
    if(DuelPlan.seconds(3)!=60||DuelPlan.seconds(19)!=100||DuelPlan.seconds(51)!=180)throw new AssertionError();
    if(DuelPlan.loser(20,19,true)!=1||DuelPlan.loser(19,20,false)!=0||DuelPlan.loser(20,20,false)!=0||DuelPlan.loser(20,20,true)!=1)throw new AssertionError("duel damage tiebreak");
    System.out.println("PASS: duel schedule, boss exclusions and duration, 10000 plans x 120 waves");
 }
}
