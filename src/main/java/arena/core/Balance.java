package arena.core;
final class Balance {
    static int hp(int n,int roll,boolean boss){
        return boss?Math.min(1024,200+20*n):Math.min(1024,4*(n-1)+1+roll);
    }
    static float hit(int n,int books,boolean boss){
        return (100+60*(n-1)+5*books)*(boss?1.6f:1f)/100f;
    }
    static int armorPercent(int armor,double toughness){
        return (int)Math.round(4*Math.clamp(armor,0,20)+20*Math.clamp(toughness,0,12)/12);
    }
    static String clock(int seconds){
        return String.format(java.util.Locale.ROOT,"%02d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60);
    }
    static boolean reward(int round,int lives){return lives>0&&PrizePlan.due(round);}
    static boolean lethal(int players){return players==2;}
    static boolean over(boolean multiplayer,int alive){return alive==0||multiplayer&&alive==1;}
}
