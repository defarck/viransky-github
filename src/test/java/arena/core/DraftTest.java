package arena.core;
import java.util.*;
import static arena.core.Draft.*;

public class DraftTest {
    static int checks;
    static void check(boolean b){checks++;if(!b)throw new AssertionError("Failed check "+checks);}
    static void advance(Draft d,int n,boolean arena){for(int i=0;i<n;i++)d.tick(arena);}
    static Draft create(){return new Draft(new Rules(2,16,1,1,1,1),new Random(12));}
    public static void main(String[] args){
        UUID a=UUID.randomUUID(),b=UUID.randomUUID(),c=UUID.randomUUID();
        Draft d=create();
        check(d.join(a));advance(d,50,true);check(d.phase==Phase.WAITING);
        check(d.join(b));advance(d,1,false);check(d.phase==Phase.WAITING);
        advance(d,1,true);check(d.phase==Phase.COUNTDOWN&&d.seconds()==1);
        d.leave(b);check(d.phase==Phase.WAITING&&d.seconds()==0);
        d.join(b);advance(d,21,true);check(d.phase==Phase.BAN);
        check(!d.join(c));check(!d.vote(c,Hero.WARRIOR));check(!d.pick(a,Hero.WARRIOR));
        check(d.vote(a,Hero.PAIN));check(!d.vote(b,Hero.PAIN));check(d.vote(b,Hero.WARRIOR));
        check(d.voteCount(Hero.PAIN)==1&&d.voteCount(Hero.WARRIOR)==1);
        advance(d,20,true);check(d.phase==Phase.PICK&&d.banned.size()==2);
        check(d.banned.contains(Hero.PAIN)&&d.banned.contains(Hero.WARRIOR));
        check(!d.pick(a,Hero.PAIN));check(!d.confirm(a));check(d.offer(a,4).size()==4);var chosen=d.offer(a,4).get(0);check(d.pick(a,chosen));check(!d.pick(b,chosen));check(d.confirm(a));
        check(!d.pick(a,Hero.ARCHER));advance(d,20,true);
        check(d.phase==Phase.PREPARE&&d.picks.size()==2&&d.picks.get(a)==chosen);
        check(!d.banned.contains(d.picks.get(b)));advance(d,19,true);check(d.phase==Phase.PREPARE);
        advance(d,1,true);check(d.phase==Phase.RUNNING);
        d.leave(a);d.leave(b);check(d.phase==Phase.WAITING&&d.picks.isEmpty()&&d.banned.isEmpty()&&d.locked.isEmpty());
        check(!d.forceStart());d.join(a);check(d.forceStart());advance(d,20,true);check(d.phase==Phase.PICK&&d.banned.isEmpty());
        advance(d,40,true);check(d.phase==Phase.RUNNING&&d.picks.size()==1);
        d=create();for(int i=0;i<16;i++)check(d.join(UUID.randomUUID()));check(!d.join(UUID.randomUUID()));
        d.forceStart();advance(d,40,true);check(new HashSet<>(d.picks.values()).size()==16);d.reset();check(d.phase==Phase.WAITING&&d.members.size()==16);
        System.out.println("PASS: "+checks+" assertions");
    }
}
