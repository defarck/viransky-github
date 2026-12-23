package arena.core;
class HeroTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        check(Draft.Hero.SASUKE.hp==25&&Draft.Hero.SASUKE.role.equals("Танк"));
        check(HeroRules.victory(1)==300&&HeroRules.victory(30)==648);
        check(HeroRules.kill(1)==12&&HeroRules.kill(6)==22&&HeroRules.kill(30)==70);
        check(HeroRules.heal(25,4)==4&&HeroRules.heal(100,4)==8);
        check(HeroRules.regen(25,2)==.4f&&HeroRules.regen(100,2)==.1f);
        check(HeroRules.regen(20,3)==.6f&&HeroRules.regen(5,5)==1f);
        check(HeroRules.regen(50,2.5f)>.2499f&&HeroRules.regen(50,2.5f)<.2501f);
        check(HeroRules.regen(20,0)==0);
        check(HeroRules.heal(100,1)==.25f);
        check(HeroRules.shield(true)==.2f&&HeroRules.shield(false)==.8f);
        check(HeroRules.blast(2)==15&&HeroRules.blast(2.1)==10&&HeroRules.blast(4)==10&&HeroRules.blast(5)==5);
        for(int i=0;i<4;i++){
            int a=HeroRules.index(false,i),b=HeroRules.index(true,i);
            check(a==i&&b==i+4);
            check((HeroRules.timer(a)==HeroRules.timer(b))==(i==3));
        }
        check(java.util.Arrays.equals(HeroRules.cooldown,new int[]{30,90,105,130,15,45,35,130}));
        check(HeroRules.price(0)==1000&&HeroRules.price(1)==1100);
        check(HeroRules.cost(0)==100&&HeroRules.cost(4)==1600&&HeroRules.cost(5)==3200&&HeroRules.cost(255)>Integer.MAX_VALUE);
        check(HeroRules.coin(1)==200&&HeroRules.coin(5)==200&&HeroRules.coin(6)==400&&HeroRules.coin(10)==400&&HeroRules.coin(11)==600);
        check(Draft.Hero.PAIN.hp==50&&HeroRules.radius(4)==3&&HeroRules.radius(8)==2&&HeroRules.radius(12)==1.5f);
        check(Draft.Hero.ITACHI.hp==15&&Draft.Hero.SPIDERS.hp==25&&HeroRules.katon(15)==28);
        check(HeroRules.strain(0,0,0,0)==1&&HeroRules.strain(1,299,300,2)==2);
        check(HeroRules.strain(1,299,300,1)==4&&HeroRules.strain(4,299,300,3)==6);
        check(HeroRules.strain(6,300,300,0)==1&&HeroRules.strain(0,0,0,3)==5);
        check(Draft.Hero.BUTCHER.hp==50&&Draft.Hero.ARCHER.hp==25&&Draft.Hero.WARRIOR.hp==20);
        check(HeroRules.strain(3,159,160,0)==4&&HeroRules.strain(3,160,160,0)==1);
        check(Draft.Hero.ARTHAS.hp==30&&Draft.Hero.BERSERKER.hp==16);
        check(HeroRules.fury(16,16)==1&&HeroRules.fury(0,16)==1.35f&&HeroRules.fury(8,16)==1.175f);
        System.out.println("PASS: Sasuke stats, defense, blast, forms, cooldown mapping, healing and rewards");
    }
}
