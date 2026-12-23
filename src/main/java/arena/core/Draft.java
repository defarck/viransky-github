package arena.core;

import java.util.*;

/** Server-thread-only session state. Independent of Minecraft for tests. */
public final class Draft {
    public enum Phase { WAITING, COUNTDOWN, BAN, PICK, PREPARE, RUNNING }
    public enum Hero {
        PUPPET("Марионетка",2,10,1),
        WARRIOR("Воин",1,20,0),
        ARCHER("Лучник",1,25,2),
        BERSERKER("Берсерк",1,16,5),
        EMPEROR("Император",3,140,3),
        JESTER("Шут",2,20,2),
        GLADIATOR("Гладиатор",1,125,0),
        SPIRIT("Тёмный дух",2,5,1),
        ARTHAS("Артас",3,30,3),
        PAIN("Пейн",2,50,1),
        KING("Король",3,135,4),
        PALADIN("Паладин",3,150,3),
        BUTCHER("Мясник",1,50,5),
        DARK("Тёмный рыцарь",3,145,3),
        DOCTOR("Чумной доктор",2,90,4),
        SPIDERS("Король пауков",2,25,4),
        ITACHI("Итачи",2,15,1),
        SASUKE("Саске",3,25,3);
        public final String title,role;
        public final int hp,kind,skill;
        Hero(String title,int kind,int hp,int skill){
            this.title=title;this.kind=kind;this.hp=hp;this.skill=skill;
            role=title.equals("Саске")?"Танк":new String[]{"Все","Боец","Маг","Защитник"}[kind];
        }
    }
    public record Rules(int min,int max,int countdown,int ban,int pick,int prepare) {
        public Rules {
            if(min<1||max<min||max>16||countdown<1||ban<1||pick<1||prepare<1||countdown>600||ban>600||pick>600||prepare>600)
                throw new IllegalArgumentException("Invalid arena rules");
        }
    }
    final Rules rules;
    final Set<UUID> members=new LinkedHashSet<>();
    final Map<UUID,Hero> votes=new HashMap<>(), picks=new HashMap<>();
    final Set<UUID> locked=new HashSet<>();
    final Set<Hero> banned=EnumSet.noneOf(Hero.class);
    final Random random;
    Phase phase=Phase.WAITING;
    int ticks=0;
    boolean forced;
    Draft(Rules rules,Random random){this.rules=rules;this.random=random;}
    boolean join(UUID id){
        if(members.contains(id))return true;
        if((phase!=Phase.WAITING&&phase!=Phase.COUNTDOWN)||members.size()>=rules.max)return false;
        return members.add(id);
    }
    void leave(UUID id){
        offers.remove(id);members.remove(id);votes.remove(id);picks.remove(id);locked.remove(id);
        if(members.isEmpty())reset();
        else if(!forced && members.size()<rules.min && phase.ordinal()<Phase.PREPARE.ordinal())reset();
    }
    void reset(){
        phase=Phase.WAITING;ticks=0;forced=false;offers.clear();votes.clear();picks.clear();locked.clear();banned.clear();
    }
    int duration(){
        return switch(phase){
            case COUNTDOWN->rules.countdown;
            case BAN->rules.ban;
            case PICK->rules.pick;
            case PREPARE->rules.prepare;
            default->0;
        };
    }
    int seconds(){return (ticks+19)/20;}
    void enter(Phase next){phase=next;ticks=20*duration();}
    boolean forceStart(){
        if(members.isEmpty()||(phase!=Phase.WAITING&&phase!=Phase.COUNTDOWN))return false;
        forced=true;enter(Phase.BAN);return true;
    }
    boolean vote(UUID id,Hero hero){
        if(phase!=Phase.BAN||!members.contains(id))return false;
        if(votes.containsValue(hero))return false;votes.put(id,hero);return true;
    }
    final Map<UUID,List<Hero>> offers=new HashMap<>();
    List<Hero> offer(UUID id,int count){
        var list=offers.computeIfAbsent(id,k->new ArrayList<>());
        list.removeIf(h->banned.contains(h)||picks.containsValue(h)&&(count==6||picks.get(id)!=h));
        if(list.size()<count){
            var pool=new ArrayList<>(available());pool.removeAll(picks.values());pool.removeAll(list);
            Collections.shuffle(pool,random);
            list.addAll(pool.subList(0,Math.min(count-list.size(),pool.size())));
        }
        return list;
    }
    int mask(UUID id,int count){int bits=0;for(var h:offer(id,count))bits|=1<<h.ordinal();return bits;}
    boolean pick(UUID id,Hero hero){
        if(phase!=Phase.PICK||!members.contains(id)||banned.contains(hero)||locked.contains(id))return false;
        if(!offer(id,4).contains(hero))return false;picks.put(id,hero);return true;
    }
    boolean confirm(UUID id){return phase==Phase.PICK&&members.contains(id)&&picks.containsKey(id)&&locked.add(id);}
    long voteCount(Hero h){return votes.values().stream().filter(x->x==h).count();}
    List<Hero> available(){return Arrays.stream(Hero.values()).filter(h->!banned.contains(h)).toList();}
    void tick(boolean hasArenas){
        if(members.isEmpty()){reset();return;}
        if(phase==Phase.WAITING){
            if(members.size()>=rules.min && hasArenas)enter(Phase.COUNTDOWN);
            return;
        }
        if(phase==Phase.RUNNING)return;
        if(phase==Phase.COUNTDOWN && (!hasArenas||(!forced&&members.size()<rules.min))){reset();return;}
        if(--ticks>0)return;
        switch(phase){
            case COUNTDOWN->enter(Phase.BAN);
            case BAN->{
                var candidates=new ArrayList<>(Arrays.asList(Hero.values()));
                Collections.shuffle(candidates,random);
                candidates.sort(Comparator.comparingLong(this::voteCount).reversed());
                candidates.stream().filter(h->voteCount(h)>0).limit(2).forEach(banned::add);
                enter(Phase.PICK);
            }
            case PICK->{
                
                for(UUID id:members)if(!picks.containsKey(id)){var choices=offer(id,4);picks.put(id,choices.get(random.nextInt(choices.size())));}offers.clear();
                enter(Phase.PREPARE);
            }
            case PREPARE->enter(Phase.RUNNING);
            default->{}
        }
    }
}
