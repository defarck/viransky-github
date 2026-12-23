package arena.core;
import java.util.*;
class BotRulesTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        check(BotRules.additions(16,0,0,16)==16);
        check(BotRules.additions(16,0,1,16)==15);
        check(BotRules.additions(8,12,14,16)==2);
        check(BotRules.additions(2,16,16,16)==0);
        check(BotRules.stake(49)==0&&BotRules.stake(50)==50&&BotRules.stake(500)==100);
        for(int n=1;n<=16;n++){
            var rnd=new Random(n);
            var draft=new Draft(new Draft.Rules(1,16,1,1,1,1),rnd);
            for(int i=0;i<n;i++)check(draft.join(UUID.randomUUID()));
            draft.enter(Draft.Phase.BAN);
            for(var id:draft.members)BotRules.draft(draft,id,rnd);
            check(draft.votes.size()==n);
            for(int i=0;i<20;i++)draft.tick(true);
            check(draft.phase==Draft.Phase.PICK&&draft.banned.size()==Math.min(n,2));
            for(var id:draft.members)BotRules.draft(draft,id,rnd);
            check(draft.picks.size()==n&&draft.locked.size()==n);
            check(new HashSet<>(draft.picks.values()).size()==n);
            for(int i=0;i<20;i++)draft.tick(true);
            check(draft.phase==Draft.Phase.PREPARE);
        }
        System.out.println("PASS: 1–16 bot drafts, bans, distinct heroes, match cap and stake bounds");
    }
}
