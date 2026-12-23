package arena.core;
import java.util.*;
final class PrizePlan {
    static final int SIZE=8;
    static void frost(Random rng,int[] pool,int[] old,boolean eligible){
        if(eligible&&(old==null||Arrays.stream(old).noneMatch(v->v==61))&&rng.nextInt(100)<5)pool[rng.nextInt(pool.length)]=61;
    }
    static boolean due(int r){
        return switch(r){case 1,2,5,6,9,10,12,13,16,19->true;default->r>=21&&r%2==1;};
    }
    static int[] choices(Random r,int[] old){
        var pool=new ArrayList<Integer>();
        for(int i=0;i<61;i++){
            int id=i;
            if(old==null||Arrays.stream(old).noneMatch(k->k%100==id))pool.add(i);
        }
        Collections.shuffle(pool,r);
        int[] out=new int[SIZE];
        for(int i=0;i<SIZE;i++)out[i]=pool.get(i)+100*r.nextInt(31);
        return out;
    }
}
