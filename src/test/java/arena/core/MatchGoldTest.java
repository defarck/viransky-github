package arena.core;
import java.util.UUID;
public class MatchGoldTest {
    public static void main(String[] args){
        var f=new MatchGold();var a=UUID.randomUUID();var b=UUID.randomUUID();
        f.start(a);f.start(b);f.reward(a,1000);f.wallet.put(a,100);f.wallet.put(a,100000);
        assert f.total(a)==1000&&f.total(b)==0;
        f.reward(a,200);assert f.wallet.get(a)==100200&&f.total(a)==1200;
        f.wallet.put(a,Integer.MAX_VALUE-100);f.reward(a,200);assert f.wallet.get(a)==Integer.MAX_VALUE;
        f.remove(a);assert f.total(a)==0;
        f.start(a);f.reward(a,30);f.clear();assert f.total(a)==0&&f.wallet.isEmpty();
        System.out.println("PASS: TAB earnings separate from wallet, independent players, reset");
    }
}
