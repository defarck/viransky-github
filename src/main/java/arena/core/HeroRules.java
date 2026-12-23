package arena.core;
public final class HeroRules {
    static float fury(float hp,float max){return 1+.35f*Math.clamp(1-hp/max,0f,1f);}
    static int strain(int old,int now,int reset,int slot){return Math.min(6,(now>=reset?0:old)+switch(slot){case 1->3;case 3->5;default->1;});}
    static float katon(float hp){return 10+1.2f*hp;}
    static int victory(int n){return 300+12*(n-1);}
    static int kill(int n){return 12+2*(n-1);}
    static int coin(int n){return 200*(1+(n-1)/5);}
    static long cost(int level){return 100L<<Math.clamp(level,0,55);}
    static int price(int count){return 1000+100*count;}
    static float radius(double d){return d<=4?3:d<=8?2:1.5f;}
    static float penalty(float hp){float v=factor(hp);return v*v;}
    static float factor(float hp){return Math.min(3f,(float)Math.sqrt(Math.max(25,hp)/25));}
    public static float heal(float hp,float amount){return amount<=1?amount/penalty(hp):amount*factor(hp);}
    // One regeneration point restores one HP over five seconds at reference health.
    static float regen(float hp,float points){return points/(5f*penalty(hp));}
    static float shield(boolean back){return back?.2f:.8f;}
    static int blast(double distance){return distance<=2?15:distance<=4?10:5;}
    static int index(boolean alt,int slot){return slot+(alt?4:0);}
    static int timer(int skill){return skill==7?3:skill;}
    static final int[] cooldown={30,90,105,130,15,45,35,130};
}
