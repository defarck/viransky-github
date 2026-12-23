package arena.core;

/** Signed ticks left on the original clock. Zero starts overtime. */
final class Overtime {
    static final int NORMAL=90*20, EXTRA=30*20;
    static boolean expired(int left){return left<=-EXTRA;}
    static int seconds(int left){return Math.max(0,(left+(left<=0?EXTRA:0)+19)/20);}
    static int step(int left){return left>0?0:Math.min(30,1-left/20);}
    static double speed(int left){return .03*step(left);}
    static float damage(int left){return 1f+.05f*step(left);}
    static int other(int first,int roll){return roll>=first?roll+1:roll;}
}
