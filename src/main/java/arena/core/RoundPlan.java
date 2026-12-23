package arena.core;
import java.util.Random;
final class RoundPlan {
    record Wave(String name,String... packs){
        int batchAt(int ticks){return ticks>=0&&ticks%40==0&&ticks/40<packs.length?ticks/40:-1;}
        boolean complete(int ticks){return ticks>=40*(packs.length-1);}
        int size(int i){return packs[i].split(" ").length;}
        String kind(int i){return packs[i].split(" ")[0];}
        int count(){int n=0;for(int i=0;i<packs.length;i++)n+=size(i);return n;}
    }
    static String pack(String id,int n){return (id+" ").repeat(n).trim();}
    static Wave repeat(String name,String id,int n,int times){
        var packs=new String[times];java.util.Arrays.fill(packs,pack(id,n));return new Wave(name,packs);
    }
    static final Wave[] waves={
        repeat("Скелеты-наездники","rider",2,3),
        new Wave("Король зомби",pack("baby",5),pack("baby",5),"king"),
        repeat("Скелеты","skeleton",5,3),repeat("Эндермиты","endermite",4,3),
        repeat("Свинозомби","zombified_piglin",2,3),repeat("Чешуйницы","silverfish",5,3),
        repeat("Пещерные пауки","cave_spider",2,3),
        new Wave("Разбойники","vindicator vindicator","vindicator vindicator","evoker"),
        repeat("Микс","mix",3,2),repeat("Зомби-воины","warrior",2,2),
        repeat("Токсичные ткачи","venomloom",2,2),
        new Wave("Адский легион",pack("blaze",3),pack("wither_skeleton",3)),
        repeat("Слизни","slime",2,3),repeat("Волки","wolf",3,2)
    };
    final int golem,athena,mage;
    final Wave[] order=waves.clone();final Random rng;final java.util.ArrayList<Wave[]> cycles=new java.util.ArrayList<>();
    RoundPlan(Random r){rng=r;cycles.add(order);java.util.Collections.shuffle(java.util.Arrays.asList(order),r);golem=25+r.nextInt(6);athena=38+r.nextInt(5);mage=50+r.nextInt(3);}
    Wave at(int n){
        if(n==golem)return new Wave("Босс • Голем","iron_golem");
        if(n==athena)return new Wave("Босс • Афина","athena");
        if(n==mage)return new Wave("Босс • Иллюзионист","illusionist");
        int index=n-1-(n>golem?1:0)-(n>athena?1:0)-(n>mage?1:0);
        while(cycles.size()<=index/waves.length){
            var next=waves.clone();do{java.util.Collections.shuffle(java.util.Arrays.asList(next),rng);}while(next[0]==cycles.getLast()[waves.length-1]);
            cycles.add(next);
        }
        return cycles.get(index/waves.length)[index%waves.length];
    }
    static boolean bookRoll(int roll){return roll==0;}
    static int price(int slot){return switch(slot){case 28,29,30->1000;default->0;};}
}
