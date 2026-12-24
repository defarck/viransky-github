package arena.core;
import net.minecraft.network.chat.Component;
import arena.core.Draft.Hero;
final class TrioInfo {
    static final java.util.regex.Pattern GOLD=java.util.regex.Pattern.compile("(?iu)(?:[+−-]?\\d+[\\s\\u00a0]*)?\\bзол(?:от[а-яё]*|\\.)|\\bбаланс(?:\\s+золота)?(?:\\s*[:•]?\\s*[+−-]?\\d+)?");
    static final java.util.regex.Pattern COLORED=java.util.regex.Pattern.compile(GOLD.pattern()+"|"+TrioRules.DAMAGE.pattern(),java.util.regex.Pattern.CASE_INSENSITIVE|java.util.regex.Pattern.UNICODE_CASE);
    static Component paint(String text){
        var m=COLORED.matcher(text);
        if(!m.find())return Component.literal(text);
        var out=Component.empty();int pos=0;
        do{
            String part=m.group();
            int color=GOLD.matcher(part).matches()?0xffd34f:switch(Character.toLowerCase(part.charAt(0))){case 'м'->0xff78ce;case 'ф'->0xff5555;default->0x549aff;};
            out.append(text.substring(pos,m.start())).append(Component.literal(part).withColor(color));pos=m.end();
        }while(m.find());
        return out.append(text.substring(pos));
    }
    static java.util.List<Component> lore(String text){
        var lines=new java.util.ArrayList<Component>();
        int start=0;
        while(start<text.length()){
            int end=Math.min(start+38,text.length());
            if(end<text.length()){
                int space=text.lastIndexOf(' ',end);
                if(space>start)end=space;
                var match=COLORED.matcher(text);
                while(match.find())if(match.start()>start&&match.start()<end&&match.end()>end){
                    end=match.start();break;
                }
            }
            lines.add(paint(text.substring(start,end).strip()));
            start=end;while(start<text.length()&&text.charAt(start)==' ')start++;
        }
        return lines;
    }
    record Skill(String name,String icon,int cd,String desc){
        String timer(){return cd<0?"Пассивная":cd==0?"Без КД":cd+" с";}
    }
    static final Skill[] puppet={
        new Skill("Кукловод","string",25,"Нить на 15 с. Замедление II. Цель принимает 25% входящего физического урона за тебя."),
        new Skill("Дёргание ниточки","tripwire_hook",15,"Рывок и страх на 0,5–4 с. Убегающий враг останавливается на 1 с."),
        new Skill("Манипулятор","lead",-1,"Ближайший обычный моб бьётся за тебя. Через 10 с после гибели выбирается новый."),
        new Skill("Куклы","armor_stand",120,"Мечник и лучница в масках на 50 с. У каждой половина твоих HP и физического урона.")};
    static final Skill[] spirit={
        new Skill("Собиратель душ","soul_lantern",-1,"За убийство моба получаешь душу. Максимум 50."),
        new Skill("Поглощение","glistering_melon_slice",0,"5 душ дают +5 максимальных HP на 30 с. Каждый обмен действует отдельно."),
        new Skill("Поднять мёртвого","rotten_flesh",0,"5 душ за двух зомби, у каждого четверть твоих HP и физического урона."),
        new Skill("Захватчик разума","ender_eye",45,"Веди сферу прицелом. Попадание в игрока вызывает случайное действие каждые 0,5 с на 10 с."),
        new Skill("Бестелесность","phantom_membrane",30,"Невидимость и скорость I на 15 с. Мобы продолжают атаковать. При проходе сквозь врага магический урон 1 + волна/3. Интервал 1 с.")};
    static final Skill[] jester={
        new Skill("Клон","totem_of_undying",45,"Копия с 1 HP. Убийце на 30 с один эффект II — яд, слабость, слепота или замедление. Пятый исход — магический урон 10 + волна/3."),
        new Skill("Сладкие конфетки","sugar",18,"Сила II, скорость II, прыжок II или регенерация II на 3 с либо вдвое быстрее заряжается меч на 30 с."),
        new Skill("Шкатулка","chest",35,"До конца волны. Скелет с третью твоих HP и физического урона либо магический урон 5 + волна/3."),
        new Skill("Последний фокус","firework_rocket",130,"Активно: ставит такую же шкатулку, со скелетом или взрывом. Отдельная пассивка (КД 130 с): вместо смерти 1 HP, невидимость и неуязвимость на 3 с, магический урон 15 + волна/3.")};
    static Skill[] list(Hero h){return switch(h){case PUPPET->puppet;case JESTER->jester;case SPIRIT->spirit;default->null;};}
    static String details(Hero h){return String.join(" ",java.util.Arrays.stream(list(h)).map(Skill::desc).toList());}
}
