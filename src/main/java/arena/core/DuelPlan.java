package arena.core;

final class DuelPlan {
    static final int READY=100;
    static int untilFight(int lobbyTicks){return Math.max(0,lobbyTicks)+READY;}
    static boolean due(int n,RoundPlan plan){
        if(n==plan.golem||n==plan.athena||n==plan.mage)return false;
        return switch(n){
            case 3,4,5,8,9,11,14,15 -> true;
            default -> n>=19 && n%2==1;
        };
    }
    static int loser(double firstDamage,double secondDamage,boolean tieBreak){
        return firstDamage>secondDamage?1:firstDamage<secondDamage?0:tieBreak?1:0;
    }
    static int seconds(int n){return 60+Math.min(24,Math.max(0,n-3)/2)*5;}
}
