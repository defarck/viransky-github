package arena.core;

final class WaveRevival {
    static final int TICKS=5*20;
    static boolean allowed(int lives,int left){return lives>1&&!Overtime.expired(left);}
    static boolean active(Integer end,int now){return end!=null&&now<end;}
    static float damage(boolean active,float amount){return active?amount*2:amount;}
}
