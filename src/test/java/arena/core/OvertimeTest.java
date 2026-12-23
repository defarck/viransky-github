package arena.core;
import java.util.*;
public final class OvertimeTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        for(int t=0;t<2400;t++){
            int left=Overtime.NORMAL-t;
            check(!Overtime.expired(left));
            int n=t<1800?0:1+(t-1800)/20;
            check(Overtime.seconds(left)==(t<1800?90-t/20:30-(t-1800)/20));
            check(Overtime.step(left)==n);
            check(Math.abs(Overtime.speed(left)-.03*n)<.0001);
            check(Math.abs(Overtime.damage(left)-(1+.05*n))<.0001);
        }
        check(Overtime.expired(-600)&&Overtime.seconds(-600)==0);
        Set<Integer> pairs=new HashSet<>();
        for(int i=0;i<6;i++)for(int r=0;r<5;r++){
            int j=Overtime.other(i,r);check(j!=i&&j>=0&&j<6);pairs.add(i*6+j);
        }
        check(pairs.size()==30);
        System.out.println("PASS: 2400 timer ticks, deadline, 30 distinct ordered boss reward pairs");
    }
}
