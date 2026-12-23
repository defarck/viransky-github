package arena.core;
public class TrioTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        check(Draft.Hero.SPIRIT.hp==5&&Draft.Hero.PUPPET.hp==10&&Draft.Hero.JESTER.hp==20);
        check(TrioRules.fear(true,false,true,-1)==80);
        check(TrioRules.fear(false,true,false,0)==10);
        check(TrioRules.fear(false,false,true,1)==60);
        check(TrioRules.fear(false,false,false,0)==35);
        check(TrioRules.fear(false,false,true,-1)==0);
        check(TrioRules.blast(15,30)==25&&TrioRules.blast(5,3)==6&&TrioRules.blast(10,6)==12);
        for(String s:new String[]{"маг. урона","магический урон","физическим уроном","Физ. урон","чистого урона","чистый урон"})
            check(TrioRules.DAMAGE.matcher(s).matches());
        check(!TrioRules.DAMAGE.matcher("Защита от магии").find());
        System.out.println("PASS: Trio stats, fear, damage, Russian labels");
    }
}
