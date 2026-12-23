package arena.core;
import static arena.core.StashRules.*;
public class StashTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        for(int i=0;i<16;i++)check(unlocked((i&1)!=0,(i&2)!=0,(i&4)!=0,(i&8)!=0)==(i==9));
        var a=new ShopRules();
        var dagger=new Entry(12,1);
        for(int i=0;i<5;i++)a.recordPurchase(12);
        check(transfer(a,dagger,null)&&a.used==4&&a.count[12]==4);
        a.recordPurchase(48);a.recordPurchase(13);
        check(!transfer(a,null,dagger)&&a.count[12]==3&&a.used==5);
        check(transfer(a,new Entry(48,1),dagger)&&a.used==5&&a.cleaveRate()==0);
        check(!transfer(a,new Entry(48,1),null)&&a.used==5);
        check(transfer(a,new Entry(128,1),null)&&a.used==5);
        var b=new ShopRules();b.recordPurchase(18);
        check(b.cost(53)<3100);
        check(transfer(b,new Entry(18,1),null)&&b.cost(53)==3100);
        for(int k:new int[]{52,53,55,64}){
            var t=new ShopRules();
            for(int i=1;i<=ShopRules.levels[k].length;i++){
                t.recordPurchase(k);var e=new Entry(k,i);
                int stage=t.stage[k],value=t.resale(k);
                check(transfer(t,e,null)&&t.used==0&&t.count[k]==0&&t.stage[k]==0);
                check(transfer(t,null,e)&&t.used==1&&t.stage[k]==stage&&t.resale(k)==value);
            }
            t.recordPurchase(k);
            var max=new Entry(k,ShopRules.levels[k].length);
            check(transfer(t,max,null)&&t.stage[k]==1&&t.count[k]==1);
            check(!transfer(t,null,new Entry(k,1))&&t.stage[k]==1&&t.used==1);
            check(transfer(t,null,max)&&t.stage[k]==1&&t.count[k]==2);
        }
        for(int k:new int[]{19,23}){
            var t=new ShopRules();t.recordPurchase(k);t.recordPurchase(k);
            var e=new Entry(k,2);
            check(transfer(t,e,null)&&t.used==0&&t.count[k]==0);
            t.recordPurchase(k);
            check(!transfer(t,null,e)&&t.count[k]==1);
            check(transfer(t,new Entry(k,1),e)&&t.count[k]==2&&t.used==(k==19?1:0));
        }
        System.out.println("PASS: lobby lock, stash levels, hidden ingredients, limits and exchanges");
    }
}
