package arena.core;
public final class WaveRevivalTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        check(!WaveRevival.allowed(1,100)&&!WaveRevival.allowed(0,100));
        check(WaveRevival.allowed(2,100)&&WaveRevival.allowed(2,-599));
        check(!WaveRevival.allowed(3,-600));
        check(!WaveRevival.active(null,0));
        for(int t=0;t<WaveRevival.TICKS;t++)check(WaveRevival.active(1000+WaveRevival.TICKS,1000+t));
        check(WaveRevival.TICKS==100&&!WaveRevival.active(1100,1100));
        check(WaveRevival.damage(true,15)==30&&WaveRevival.damage(false,15)==15);
        System.out.println("PASS: wave revival life and timeout limits, 100-tick protection and damage multiplier");
    }
}
