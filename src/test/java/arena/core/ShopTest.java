package arena.core;
import java.util.*;
public class ShopTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        for(int k=10;k<77;k++){
            if(k==44)continue;
            var a=new ShopRules();
            a.recordPurchase(k);
            if(ShopRules.levels[k]!=null){
                while(a.stage[k]!=0){
                    var copy=new ShopRules();do{copy.recordPurchase(k);}while(copy.stage[k]!=a.stage[k]);
                    check(copy.sellOne(k)==ShopRules.levels[k][a.stage[k]-1]/2&&copy.used==0);
                    a.recordPurchase(k);
                }
            }
            check(a.sellOne(k)==ShopRules.prices[k]/2&&a.used==0&&a.sellOne(k)==0);
        }
        var magic=new ShopRules();
        check(magic.magicDamage(30)==30);
        // A complete formula result is multiplied by the same bonus as the HUD.
        magic.count[18]=5;magic.count[25]=2;magic.count[37]=1;
        check(Math.abs(magic.magicBonus()-.5)<.0001&&magic.magicDamage(30)==45);
        magic.count[18]=10;magic.count[25]=4;magic.count[37]=2;
        check(Math.abs(magic.magicBonus()-1)<.0001&&magic.magicDamage(30)==60);
        var weapons=new ShopRules();weapons.recordPurchase(48);
        check(weapons.cleaveRate()==.05f);
        weapons.recordPurchase(47);weapons.recordPurchase(52);
        check(weapons.used==1&&weapons.count[48]==0&&Math.abs(weapons.cleaveRate()-.168)<.0001);
        weapons.recordPurchase(52);weapons.recordPurchase(52);
        check(weapons.cleaveRate()==.28f&&weapons.sellOne(52)==21125&&weapons.cleaveRate()==0);
        for(int k:new int[]{19,23}){
            weapons.recordPurchase(k);weapons.recordPurchase(k);
            check(weapons.sellOne(k)==(k==19?1325:2150)&&weapons.used==0);
        }
        check(ShopRules.inStorm(-8,24)&&ShopRules.inStorm(8,0)&&!ShopRules.inStorm(0,-.1)&&!ShopRules.inStorm(8.1,10)&&!ShopRules.inStorm(0,24.1));
        System.out.println("PASS: 50% refunds, slots, cleave rates, storm boundaries");
        var stats=new ShopRules();
        check(ShopRules.prices.length==77&&ShopRules.cds.length==77);
        check(!stats.allowed(44));
        int[] surcharges={300,2300,0,900,400,1100,3000,50,600,3100,10000,1100,1700,700,1600,1900,200,500,400,650,1300,700,900,700,1200,200,800,700,300,250,150,200,450,200,1450};
        for(int k=42;k<77;k++){
            if(k==44)continue;
            int[] parts=ShopRules.parts[k-42];
            for(int mask=0;mask<(1<<parts.length);mask++){
                var r=new ShopRules();int spent=0;
                for(int j=0;j<parts.length;j++)if((mask&(1<<j))!=0){
                    spent+=r.cost(parts[j]);r.recordPurchase(parts[j]);
                }
                int due=r.cost(k);
                if(mask==(1<<parts.length)-1)check(due==surcharges[k-42]);
                check(spent+due==r.total(k));spent+=due;r.recordPurchase(k);
                for(int part:parts)check(r.count[part]==0);
                while(r.stage[k]!=0){
                    check(r.used==1&&r.slots(k)==0);
                    spent+=r.cost(k);r.recordPurchase(k);
                }
                check(r.used==1&&r.count[k]==1&&spent==ShopRules.prices[k]);
            }
        }
        var ball=new ShopRules();
        ball.recordPurchase(64);check(ball.extraHealth()==36&&ball.cost(64)==4000);
        ball.recordPurchase(64);check(ball.extraHealth()==72&&ball.cost(68)==6100);
        ball.recordPurchase(64);ball.recordPurchase(32);check(ball.cost(68)==800);
        ball.recordPurchase(68);check(ball.count[64]==1&&ball.extraHealth()==104&&ball.stage[64]==0&&ball.used==2);
        var potion=new ShopRules();
        potion.recordPurchase(37);potion.recordPurchase(58);check(potion.cost(69)==700);
        potion.recordPurchase(69);check(potion.potionScale()==1.5f&&potion.used==1);
        potion.recordPurchase(69);check(potion.potionScale()==1.75f);
        var full=new ShopRules();
        for(int i:new int[]{15,15,15,18,18})full.recordPurchase(i);
        check(!full.allowed(57)&&full.allowed(46));full.recordPurchase(46);
        check(full.count[15]==1&&full.cost(51)==5700&&full.used==4);
        full.recordPurchase(53);full.recordPurchase(18);
        check(full.cost(53)==1100&&full.extraHealth()==4);
        for(int j=0;j<3;j++)full.recordPurchase(53);
        check(full.count[18]==1&&full.extraHealth()==10&&full.used==4);
        System.out.println("PASS: 34 recipes, partial and repeated components, full inventory, level costs and stats");
        int[] prices={500,500,800,900,1400,1550,1600,1600,2200,2900,700,800,900,900,1000,1750};
        int[] cds={38,0,0,0,0,38,0,0,0,55,0,0,34,0,35,50};
        for(int i=26;i<42;i++)check(stats.allowed(i)&&stats.cost(i)==prices[i-26]&&ShopRules.cds[i]==cds[i-26]);
        for(int i:new int[]{29,33,34,37})stats.recordPurchase(i);
        check(Math.abs(stats.magicGuard()-.18)<.0001&&Math.abs(stats.resistance()-.2)<.0001);
        stats.recordPurchase(5);stats.recordPurchase(34);stats.recordPurchase(37);
        check(Math.abs(stats.dodge()-.225)<.0001&&stats.potionScale()==1.375f);
        stats=new ShopRules();
        for(int i:new int[]{27,27,30,40,28})stats.recordPurchase(i);
        check(stats.extraHealth()==20&&stats.extraRegen()==.8f);
        System.out.println("PASS: 16 new items, costs, cooldowns and stacking");
        var a=new ShopRules();
        check(a.cap()==5&&a.cost(0)==100&&a.cost(5)==1700&&a.cost(6)==3000&&a.cost(7)==4000);
        for(int i=1;i<=4;i++)check(!a.allowed(i));
        check(a.cost(19)==1300&&a.cost(23)==2300);
        for(int i:new int[]{10,10,19,23,22})a.recordPurchase(i);
        check(!a.allowed(12)&&a.used==5&&a.cost(19)==1350&&a.cost(23)==2000);
        a.recordPurchase(19);check(!a.allowed(19)&&a.used==5);
        a.recordPurchase(23);check(!a.allowed(23)&&a.used==4);
        a.recordPurchase(5);check(!a.allowed(5)&&a.cap()==6&&!a.allowed(22));
        a.recordPurchase(12);a.recordPurchase(12);check(!a.allowed(12)&&a.used==6);
        for(int seed=0;seed<1000;seed++){
            var d=new Draft(new Draft.Rules(1,16,1,1,1,1),new Random(seed));
            for(int i=0;i<2+seed%15;i++)d.join(new UUID(seed,i));
            d.forceStart();var it=d.members.iterator();var first=it.next();var second=it.next();
            check(d.vote(first,Draft.Hero.ITACHI)&&!d.vote(second,Draft.Hero.ITACHI)&&d.vote(second,Draft.Hero.PAIN));
            for(int i=0;i<20;i++)d.tick(true);
            for(var u:d.members){int mask=d.mask(u,4);check(Integer.bitCount(mask)==4&&mask==d.mask(u,4));}
            var hero=d.offer(first,4).getFirst();
            check(d.pick(first,hero)&&d.confirm(first)&&!d.pick(second,hero)&&d.offer(second,4).size()==4);
            for(int i=0;i<20;i++)d.tick(true);
            check(new HashSet<>(d.picks.values()).size()==d.members.size());
            var offer=d.offer(first,6);check(offer.size()==Math.min(6,16-d.members.size()));
            check(Collections.disjoint(offer,d.banned)&&Collections.disjoint(offer,d.picks.values()));
        }
        System.out.println("PASS: prices, limits, upgrades, 1000 multiplayer drafts and rerolls");
    }
}
