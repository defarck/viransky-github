package arena.core;
class BalanceTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        check(!Balance.over(false,1)&&Balance.over(false,0));
        check(Balance.over(true,1)&&!Balance.over(true,2));
        check(Balance.lethal(2)&&!Balance.lethal(3)&&!Balance.lethal(4));
        check(Balance.reward(1,2)&&Balance.reward(2,1)&&!Balance.reward(2,0)&&!Balance.reward(3,2));
        for(int i=0;i<3;i++)check(Balance.hp(1,i,false)==i+1);
        check(Balance.hit(1,0,false)==1&&Balance.hp(25,0,true)==700);
        for(int n=1;n<90;n++){
            float hit=Balance.hit(n,0,false);
            check(Balance.hp(n,0,false)==4*n-3&&Balance.hp(n,2,false)==4*n-1);
            check(Math.abs(Balance.hit(n+1,0,false)-hit-.60)<.00001);
            check(Math.abs(Balance.hit(n,1,false)-hit-.05)<.00001);
            check(Math.abs(Balance.hit(n,0,true)-hit*1.6)<.00001);
            check(Balance.hp(n,0,true)==Math.min(1024,200+n*20));
        }
        check(Balance.hp(30,0,false)==117&&Balance.hp(30,2,false)==119);
        check(Balance.hit(30,0,false)==18.4f);
        check(Balance.armorPercent(0,0)==0&&Balance.armorPercent(20,12)==100);
        check(Balance.armorPercent(15,0)==60&&Balance.armorPercent(20,8)==93);
        check(Balance.clock(0).equals("00:00:00")&&Balance.clock(3661).equals("01:01:01"));
        System.out.println("PASS: scoring, elimination, duels, loss rewards and scaling");
    }
}
