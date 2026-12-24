package arena.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.*;
import net.minecraft.world.level.storage.LevelResource;

import java.util.*;
import java.nio.file.*;
import java.io.*;
import org.slf4j.LoggerFactory;

import static net.minecraft.commands.Commands.*;
import static arena.core.Draft.*;

public final class Core implements ModInitializer {
    static final Map<MinecraftServer,Session> worlds=new IdentityHashMap<>();
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger("ArenaCore");
    static final Item[] ICONS={Items.IRON_SWORD,Items.BLAZE_ROD,Items.SHEARS,Items.SHIELD,Items.BONE,Items.IRON_AXE};
    static Component c(String s){return TrioInfo.paint(s);}
    record Point(String dim,double x,double y,double z,float yaw,float pitch) {
        static Point at(ServerPlayer p){return new Point(p.level().dimension().identifier().toString(),p.getX(),p.getY(),p.getZ(),p.getYRot(),p.getXRot());}
        static Point parse(String s){
            String[] a=s.split(",");
            return new Point(a[0],Double.parseDouble(a[1]),Double.parseDouble(a[2]),Double.parseDouble(a[3]),Float.parseFloat(a[4]),Float.parseFloat(a[5]));
        }
        String encode(){return dim+","+x+","+y+","+z+","+yaw+","+pitch;}
        ServerLevel level(MinecraftServer s){return s.getLevel(ResourceKey.create(Registries.DIMENSION,Identifier.parse(dim)));}
        boolean go(ServerPlayer p,MinecraftServer s){
            var l=level(s);return l!=null&&p.teleportTo(l,x,y,z,Set.of(),yaw,pitch,true);
        }
    }
    private record Snapshot(Point point,GameType mode,double baseHp,float health){
        static Snapshot of(ServerPlayer p){return new Snapshot(Point.at(p),p.gameMode(),p.getAttribute(Attributes.MAX_HEALTH).getBaseValue(),p.getHealth());}
        String encode(){return point.encode()+";"+mode.name()+";"+baseHp+";"+health;}
        static Snapshot parse(String s){var a=s.split(";");return new Snapshot(Point.parse(a[0]),GameType.valueOf(a[1]),Double.parseDouble(a[2]),Float.parseFloat(a[3]));}
        void restore(ServerPlayer p,MinecraftServer server){
            p.closeContainer();
            p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(baseHp);
            p.setHealth(Math.min(health,p.getMaxHealth()));
            p.setGameMode(mode);
            point.go(p,server);
        }
    }
    static final class Session {
        final Bots bots=new Bots(this);
        final Map<UUID,Sasuke> ninja=new HashMap<>();
        final Map<UUID,Shop> stores=new HashMap<>();
        Shop shop(UUID id){return stores.computeIfAbsent(id,k->new Shop());}
        void equip(ServerPlayer p,Hero hero){var id=p.getUUID();
                        if(TrioInfo.list(hero)!=null)ninja.computeIfAbsent(id,k->new Trio(hero,p)).equip(p);
                        if(hero==Hero.ARTHAS||hero==Hero.BERSERKER)ninja.computeIfAbsent(id,k->new Winter(hero==Hero.BERSERKER)).equip(p);
                        if(Fighters.index(hero)>=0)ninja.computeIfAbsent(id,k->new Fighters(hero)).equip(p);
                        if(hero==Hero.ITACHI||hero==Hero.SPIDERS)ninja.computeIfAbsent(id,k->new Duo(hero==Hero.ITACHI)).equip(p);
                        if(hero==Hero.PAIN)ninja.computeIfAbsent(id,k->new Pain()).equip(p);
                        if(hero==Hero.SASUKE)ninja.computeIfAbsent(id,k->new Sasuke()).equip(p);
        }
        int price(UUID id,int k){
            if(RoundPlan.price(k)==0)return 0;
            var b=bonus.get(id);return HeroRules.price(b==null?0:b.counts[k-28]);
        }
        float regen(ServerPlayer p){
            var b=bonus.get(p.getUUID());
            var a=ninja.get(p.getUUID());
            int base=a instanceof Trio t?(t.hero==Hero.SPIRIT?5:1):a instanceof Winter winter&&winter.rage?3:a==null?0:a instanceof Fighters||a instanceof Duo duo&&duo.eye?1:2;
            float effectiveHp=a instanceof Winter winter&&!winter.rage?p.getMaxHealth()/(winter.found?1.26f:1.2f):a instanceof Pain||a instanceof Fighters f&&f.base==0?p.getMaxHealth()/2:p.getMaxHealth();
            float points=Winter.mult(p)*(base+(b==null?0:b.regen))+shop(p.getUUID()).healing(p);
            return Wards.regen(p)*Relics.regen(this,p)*HeroRules.regen(effectiveHp,points);
        }
        final Prizes prizes=new Prizes();
        final Set<UUID> afterLoss=new HashSet<>();
        boolean multiplayer;
        void autoRespawn(ServerPlayer p,boolean enabled){
            var type=net.minecraft.network.protocol.game.ClientboundGameEventPacket.IMMEDIATE_RESPAWN;
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundGameEventPacket(type,enabled?1f:0f));
        }
        boolean checkEnd(){
            for(var id:List.copyOf(draft.members)){
                var p=player(id);
                if(p==null||!p.isAlive())continue;
                if(lives.getOrDefault(id,0)<=0){
                    say(p.getName().getString()+" выбывает • Жизни закончились");
                    if(draft.members.size()==1)say("Игра окончена • Волна "+waves.round);
                    leave(p);
                }else if(afterLoss.remove(id))prizes.offer(p);
            }
            if(draft.members.isEmpty()){stop();return true;}
            if(!Balance.over(multiplayer,draft.members.size()))return false;
            var winner=player(draft.members.iterator().next());
            if(winner==null||!winner.isAlive())return true;
            say("Победитель • "+winner.getName().getString());
            stop();return true;
        }
        void rules(){
            if(lobby==null&&arenas.isEmpty())return;
            for(var w:server.getAllLevels()){
                var rules=w.getGameRules();
                rules.set(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY,true,server);
                rules.set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS,false,server);
                rules.set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME,false,server);
                rules.set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_WEATHER,false,server);
                w.resetWeatherCycle();
                w.dimensionType().defaultClock().ifPresent(clock->server.clockManager().moveToTimeMarker(clock,net.minecraft.world.clock.ClockTimeMarkers.WAKE_UP_FROM_SLEEP));
            }
        }
        final MinecraftServer server;
        final Path file, recovery;
        final Draft draft;
        final Waves waves=new Waves();
        final Map<String,Point> spawns=new TreeMap<>();
        final Map<String,Point> arenas=new TreeMap<>();
        final Map<UUID,Snapshot> snapshots=new HashMap<>();
        final Map<UUID,String> assigned=new LinkedHashMap<>();
        final Map<UUID,Traders.Bonuses> bonus=new HashMap<>();
        final Map<UUID,UUID> predictions=new HashMap<>();
        final Map<UUID,Double> damage=new HashMap<>();
        final Map<UUID,int[]> ready=new HashMap<>();
        final MatchGold funds=new MatchGold();
        final Map<UUID,Integer> gold=funds.wallet, lives=new HashMap<>();
        Point lobby,entry;
        Islands build;
        final ServerBossEvent bar=new ServerBossEvent(UUID.randomUUID(),c("Арена"),BossEvent.BossBarColor.YELLOW,BossEvent.BossBarOverlay.PROGRESS);
        Phase shown=Phase.WAITING;
        Session(MinecraftServer s){
            server=s;
            var dir=s.getWorldPath(LevelResource.ROOT).resolve("arena-core");
            file=dir.resolve("settings.properties");recovery=dir.resolve("players.properties");
            Properties props=read(file);
            Rules rules;
            try {
                rules=new Rules(num(props,"min",2),num(props,"max",16),num(props,"countdown",30),num(props,"ban",20),num(props,"pick",30),num(props,"prepare",20));
            }catch(RuntimeException e){LOG.warn("Invalid arena config, using defaults",e);rules=new Rules(2,16,30,20,30,20);}
            draft=new Draft(rules,new Random());
            for(String key:props.stringPropertyNames()){
                try{
                    if(key.equals("entry"))entry=Point.parse(props.getProperty(key));
                    else if(key.startsWith("duel."))waves.fight.points.put(key.substring(5),Point.parse(props.getProperty(key)));
                    else if(key.equals("lobby"))lobby=Point.parse(props.getProperty(key));
                    else if(key.startsWith("spawn."))spawns.put(key.substring(6),Point.parse(props.getProperty(key)));
                    else if(key.startsWith("arena."))arenas.put(key.substring(6),Point.parse(props.getProperty(key)));
                }catch(RuntimeException e){LOG.warn("Invalid location {}",key,e);}
            }
            Properties stored=read(recovery);
            for(String k:stored.stringPropertyNames()){
                try{snapshots.put(UUID.fromString(k),Snapshot.parse(stored.getProperty(k)));}
                catch(RuntimeException e){LOG.warn("Invalid saved player {}",k,e);}
            }
            if(!Files.exists(file))save();
        }
        static Properties read(Path path){
            var p=new Properties();
            try{if(Files.exists(path))try(var in=Files.newInputStream(path)){p.load(in);}}
            catch(IOException e){LOG.error("Cannot read {}",path,e);}
            return p;
        }
        static int num(Properties p,String name,int value){return Integer.parseInt(p.getProperty(name,""+value));}
        static boolean write(Path path,Properties props){
            try {
                Files.createDirectories(path.getParent());
                Path tmp=path.resolveSibling(path.getFileName()+".tmp");
                try(var out=Files.newOutputStream(tmp)){props.store(out,"Arena Core");}
                try{Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
                catch(AtomicMoveNotSupportedException ex){Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);}
                return true;
            }catch(IOException e){LOG.error("Cannot write {}",path,e);return false;}
        }
        boolean save(){
            var p=new Properties();var r=draft.rules;
            p.setProperty("min",""+r.min());p.setProperty("max",""+r.max());p.setProperty("countdown",""+r.countdown());
            p.setProperty("ban",""+r.ban());p.setProperty("pick",""+r.pick());p.setProperty("prepare",""+r.prepare());
            if(entry!=null)p.setProperty("entry",entry.encode());
            if(lobby!=null)p.setProperty("lobby",lobby.encode());
            waves.fight.points.forEach((k,v)->p.setProperty("duel."+k,v.encode()));
            spawns.forEach((k,v)->p.setProperty("spawn."+k,v.encode()));
            arenas.forEach((k,v)->p.setProperty("arena."+k,v.encode()));return write(file,p);
        }
        boolean saveSnapshots(){
            var p=new Properties();snapshots.forEach((id,v)->p.setProperty(id.toString(),v.encode()));return write(recovery,p);
        }
        List<Map.Entry<String,Point>> usable(){return arenas.entrySet().stream().filter(e->e.getValue().level(server)!=null).toList();}
        ServerPlayer player(UUID id){var bot=bots.player(id);return bot!=null?bot:server.getPlayerList().getPlayer(id);}
        void say(String s){for(UUID id:draft.members){var p=player(id);if(p!=null)p.sendSystemMessage(c(s));}}
        boolean protectedPlayer(ServerPlayer p){return waves.fight.frozen(p)||draft.members.contains(p.getUUID())&&draft.phase!=Phase.RUNNING;}
        void restore(ServerPlayer p){
            var snap=snapshots.get(p.getUUID());
            if(snap!=null){snap.restore(p,server);snapshots.remove(p.getUUID());saveSnapshots();}
        }
        void join(ServerPlayer p){
            if(build!=null){p.sendSystemMessage(c("Карта строится"));return;}
            UUID id=p.getUUID();
            if(draft.members.contains(id)){p.sendSystemMessage(c("Ты уже в очереди. /csc status"));return;}
            if(lobby==null||lobby.level(server)==null){p.sendSystemMessage(c("Администратор ещё не назначил лобби."));return;}
            if(!p.isAlive()){p.sendSystemMessage(c("Сначала возродись."));return;}
            restore(p);
            if(!draft.join(id)){p.sendSystemMessage(c("Матч уже начался или лобби заполнено."));return;}
            if(!Bots.fake(p))snapshots.put(id,Snapshot.of(p));
            if(!Bots.fake(p)&&!saveSnapshots()){
                snapshots.remove(id);draft.leave(id);p.sendSystemMessage(c("Не удалось сохранить состояние. Вход отменён."));return;
            }
            p.closeContainer();p.stopRiding();
            if(!lobby.go(p,server)){draft.leave(id);restore(p);return;}
            p.setGameMode(GameType.ADVENTURE);
            if(!Bots.fake(p)&&!net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p,Panel.ID))bar.addPlayer(p);
            sync(p,false);
            say(p.getName().getString()+" вошёл в лобби ("+draft.members.size()+"/"+draft.rules.max()+")");
        }
        void leave(ServerPlayer p){leave(p,false);}
        void leave(ServerPlayer p,boolean disconnect){
            UUID id=p.getUUID();
            if(!draft.members.contains(id))return;
            if(waves.duel(p))waves.fight.finish(this,id,true);
            if(draft.members.size()==1)waves.reset();
            prizes.offers.remove(id);Gear.pending.remove(id);waves.clear(id);Traders.clear(p);bonus.remove(id);predictions.remove(id);damage.remove(id);ready.remove(id);
            var store=stores.remove(id);if(store!=null)store.clear(p);afterLoss.remove(id);var removed=ninja.remove(id);if(removed!=null)removed.clear();
            if(shown==Phase.RUNNING||shown==Phase.PREPARE){
                p.closeContainer();p.removeAllEffects();p.getInventory().clearContent();
                p.inventoryMenu.broadcastFullState();
                if(!disconnect)autoRespawn(p,p.level().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.IMMEDIATE_RESPAWN));
            }
            draft.leave(id);assigned.remove(id);funds.remove(id);lives.remove(id);bar.removePlayer(p);
            if(!disconnect){
                if(!Bots.fake(p)&&net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p,Panel.ID))net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,new Panel(""));
                restore(p);
            }
            p.sendSystemMessage(c("Ты покинул арену."));
            if(p instanceof BotPlayer bot)bots.remove(bot);
        }
        void stop(){
            afterLoss.clear();ninja.values().forEach(Sasuke::clear);ninja.clear();multiplayer=false;waves.reset();
            for(UUID id:List.copyOf(draft.members)){
                var p=player(id);if(p!=null)leave(p);else draft.leave(id);
            }
            stores.clear();draft.reset();assigned.clear();ready.clear();bonus.clear();predictions.clear();damage.clear();funds.clear();lives.clear();bar.removeAllPlayers();shown=Phase.WAITING;
        }
        String title(){
            return switch(draft.phase){
                case WAITING->"Зал ожидания · "+draft.members.size()+"/"+draft.rules.max()+" · арен "+usable().size();
                case COUNTDOWN->"Начало через "+draft.seconds()+" с";
                case BAN->"Бан героев · "+draft.seconds()+" с";
                case PICK->"Выбор героя · "+draft.seconds()+" с";
                case PREPARE->"Подготовка · "+draft.seconds()+" с";
                case RUNNING->"Волна "+waves.round+" • "+waves.name();
            };
        }
        void tick(){
            if(build!=null)build.tick();
            if(server.getTickCount()%20==0&&(lobby!=null||!arenas.isEmpty()))for(var w:server.getAllLevels())if(w.isRaining()||w.isThundering())w.resetWeatherCycle();
            for(UUID id:List.copyOf(draft.members)){
                if(player(id)==null){if(waves.fight.pair.containsKey(id))waves.fight.finish(this,id,true);draft.leave(id);assigned.remove(id);funds.remove(id);lives.remove(id);}
            }
            for(var id:draft.members){
                var p=player(id);if(p!=null){if(noFood(p)&&p.isUsingItem()&&p.getUseItem().has(net.minecraft.core.component.DataComponents.CONSUMABLE))p.stopUsingItem();p.getFoodData().setFoodLevel(20);p.getFoodData().setSaturation(0);}
            }
            boolean enough=usable().size()>=draft.members.size()&&lobby!=null&&lobby.level(server)!=null;
            bots.draftTick();
            draft.tick(enough);
            if(shown!=draft.phase){
                shown=draft.phase;
                if(shown==Phase.BAN||shown==Phase.PICK){
                    if(shown==Phase.PICK)say("Заблокированы: "+(draft.banned.isEmpty()?"никто":String.join(", ",draft.banned.stream().map(h->h.title).toList())));
                    for(UUID id:draft.members){var p=player(id);if(p!=null)menu(p);}
                }else if(shown==Phase.PREPARE){
                    if(!enough){say("Недостаточно доступных арен. Матч отменён.");stop();return;}
                    multiplayer=draft.members.size()>1;
                    int i=0;var spots=new ArrayList<>(usable());if(entry!=null)Collections.shuffle(spots);
                    for(UUID id:List.copyOf(draft.members)){
                        var p=player(id);if(p==null)continue;
                        p.closeContainer();
                        var spot=spots.get(i++);var hero=draft.picks.get(id);
                        if(!waves.duel(p)&&!lobby.go(p,server)){say("Ошибка телепортации. Матч отменён.");stop();return;}
                        assigned.put(id,spot.getKey());
                        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hero.hp);p.setHealth(p.getMaxHealth());
                        equip(p,hero);
                        autoRespawn(p,true);funds.start(id);lives.put(id,hero==Hero.PAIN?4:3);
                        p.sendSystemMessage(c("Герой: "+hero.title+" | Золото: 500 | Жизни: "+lives.get(id)+" | Арена: "+spot.getKey()));
                    }
                    waves.fight.announce(this);
                }else if(shown==Phase.RUNNING){waves.begin(this);}
                else if(shown==Phase.WAITING){
                    for(UUID id:draft.members){var p=player(id);if(p!=null){p.closeContainer();if(lobby!=null)lobby.go(p,server);}}
                    say("Ожидание игроков. Отсчёт сброшен.");
                }
            }
            if(draft.phase==Phase.PREPARE)waves.fight.lobbyTick(this);
            if(draft.phase==Phase.RUNNING){if(checkEnd())return;waves.tick(this);}
            bots.tick();
            if(draft.phase==Phase.RUNNING)for(UUID id:draft.members){
                var q=player(id);if(q==null||!q.isAlive())continue;
                Gear.tick(q,waves.mobs.containsKey(id),waves.duel(q));
                shop(id).tick(this,q);var hero=ninja.get(id);
                if(hero!=null&&(!Duo.stunned(this,q)||hero instanceof Trio||hero instanceof Winter||hero instanceof Fighters||hero instanceof Duo||!Sasuke.combat(this,q))){int before=hero.visual();hero.tick(this,q);if(before!=hero.visual())for(var viewer:draft.members){var online=player(viewer);if(online!=null)sync(online,false);}}
                if(server.getTickCount()%20==0&&q.isAlive()&&q.getHealth()<q.getMaxHealth()){
                    float amount=regen(q);
                    if(amount>0)q.setHealth(Math.min(q.getMaxHealth(),q.getHealth()+amount));
                }
                double current=Traders.damage(q);
                if(!Objects.equals(damage.put(id,current),current)&&server.getTickCount()%10!=0)sync(q,false);
            }
            if(server.getTickCount()%10==0)for(UUID id:draft.members){
                var p=player(id);if(p!=null)sync(p,false);
            }
            bar.setName(c(title()));
            bar.setProgress(draft.duration()==0?1:Math.clamp((float)draft.ticks/(20*draft.duration()),0,1));
        }
        void sync(ServerPlayer p,boolean open){
            UUID id=p.getUUID();
            if(Bots.fake(p)||!net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p,Panel.ID))return;
            var h=draft.picks.get(id);
            int mask=0;
            for(var b:draft.banned)mask|=1<<b.ordinal();
            if(draft.phase==Phase.BAN)for(var vote:draft.votes.values())mask|=1<<vote.ordinal();
            boolean cookie=shop(id).cookie;
            int options=cookie?draft.mask(id,6):draft.phase==Phase.PICK?draft.mask(id,4):0;
            String line=(cookie?"PICK":draft.phase)+";"+(cookie&&draft.phase==Phase.RUNNING?(waves.fighting?draft.rules.prepare():Math.max(0,(waves.left+19)/20)):draft.seconds())+";"+(cookie?draft.rules.prepare():draft.duration())+";"+draft.members.size()+";"+draft.rules.max()+";"+mask+";"+(h==null?-1:h.ordinal())+";"+gold.getOrDefault(id,0)+";"+lives.getOrDefault(id,0)+";"+open+";"+(!cookie&&draft.locked.contains(id));
            line+=";"+(Gear.blockThrow(p)?1:0)+";"+price(id,28)+";"+price(id,29)+";"+price(id,30)+";"+(ninja.get(id) instanceof Duo duo?duo.meter:0)+";"+options;
            int[] cd=ready.computeIfAbsent(id,k->new int[6]);
            var ninjaState=ninja.get(id);
            for(int j=0;j<6;j++)line+=";"+(ninjaState==null?Math.max(0,(cd[j]-server.getTickCount()+19)/20):ninjaState.cd(j,server.getTickCount()));
            line+=";"+String.format(Locale.ROOT,"%.1f",Traders.damage(p));
            
            line+=";"+String.format(Locale.ROOT,"%.2f",regen(p))+";"+waves.info(this,p)+";"+Arrays.stream(Hero.values()).map(hero->""+draft.voteCount(hero)).collect(java.util.stream.Collectors.joining(","));
            for(var u:draft.members){var q=player(u);if(q!=null)line+=";"+q.getName().getString();}
            if(draft.phase==Phase.RUNNING||draft.phase==Phase.PREPARE){
                for(var u:draft.members){
                    var q=player(u);var hero=draft.picks.get(u);if(q==null)continue;
                    line+=";"+q.getName().getString()+","+(hero==null?"—":hero.title)+","+lives.getOrDefault(u,0)+","+funds.total(u)+","+((ninja.containsKey(u)?ninja.get(u).visual():0)|(shop(u).cloak>0?32:0));
                }
            }
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,new Panel(line+";"+shop(id).status(this)+shop(id).stash.state(this,p)));
        }
        void menu(ServerPlayer p){
            if(Bots.fake(p))return;
            if(draft.members.contains(p.getUUID())&&shop(p.getUUID()).cookie){sync(p,true);return;}
            if(!draft.members.contains(p.getUUID())||(draft.phase!=Phase.BAN&&draft.phase!=Phase.PICK)){p.sendSystemMessage(c("Выбор сейчас недоступен."));return;}
            if(net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p,Panel.ID)){sync(p,true);return;}
            var phase=draft.phase;
            p.openMenu(new SimpleMenuProvider((id,inv,pl)->new HeroMenu(id,inv,this,phase),c(phase==Phase.BAN?"Бан героя • нажми на карточку":"Выбор героя • нажми на карточку")));
        }
    }
    public static float scaleHit(ServerPlayer victim,ServerLevel w,net.minecraft.world.damagesource.DamageSource src,float damage){
        var s=worlds.get(w.getServer());
        if(s!=null&&damage>0&&s.waves.fighting&&src.getEntity() instanceof net.minecraft.world.entity.Mob m&&m.entityTags().contains("arena.wave")&&s.waves.mobs.containsKey(victim.getUUID())){
            var bonus=s.bonus.get(victim.getUUID());
            float hit=Balance.hit(s.waves.round,bonus==null?0:bonus.damage,m.entityTags().contains("arena.boss"));
            if(m.entityTags().contains("arena.stone"))hit=Math.max(1,hit*.35f);if(m.entityTags().contains("arena.critical"))hit*=2;
            damage=hit*Overtime.damage(s.waves.left);
        }
        var ninja=s==null?null:s.ninja.get(victim.getUUID());
        return ninja==null?damage:ninja.protect(victim,src,damage);
    }
    public static boolean phasing(net.minecraft.world.entity.Entity e){
        if(!(e instanceof ServerPlayer p))return false;var t=Trio.of(p);return t!=null&&t.hero==Hero.SPIRIT&&t.visual()!=0;
    }
    public static boolean hidden(ServerPlayer p){var s=worlds.get(p.level().getServer());return s!=null&&(s.ninja.get(p.getUUID()) instanceof Duo it&&it.hidden>0||s.ninja.get(p.getUUID()) instanceof Trio t&&t.visual()!=0);}
    public static boolean skillToken(net.minecraft.world.item.ItemStack t){return Sasuke.token(t)||Shop.key(t)>=0;}
    public static boolean guarded(net.minecraft.world.entity.Mob baby){
        if(!(baby.level() instanceof ServerLevel w))return false;
        var s=worlds.get(w.getServer());if(s==null)return false;
        for(var team:s.waves.mobs.values())if(team.contains(baby))
            return team.stream().anyMatch(m->m.isAlive()&&m.entityTags().contains("arena.king"));
        return false;
    }
    public static void child(net.minecraft.world.entity.Mob parent,net.minecraft.world.entity.Mob mob){
        if(!(parent.level() instanceof ServerLevel w)||!parent.entityTags().contains("arena.wave"))return;
        var s=worlds.get(w.getServer());if(s==null)return;
        for(var team:s.waves.mobs.values())if(team.contains(parent)){
            if(team.contains(mob))return;
            mob.addTag("arena.wave");
            if(mob instanceof net.minecraft.world.entity.monster.Vex||
                net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(parent.getType()).toString().equals("acid:illusionist"))
                mob.addTag("arena.owner."+parent.getUUID());
            s.waves.scale(mob);team.add(mob);return;
        }
    }
    public static boolean duelPrep(ServerPlayer p){var s=worlds.get(p.level().getServer());return s!=null&&s.waves.fight.frozen(p);}
    public static boolean inArena(ServerPlayer p){var s=worlds.get(p.level().getServer());return s!=null&&(s.draft.members.contains(p.getUUID())||s.lobby!=null||!s.arenas.isEmpty());}
    static boolean noFood(ServerPlayer p){var s=worlds.get(p.level().getServer());return s!=null&&!Sasuke.combat(s,p)&&!s.waves.duel(p)&&(s.draft.members.contains(p.getUUID())||s.lobby!=null&&p.level()==s.lobby.level(s.server)&&p.distanceToSqr(s.lobby.x(),s.lobby.y(),s.lobby.z())<4096);}
    public static boolean stashPickup(ServerPlayer p,net.minecraft.world.item.ItemStack t){
        var s=worlds.get(p.level().getServer());
        return s!=null&&s.draft.phase==Phase.PREPARE&&Traders.allowed(s,p)&&(Shop.key(t)>=0||Prizes.has(t,"arena_bought_book"));
    }
    public static boolean revivalProtected(ServerPlayer p){
        var s=worlds.get(p.level().getServer());
        return s!=null&&s.waves.boosted(p);
    }
    public static float revivalDamage(net.minecraft.world.damagesource.DamageSource source,float damage){
        if(source.getEntity() instanceof ServerPlayer p)return WaveRevival.damage(revivalProtected(p),damage);
        if(source.getEntity() instanceof net.minecraft.world.entity.Mob m&&m.entityTags().contains("arena.helper")&&m.level() instanceof ServerLevel w){
            var s=worlds.get(w.getServer());if(s!=null)for(var id:s.waves.revivals.keySet())
                if(m.entityTags().contains("owner."+id))return WaveRevival.damage(WaveRevival.active(s.waves.revivals.get(id),s.server.getTickCount()),damage);
        }
        return damage;
    }
    static boolean combatProtected(Session s,ServerPlayer p){
        return s.protectedPlayer(p)||s.draft.members.contains(p.getUUID())&&!Sasuke.combat(s,p);
    }
    public static boolean protectedPlayer(ServerPlayer p){
        var s=worlds.get(p.level().getServer());return s!=null&&s.protectedPlayer(p);
    }
    public static boolean isDraftMenu(AbstractContainerMenu menu){return menu instanceof HeroMenu;}
    static ItemStack tile(Item item,String name,ChatFormatting color,String... lines){
        var stack=new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME,Component.literal(name).withStyle(color));
        stack.set(DataComponents.LORE,new ItemLore(Arrays.stream(lines).map(Core::c).toList()));return stack;
    }
    static final class HeroMenu extends ChestMenu {
        final Session s;final Phase phase;final ServerPlayer owner;final SimpleContainer content;
        static final int[] SLOTS=java.util.stream.IntStream.range(0,27).filter(i->i!=4&&i!=22&&i!=26).toArray();
        HeroMenu(int id,Inventory inv,Session s,Phase phase){this(id,inv,s,phase,new SimpleContainer(27));}
        HeroMenu(int id,Inventory inv,Session s,Phase phase,SimpleContainer content){
            super(MenuType.GENERIC_9x3,id,inv,content,3);this.s=s;this.phase=phase;this.content=content;this.owner=(ServerPlayer)inv.player;refresh();
        }
        void refresh(){
            UUID id=owner.getUUID();
            for(int i=0;i<27;i++)content.setItem(i,ItemStack.EMPTY);
            content.setItem(4,tile(Items.CLOCK,phase==Phase.BAN?"Голосование":"Выбор персонажа",ChatFormatting.GOLD,"/csc menu — открыть снова","Окончание по таймеру вверху экрана"));
            for(Hero h:Hero.values()){
                if(phase==Phase.PICK&&!s.draft.offer(id,4).contains(h))continue;boolean banned=s.draft.banned.contains(h)||phase==Phase.BAN&&s.draft.votes.containsValue(h);
                boolean selected=(phase==Phase.BAN?s.draft.votes:s.draft.picks).get(id)==h;
                String info=phase==Phase.BAN?"Голосов: "+s.draft.voteCount(h):banned?"Недоступен":selected?(s.draft.locked.contains(id)?"Подтверждён":"Выбран"):"Нажми, чтобы выбрать";
                content.setItem(SLOTS[h.ordinal()],tile(banned?Items.BARRIER:selected?Items.EMERALD:ICONS[h.skill],h.title,banned?ChatFormatting.RED:selected?ChatFormatting.GREEN:ChatFormatting.AQUA,h.role,"Здоровье: "+h.hp+" HP",info,"Навык героя"));
            }
            if(phase==Phase.PICK)content.setItem(26,tile(s.draft.locked.contains(id)?Items.BARRIER:Items.EMERALD,s.draft.locked.contains(id)?"Выбор подтверждён":"Подтвердить выбор",ChatFormatting.GREEN,"После подтверждения герой фиксируется."));
            content.setItem(22,tile(Items.BOOK,"Правила",ChatFormatting.YELLOW,phase==Phase.BAN?"Один голос. Можно изменить до окончания.":"Можно подтвердить выбор или дождаться таймера.",phase==Phase.BAN?"До двух героев исключаются.":"Герои не повторяются."));
        }
        @Override public boolean stillValid(Player p){return p==owner&&s.draft.members.contains(p.getUUID())&&s.draft.phase==phase;}
        @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
        @Override public void clicked(int slot,int button,ContainerInput input,Player p){
            if(stillValid(p)&&input==ContainerInput.PICKUP&&(button==0||button==1)){
                if(slot==26&&phase==Phase.PICK){
                    if(s.draft.confirm(p.getUUID()))owner.sendSystemMessage(c("Герой подтверждён."));
                    else owner.sendSystemMessage(c("Сначала выбери героя или выбор уже подтверждён."));
                    refresh();broadcastFullState();return;
                }
                for(Hero h:Hero.values())if(slot==SLOTS[h.ordinal()]){
                    boolean ok=phase==Phase.BAN?s.draft.vote(p.getUUID(),h):s.draft.pick(p.getUUID(),h);
                    if(ok){
                        owner.sendSystemMessage(c((phase==Phase.BAN?"Голос: ":"Выбран: ")+h.title));
                        for(UUID u:s.draft.members){var q=s.player(u);if(q!=null&&q.containerMenu instanceof HeroMenu m&&m.phase==phase){m.refresh();m.broadcastFullState();}}
                    }else owner.sendSystemMessage(c("Герой недоступен."));
                    break;
                }
            }
            broadcastFullState();
        }
    }
    private static Session session(CommandSourceStack c){return worlds.get(c.getServer());}
    private static boolean editable(CommandSourceStack c,Session s){
        if(s.build!=null||s.draft.phase!=Phase.WAITING||!s.draft.members.isEmpty()){c.sendFailure(Core.c("Сначала останови матч: /csc stop"));return false;}return true;
    }
    private static void reply(CommandSourceStack src,String s){src.sendSuccess(()->c(s),false);}
    static int useSlot(Session s,ServerPlayer p,int slot){
        if(slot<0||slot>8)return 0;
            if(Duo.stunned(s,p)||s.waves.fight.frozen(p)||s.draft.phase!=Phase.RUNNING||!s.draft.members.contains(p.getUUID())||p.containerMenu!=p.inventoryMenu||p.isSpectator()||!p.isAlive())return 0;
            int index=9+slot;
            var token=p.getInventory().getItem(index);if(Shop.key(token)>=0)return s.shop(p.getUUID()).cast(s,p,token,null);var ninja=s.ninja.get(p.getUUID());if(ninja!=null){
                int k=Sasuke.binding(p.getInventory().getItem(index));
                if(s.shop(p.getUUID()).reveal>0&&k==0&&(ninja instanceof Duo it&&it.eye||ninja instanceof Fighters f&&f.base==6))return 0;
                return k<0?0:ninja.cast(s,p,k);
            }
            int i=Skills.resolve(p.getInventory().getItem(index),index-9,s.draft.picks.get(p.getUUID()).ordinal());
            if(i<0){p.sendSystemMessage(c("В слоте нет умения"),true);return 0;}
            int now=s.server.getTickCount();
            var cd=s.ready.computeIfAbsent(p.getUUID(),k->new int[6]);
            if(cd[i]>now)return 0;
            if(!Skills.activate(p,i)){p.sendSystemMessage(c("Нет цели или эффект уже активен"),true);return 0;}
            cd[i]=now+Relics.cd(p,Skills.cd[i]);
            p.sendSystemMessage(c(Skills.names[i]),true);s.sync(p,false);
            return 1;
    }
    private static void commands(CommandDispatcher<CommandSourceStack> d){
        var root=literal("csc");
        root.then(literal("bots").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
            .then(literal("spawn").then(argument("count",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1,BotRules.MAX)).executes(x->{
                var src=x.getSource();var s=session(src);
                int n=s.bots.spawn(com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"count"));
                if(n==0){src.sendFailure(c("Нужно свободное место в лобби и матч ещё не должен быть начат"));return 0;}
                reply(src,"Создано ботов: "+n+" • Всего: "+s.bots.size());return n;
            })))
            .then(literal("clear").executes(x->{var src=x.getSource();int n=session(src).bots.clear();reply(src,"Удалено ботов: "+n);return n;}))
            .then(literal("status").executes(x->{var src=x.getSource();var s=session(src);reply(src,"Ботов: "+s.bots.size()+" / 16 • Участников: "+s.draft.members.size()+" / "+s.draft.rules.max());return 1;})));
        root.then(literal("bet").then(argument("sequence",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
            .then(argument("side",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,1))
            .then(argument("gold",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1)).executes(x->
                session(x.getSource()).waves.fight.fans.bet(session(x.getSource()),x.getSource().getPlayerOrException(),
                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"sequence"),
                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"side"),
                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"gold")))))));
        root.then(literal("stash").then(argument("cell",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,3))
            .then(argument("revision",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0)).executes(x->
                Stash.click(session(x.getSource()),x.getSource().getPlayerOrException(),
                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"cell"),
                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"revision"))))));
        root.then(literal("buildmap").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)).executes(x->{
            var c=x.getSource();var s=session(c);var p=c.getPlayerOrException();
            if(s.build!=null){reply(c,"Строительство уже идёт");return 0;}
            if(!editable(c,s))return 0;
            if(s.entry!=null){s.entry.go(p,s.server);reply(c,"Карта уже построена");return 1;}
            try{s.build=new Islands(s,p);reply(c,"Проверяю место под 21 остров");return 1;}
            catch(Exception e){c.sendFailure(Core.c("Ошибка карты • "+e));return 0;}
        }));
        root.then(literal("spawn").executes(x->{
            var c=x.getSource();var s=session(c);var p=c.getPlayerOrException();
            if(s.entry==null||s.draft.members.contains(p.getUUID())){c.sendFailure(Core.c("Нужна готовая карта и выход из матча"));return 0;}
            return s.entry.go(p,s.server)?1:0;
        }));
        var give=literal("give").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER));
        for(String key:List.of("ice_sword","link_potion","reroll_book","upgrade_book","coin")){
            give.then(literal(key).executes(ctx->{
                var src=ctx.getSource();
                var p=src.getPlayerOrException();
                var item=switch(key){
                    case "ice_sword"->Prizes.item(p,34);
                    case "link_potion"->Prizes.item(p,35);
                    case "reroll_book"->Books.rerollBook();
                    case "upgrade_book"->Books.voucher();
                    case "coin"->Books.coin(session(src).waves.round);
                    default->throw new IllegalArgumentException(key);
                };
                String name=item.getHoverName().getString();
                if(!p.getInventory().add(item)){
                    src.sendFailure(Core.c("Освободи место в инвентаре"));return 0;
                }
                p.containerMenu.broadcastChanges();
                reply(src,"Получено • "+name);return 1;
            }));
        }
        root.then(give);
        root.then(literal("join").executes(x->{session(x.getSource()).join(x.getSource().getPlayerOrException());return 1;}));
        root.then(literal("leave").executes(x->{session(x.getSource()).leave(x.getSource().getPlayerOrException());return 1;}));
        root.then(literal("menu").executes(x->{session(x.getSource()).menu(x.getSource().getPlayerOrException());return 1;}));
        root.then(literal("status").executes(x->{
            var s=session(x.getSource());var p=x.getSource().getPlayer();String info=s.title();
            if(p!=null&&s.draft.members.contains(p.getUUID())){var id=p.getUUID();var h=s.draft.picks.get(id);info+=" | Герой: "+(h==null?"—":h.title)+" | Золото: "+s.gold.getOrDefault(id,0)+" | Жизни: "+s.lives.getOrDefault(id,0);}
            reply(x.getSource(),info);return 1;
        }));
        var setup=literal("setduel").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER));
        var number=argument("arena",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1,3));
        for(String part:List.of("a","b","center"))number.then(literal(part).executes(x->{
            var c=x.getSource();var s=session(c);if(!editable(c,s))return 0;
            var f=s.waves.fight;
            String key=com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"arena")+"."+part;
            var old=f.points.put(key,Point.at(c.getPlayerOrException()));
            if(!s.save()){
                if(old==null)f.points.remove(key);else f.points.put(key,old);
                c.sendFailure(Core.c("Ошибка записи"));return 0;
            }
            reply(c,"Точка "+key+" сохранена • Готовые арены "+f.available(s));return 1;
        }));
        root.then(setup.then(number));
        root.then(literal("dueltest").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)).executes(x->{
            var c=x.getSource();var s=session(c);
            if(s.waves.fight.available(s).isEmpty()||s.draft.members.size()<2||s.usable().size()<s.draft.members.size()||s.lobby==null||!s.draft.forceStart()){
                c.sendFailure(Core.c("Нужны лобби, дуэльная арена, минимум 2 участника и по обычной арене каждому до старта."));return 0;
            }
            s.waves.round=3;s.say("Тест дуэли • матч начнётся с волны 3");return 1;
        }));
        root.then(literal("setlobby").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)).executes(x->{
            var c=x.getSource();var s=session(c);if(!editable(c,s))return 0;
            var old=s.lobby;s.lobby=Point.at(c.getPlayerOrException());
            if(!s.save()){s.lobby=old;c.sendFailure(Core.c("Ошибка сохранения."));return 0;}
            s.rules();reply(c,"Лобби сохранено.");return 1;
        }));
        root.then(literal("setmobspawn").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
            .then(argument("name",StringArgumentType.word()).executes(x->{
                var c=x.getSource();var s=session(c);if(!editable(c,s))return 0;
                String name=StringArgumentType.getString(x,"name");
                var origin=s.arenas.get(name);var pos=Point.at(c.getPlayerOrException());
                if(origin==null||!origin.dim.equals(pos.dim)||Math.hypot(origin.x-pos.x,origin.z-pos.z)>48||Math.abs(origin.y-pos.y)>16){
                    c.sendFailure(Core.c("Проверь имя арены и расстояние до старта (до 48 блоков, высота ±16)."));return 0;
                }
                var old=s.spawns.put(name,pos);
                if(!s.save()){if(old==null)s.spawns.remove(name);else s.spawns.put(name,old);return 0;}
                reply(c,"Точка мобов для арены "+name+" сохранена.");return 1;
            })));
        root.then(literal("addarena").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
            .executes(x->{var s=session(x.getSource());int i=1;while(s.arenas.containsKey("arena"+i))i++;return addArena(x.getSource(),"arena"+i);})
            .then(argument("name",StringArgumentType.word()).executes(x->addArena(x.getSource(),StringArgumentType.getString(x,"name")))));
        root.then(literal("removearena").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
            .then(argument("name",StringArgumentType.word()).executes(x->{
                var c=x.getSource();var s=session(c);if(!editable(c,s))return 0;var name=StringArgumentType.getString(x,"name");var old=s.arenas.remove(name);
                if(old==null){c.sendFailure(Core.c("Арена не найдена."));return 0;}
                var spawn=s.spawns.remove(name);if(!s.save()){if(spawn!=null)s.spawns.put(name,spawn);s.arenas.put(name,old);return 0;}reply(c,"Арена удалена.");return 1;
            })));
        root.then(literal("arenas").executes(x->{var s=session(x.getSource());reply(x.getSource(),"Арены: "+(s.arenas.isEmpty()?"нет":String.join(", ",s.arenas.keySet())));return 1;}));
        root.then(literal("start").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)).executes(x->{
            var c=x.getSource();var s=session(c);
            if(s.usable().size()<s.draft.members.size()||s.lobby==null||!s.draft.forceStart()){c.sendFailure(Core.c("Нужны участники, лобби, свободная арена на каждого и стадия ожидания."));return 0;}
            reply(c,"Голосование начинается.");return 1;
        }));
        root.then(literal("stop").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)).executes(x->{session(x.getSource()).stop();reply(x.getSource(),"Матч остановлен.");return 1;}));
        root.then(literal("reward").executes(x->{
            var p=x.getSource().getPlayerOrException();session(x.getSource()).prizes.open(p);return 1;
        }).then(argument("token",com.mojang.brigadier.arguments.IntegerArgumentType.integer()).then(argument("choice",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,PrizePlan.SIZE)).executes(x->{
            var s=session(x.getSource());var p=x.getSource().getPlayerOrException();
            if(!s.draft.members.contains(p.getUUID())||s.waves.mobs.containsKey(p.getUUID()))return 0;
            return s.prizes.choose(p,com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"token"),com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"choice"));
        }))));
        root.then(literal("choose").then(argument("hero",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,Hero.values().length-1)).executes(x->{
            var s=session(x.getSource());var p=x.getSource().getPlayerOrException();
            var h=Hero.values()[com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"hero")];
            var id=p.getUUID();
            if(s.draft.members.contains(id)&&s.shop(id).cookie){s.shop(id).change(s,p,h);s.sync(p,s.shop(id).cookie);return 1;}
            boolean ok=s.draft.phase==Phase.BAN?s.draft.vote(id,h):s.draft.pick(id,h)&&s.draft.confirm(id);
            if(!ok){if(s.draft.members.contains(id))s.sync(p,true);return 0;}
            p.sendSystemMessage(c((s.draft.phase==Phase.BAN?"Голос принят • ":"Выбран • ")+h.title));
            s.sync(p,false);return 1;
        })));
        root.then(literal("slot").then(argument("index",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,8)).executes(x->
            useSlot(session(x.getSource()),x.getSource().getPlayerOrException(),
                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"index")))));
        var npc=literal("npc").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER));
        for(int i=0;i<4;i++){
            final int role=i;
            npc.then(literal(Traders.ids[i]).executes(x->Traders.spawn(x.getSource().getPlayerOrException(),role)));
        }
        npc.then(literal("tribune").executes(x->Traders.spawn(x.getSource().getPlayerOrException(),0)));
        root.then(npc);
        root.then(literal("testgold").requires(c->c.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
            .then(argument("amount",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,1000000)).executes(x->{
                var p=x.getSource().getPlayerOrException();var s=session(x.getSource());
                if(Duo.stunned(s,p)||s.waves.fight.frozen(p)||s.draft.phase!=Phase.RUNNING||!s.draft.members.contains(p.getUUID()))return 0;
                int amount=com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"amount");
                s.gold.put(p.getUUID(),amount);s.sync(p,false);return 1;
            })));
        root.then(literal("trade").then(argument("npc",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
            .then(argument("slot",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,176)).executes(x->{
                var p=x.getSource().getPlayerOrException();var s=session(x.getSource());
                var e=p.level().getEntity(com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"npc"));
                if(e==null||!e.isAlive()||!p.isAlive()||p.distanceToSqr(e)>36||!Traders.allowed(s,p)||!p.hasLineOfSight(e))return 0;
                int kind=Traders.role(e),k=com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(x,"slot");
                if(kind!=1&&kind!=2)return 0;
                var window=new Traders.Window(0,p.getInventory(),s,p,e,kind);
                if(kind==1&&k>40)return 0;if(kind==2&&k>=100)s.shop(p.getUUID()).sell(s,p,k-100);else if(kind==2&&k>=97)return 0;else if(kind==2&&k>=46)s.shop(p.getUUID()).buy(s,p,k-20);else if(kind==2&&k<26)s.shop(p.getUUID()).buy(s,p,k);else if(kind==2)window.buy(k);else window.upgrade(p.getInventory().getItem(k));
                p.inventoryMenu.broadcastFullState();s.sync(p,false);return 1;
            }))));
        d.register(root);
    }
    private static int addArena(CommandSourceStack src,String name)throws com.mojang.brigadier.exceptions.CommandSyntaxException{
        var s=session(src);if(!editable(src,s))return 0;
        Point point=Point.at(src.getPlayerOrException());
        var previous=s.arenas.get(name);
        for(var entry:s.arenas.entrySet()){
            var p=entry.getValue();
            if(!entry.getKey().equals(name)&&p.dim.equals(point.dim)&&Math.hypot(p.x-point.x,p.z-point.z)<8){
                src.sendFailure(c("Размести точку минимум в 8 блоках от другой арены."));return 0;
            }
        }
        s.arenas.put(name,point);if(!s.save()){if(previous==null)s.arenas.remove(name);else s.arenas.put(name,previous);return 0;}
        s.rules();reply(src,"Точка арены "+name+" сохранена.");return 1;
    }
    public void onInitialize(){
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Panel.ID,Panel.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(DuelInventory.ID,DuelInventory.CODEC);
        ServerEntityEvents.ENTITY_LOAD.register((e,w)->{
            Fighters.arrow(e);
            if(e instanceof net.minecraft.world.entity.monster.Vex v&&v.getOwner() instanceof net.minecraft.world.entity.Mob m)child(m,v);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(s->{var session=new Session(s);worlds.put(s,session);session.rules();});
        ServerLifecycleEvents.SERVER_STOPPING.register(s->{var a=worlds.get(s);if(a!=null)a.stop();});
        ServerLifecycleEvents.SERVER_STOPPED.register(worlds::remove);
        ServerTickEvents.END_LEVEL_TICK.register(w->Gear.links.values().removeIf(l->!l.group().isEmpty()&&l.group().get(0).level()==w&&w.getGameTime()>=l.expires()));
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{Gear.pending.clear();Gear.links.clear();});
        ServerTickEvents.END_SERVER_TICK.register(s->{var a=worlds.get(s);if(a!=null)a.tick();});
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e,d,amount)->{
            if(!(e.level() instanceof ServerLevel w))return true;
            var s=worlds.get(w.getServer());if(s==null)return true;
            if(e instanceof ServerPlayer p&&(combatProtected(s,p)||s.waves.boosted(p)))return false;
            if(d.getEntity() instanceof ServerPlayer p&&combatProtected(s,p))return false;
            if(d.getEntity() instanceof ServerPlayer caster&&caster!=e&&s.stores.get(caster.getUUID()) instanceof Shop source&&source.astral>0)return false;
            if(e.getType()==net.minecraft.world.entity.EntityTypes.SHEEP&&e.entityTags().contains("arena.construct")){
                for(var a:s.stores.values())for(var entry:List.copyOf(a.relic.sheep.entrySet()))if(entry.getValue()==e){
                    var victim=entry.getKey();if(victim.isAlive())victim.hurtServer(w,d,amount);return false;
                }
            }
            if(e instanceof ServerPlayer sp&&s.ninja.get(sp.getUUID()) instanceof Trio t&&t.hero==Hero.JESTER&&t.hidden>t.now())return false;
            if(d.getEntity()!=null&&d.getEntity().entityTags().contains("arena.puppet")&&(e instanceof ServerPlayer||e.entityTags().contains("arena.helper")))return false;
            if(d.getDirectEntity() instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow shot)
                for(var state:s.ninja.values())if(state instanceof Trio t&&t.arrows.containsKey(shot)&&!Sasuke.enemy(s,t.player,e))return false;
            if(Wards.stop(e,d))return false;
            if(e instanceof ServerPlayer sp&&s.stores.get(sp.getUUID()) instanceof Shop store&&store.astral>0&&Sasuke.physical(d))return false;
            if(d.getDirectEntity() instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow&&!Winter.allow(s,arrow,e))return false;
            if(Duo.stunned(s,d.getEntity()))return false;
            if(d.getEntity() instanceof ServerPlayer owner&&Shop.of(owner)!=null&&Shop.of(owner).relic.splash)return Sasuke.enemy(s,owner,e);
            for(var entry:s.stores.entrySet())if(entry.getValue().relic.arrows.containsKey(d.getDirectEntity())){
                var owner=s.player(entry.getKey());if(owner==null||!Sasuke.enemy(s,owner,e))return false;
            }
            if(d.getEntity() instanceof ServerPlayer wielder&&Sasuke.physical(d)&&s.stores.get(wielder.getUUID()) instanceof Shop a1&&!a1.relic.splash&&Sasuke.enemy(s,wielder,e)&&(a1.relic.convert||d.getDirectEntity()!=null&&d.getDirectEntity().entityTags().contains("arena.magicBow"))){
                Sasuke.magic(wielder,e,amount);return false;
            }
            if(d.getDirectEntity() instanceof ServerPlayer attacker&&Sasuke.melee(d)&&s.ninja.get(attacker.getUUID()) instanceof Winter ice&&ice.strike(s,attacker,e,amount))return false;
            if(s.ninja.get(e.getUUID()) instanceof Duo it&&it.hidden>0&&d.getEntity() instanceof net.minecraft.world.entity.Mob)return false;
            if(d.getEntity()!=null&&s.ninja.get(d.getEntity().getUUID()) instanceof Fighters f&&f.eating!=null)return false;
            if(e.entityTags().contains("arena.helper")&&d.getEntity() instanceof ServerPlayer attacker&&e.entityTags().contains("owner."+attacker.getUUID()))return false;
            if(d.is(net.minecraft.world.damagesource.DamageTypes.ON_FIRE))
                for(var state:s.ninja.values())if(state.burn==e)return false;
            var state=s.ninja.get(e.getUUID());
            return state==null||!(e instanceof ServerPlayer p)||!state.avoid(p,d);
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e,d,base,taken,blocked)->{
            if(d.getEntity() instanceof ServerPlayer owner&&Shop.of(owner)!=null&&Shop.of(owner).relic.splash)return;
            if(!blocked&&taken>0&&d.getDirectEntity()!=null&&d.getDirectEntity().entityTags().contains("arena.blind"))e.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.BLINDNESS,100,0));
            if(!blocked&&taken>0)Shop.hit(e,d,taken);if(!blocked&&taken>0&&e.level() instanceof ServerLevel w)Duo.hit(worlds.get(w.getServer()),e,d);
            if(blocked||taken<=0||!Sasuke.melee(d)||!(d.getDirectEntity() instanceof ServerPlayer p))return;
            var s=worlds.get(p.level().getServer());if(s==null)return;
            var state=s.ninja.get(p.getUUID());
            if(state==null||state.charges<=0||!Sasuke.enemy(s,p,e))return;
            state.charges--;
            p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,e.getX(),e.getY()+1,e.getZ(),24,.35,.5,.35,.1);
            Sasuke.magic(p,e,(float)Traders.damage(p)/3);
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity,source,amount)->{
            if(entity instanceof ServerPlayer p){
                var s=worlds.get(p.level().getServer());
                if(s!=null&&s.waves.revive(s,p))return false;
                if(s!=null&&p instanceof BotPlayer bot&&s.draft.members.contains(p.getUUID())){
                    s.bots.defeated(bot);return false;
                }
                if(s!=null&&s.waves.duel(p)&&!s.waves.fight.lethal){
                    p.setHealth(p.getMaxHealth());p.clearFire();p.fallDistance=0;
                    s.waves.fight.finish(s,p.getUUID());
                    return false;
                }
            }
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->{
            if(entity.level() instanceof ServerLevel level&&entity.entityTags().contains("arena.helper")){
                var session=worlds.get(level.getServer());
                if(session!=null)for(var hero:List.copyOf(session.ninja.values()))if(hero instanceof Trio t)t.revenge(session,entity,source);
            }
            Relics.fallen(entity,source);
            if(entity instanceof net.minecraft.world.entity.Mob owner&&owner.entityTags().contains("arena.wave")&&owner.level() instanceof ServerLevel w){
                var s=worlds.get(w.getServer());
                if(s!=null){
                    if(source.getEntity() instanceof net.minecraft.world.entity.Mob helper&&helper.entityTags().contains("arena.helper")){
                        for(var team:s.waves.mobs.entrySet())if(team.getValue().contains(owner)&&helper.entityTags().contains("owner."+team.getKey())){if(s.ninja.get(team.getKey()) instanceof Trio t)t.count(1);s.funds.reward(team.getKey(),HeroRules.kill(s.waves.round));break;}
                    }
                    if(source.getEntity() instanceof ServerPlayer killer){
                        var team=s.waves.mobs.get(killer.getUUID());
                        if(team!=null&&team.contains(owner)){if(s.ninja.get(killer.getUUID()) instanceof Trio t)t.count(1);s.funds.reward(killer.getUUID(),HeroRules.kill(s.waves.round));}
                    }
                    s.waves.dismiss(owner);
                }
            }
            if(entity instanceof ServerPlayer p){
                var s=worlds.get(p.level().getServer());
                if(s!=null){var store=s.stores.get(p.getUUID());if(store!=null)store.endSupport();var st=s.ninja.get(p.getUUID());if(st!=null)st.clear();s.waves.defeat(s,p.getUUID());}
            }
        });
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register((old,p,alive)->{
            var s=worlds.get(p.level().getServer());
            if(alive||s==null||!s.draft.members.contains(p.getUUID())||s.draft.phase!=Phase.RUNNING)return;
            if(s.ninja.get(p.getUUID()) instanceof Trio t){t.player=p;t.count(0);}
            p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(old.getAttribute(Attributes.MAX_HEALTH).getBaseValue());
            var b=s.bonus.get(p.getUUID());
            if(b!=null&&b.damage>0){
                Traders.clear(p);
                p.getAttribute(Attributes.ATTACK_DAMAGE).addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(Traders.POWER,b.damage,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
            }
            s.shop(p.getUUID()).apply(p);Winter.bonus(p);s.autoRespawn(p,true);Gear.recover(p);
            if(s.lobby!=null)s.lobby.go(p,s.server);
            s.sync(p,false);
        });
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server)->{var s=worlds.get(server);if(s!=null){s.bots.sendProfiles(handler.player);s.restore(handler.player);if(s.entry!=null)s.entry.go(handler.player,server);}
            for(int i=0;i<=40;i++)Books.refresh(handler.player.getInventory().getItem(i));});
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{var s=worlds.get(server);if(s!=null)s.leave(handler.player,true);});
        CommandRegistrationCallback.EVENT.register((dispatcher,access,env)->commands(dispatcher));
        PlayerBlockBreakEvents.BEFORE.register((w,p,pos,st,be)->!(p instanceof ServerPlayer sp&&protectedPlayer(sp)));
        AttackEntityCallback.EVENT.register((p,w,hand,e,hit)->{
            if(p instanceof ServerPlayer sp){
                var s=worlds.get(sp.level().getServer());
                if(s!=null&&(combatProtected(s,sp)||e instanceof ServerPlayer target&&(combatProtected(s,target)||s.waves.boosted(target))))return InteractionResult.FAIL;
                Winter.prepare(sp,e);
            }
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((p,w,hand,hit)->p instanceof ServerPlayer sp?Shop.key(p.getItemInHand(hand))==0?Shop.use(sp,hand,null):Books.use(worlds.get(sp.level().getServer()),sp,hand):InteractionResult.PASS);
        UseEntityCallback.EVENT.register((p,w,hand,e,hit)->{
            if(p instanceof ServerPlayer user&&Shop.key(p.getItemInHand(hand))==0)return Shop.use(user,hand,null);
            if(p instanceof ServerPlayer user&&e instanceof net.minecraft.world.entity.Mob mob&&Traders.role(e)<0&&Shop.key(p.getItemInHand(hand))>=0)return Shop.use(user,hand,mob);
            if(e.entityTags().contains("arena.guide")&&p instanceof ServerPlayer sp){
                if(hand==InteractionHand.MAIN_HAND)worlds.get(sp.level().getServer()).join(sp);
                return InteractionResult.SUCCESS;
            }
            return p instanceof ServerPlayer sp?
            Traders.interact(worlds.get(sp.level().getServer()),sp,e,hand):InteractionResult.PASS;});
        UseItemCallback.EVENT.register((p,w,hand)->{
            if(p instanceof ServerPlayer sp&&noFood(sp)&&p.getItemInHand(hand).has(net.minecraft.core.component.DataComponents.CONSUMABLE)){
                sp.stopUsingItem();sp.containerMenu.broadcastFullState();return InteractionResult.FAIL;
            }return InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((p,w,hand)->p instanceof ServerPlayer sp?Shop.key(p.getItemInHand(hand))>=0?Shop.use(sp,hand,null):Books.use(worlds.get(sp.level().getServer()),sp,hand):InteractionResult.PASS);
    }
}
