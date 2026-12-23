package arena.core;
import java.util.regex.Pattern;
final class TrioRules {
    static final Pattern DAMAGE=Pattern.compile("(?iu)(маг(?:ич[а-яё]*|[.]|ией|ия)?|физ(?:ич[а-яё]*|[.])?|чист[а-яё]+)\\s+урон[а-яё]*|\\bмагией\\b");
    static int fear(boolean air,boolean sneak,boolean sprint,double toward){
        if(air)return 80;
        if(sneak)return 10;
        if(sprint&&toward<-.25)return 0;
        if(sprint&&toward>.25)return 60;
        return 35;
    }
    static float blast(int base,int wave){return base+wave/3f;}
}
