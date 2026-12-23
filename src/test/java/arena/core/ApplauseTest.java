package arena.core;
import java.util.UUID;
public class ApplauseTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        var h=new Applause();
        check(DuelPlan.untilFight(400)==500&&DuelPlan.untilFight(1)==101&&DuelPlan.untilFight(0)==100);
        UUID s=UUID.randomUUID(),a=UUID.randomUUID(),b=UUID.randomUUID();
        check(!h.send(s,s,50));
        for(int i:new int[]{-50,0,1,51,5050})check(!h.send(s,a,i));
        for(int i:new int[]{50,100,100,1000,1000,1000})check(h.send(s,a,i));
        check(h.names(a).get(s)==3250&&h.left(s)==1750);
        check(h.send(s,b,500)&&h.left(s)==1250);
        h.next();
        check(h.send(s,a,100)&&h.send(s,b,200));
        h.cancel();h.cancel();check(h.left(s)==1250);
        check(h.names(a).isEmpty()&&h.names(b).isEmpty());
        check(!h.send(s,a,1300)&&h.send(s,b,1250)&&!h.send(s,b,50));
        check(h.left(a)==5000);
        h.clear();
        check(h.left(s)==5000&&h.names(b).isEmpty());
        System.out.println("Applause OK");
    }
}
