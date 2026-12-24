package arena.core;
import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.resources.Identifier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import static arena.core.Core.*;

public final class Shop extends ShopRules {
    final Stash stash=new Stash();
    static final String[] names={"Пыль","","","","","Сумка","Перерождение","Печенька","Ведьма","Каменный голем",
        "Коса","Перо сокола","Нож лесника","Ледяной шар","Перчатка тьмы","Шпага","Боевое кольцо","Мантия незримости",
        "Посох чародея","Мидас","Сумка призывателя","Кольцо призывателя","Маска вампиризма","Шард","Астральная сфера","Сбрасыватель",
    "Ботинки перемещения","Кольцо жизни","Магические бусы","Глаз мудрости","Шлем жизни","Перо грифона","Кольцо благословения","Слиток иридия","Амулет ловкости","Шипы",
    "Браслет целителя","Маска Алхимика","Амулет здоровья","Всевидящий камень","Перчатка лекаря","Знамя",
    "Клинок эндера",
    "Коготь грифона",
    "",
    "Шлем ледяного короля",
    "Копьё",
    "Мракоборец",
    "Гибельник",
    "Дробитель",
    "Древняя секира",
    "Меч богов",
    "Жнец III",
    "Посох уничтожения IV",
    "Кости Ву-Ду",
    "Артефакт повелителя нечисти II",
    "Древний посох превращения",
    "Маска чародея",
    "Убеждение",
    "Накидка антимага",
    "Осколок души",
    "Стальные ботинки",
    "Часы защиты от магии",
    "Фортис",
    "Шар жизни II",
    "Сфера истины",
    "Плащ дикой лисы",
    "Этереальное одеяло",
    "Рога священного оленя",
    "Философский камень",
    "Щит жизни",
    "Ангельские туфли",
    "Шлем Каздо",
    "Вампирский плащ",
    "Обод хранителя",
    "Доспехи антимага",
    "Наплечник полководца"};
    static final String[] tips={"Один заряд. На дуэли раскрывает соперника и запрещает невидимость на 15 с.","","","","","Шестое место для тяжёлого предмета до конца матча.","Одна дополнительная жизнь.","Смени героя до начала волны. Выбор из 6 свободных. Вещи и жизни сохраняются.","По ведьме каждому сопернику на ближайшую волну с мобами. Раз в 4 волны.","По голему каждому сопернику. Тройное здоровье, 35% урона. Раз в 4 волны.",
    "+0,5 урона. Ещё +1,5 по мобам.","Лук получает до +2 урона в зависимости от натяжения.","+1 урона.","+1,75 урона. Удары замедляют на 10% на 3 с.","+1,75 урона. Включи для +7 физ. урона. Теряешь 1% макс. HP/с и получаешь на 2% больше урона.","+2 урона.","+2 урона. Шанс 20% нанести 125% урона.","+4 HP и +1 урона. Невидимость и +15% скорости на 13 с. Первый удар наносит 190% урона.",
    "+2 HP и +6% маг. урона.","ПКМ по обычному мобу раз в 2 волны. Не действует на свинозомби.","+2 HP. Две чешуйницы на 26 с. HP 35 + 40% твоих, урон 3,5 + 30% твоего, скорость +5%.","+0,5 урона. Союзные призывы получают +30% HP и урона.","В ближнем бою шанс 25% вернуть 20% нанесённого урона.","II уровень не занимает тяжёлый слот.","4 с иммунитета к физ. урону. Входящий маг. урон выше на 25%.","+8% маг. урона. Обнуляет КД умений и других активных предметов.",
    "+15% скорости на 9 с. Ускорение не складывается.","+4 к максимуму HP.","+0,8 регенерации за 5 с.","Защита от магии +18%. Следующая копия даёт +9%.","+10 к максимуму HP.","Прыжок вперёд на среднее расстояние.","+1,4 регенерации в секунду.","На 20% короче негативные эффекты, включая стан и заморозку. Не снижает магический урон.","15% шанс уклониться от физической атаки. Вторая копия даёт ещё 7,5%.","5 с возвращаешь врагу 45% потерянных HP чистым уроном.",
    "Тебе +1 к регену, призывам в 30 блоках +1 HP/с.","+4% маг. урона. Зелья действуют на 25% дольше.","+0,5 регенерации. На 20 с ты и союзники в 18 блоках получают на 5% меньше урона.","Раскрывает невидимых врагов в радиусе 20 блоков.","+2 HP. Тебе и союзникам в 20 блоках +8 HP на 20 с.","+1 урона. Тебе и союзникам в 20 блоках +1 урона на 20 с.",
    "+2,5 урона и 20% магзащиты. Удар снижает маг. урон врага на 15% на 5 с.",
    "+2 HP, +6% маг. урона, +2 урона лука. До 4 магических выстрелов за 6 с.",
    "",
    "+2 урона, +14 HP. На 3 с снижает скорость цели на 18%, регенерацию на 40%.",
    "+4 урона. Игнорирует уклонение. Шанс 40% нанести ещё 2 урона.",
    "+4 урона. +20% урона по существам.",
    "+2 урона, +3 по существам. 5% урона другим врагам в радиусе 2,5 блока от цели.",
    "+4,5 урона. Шанс 9% оглушить на 0,5 с и нанести ещё 5 урона. КД 1,5 с.",
    "+4 урона. Шанс 25% нанести 140% урона.",
    "+12 урона. ПКМ меняет физический урон на магический и обратно. При поражении на дуэли переходит врагу.",
    "+10 урона, +42% по существам. Другим врагам в радиусе 2,5 блока достаётся 28% урона.",
    "+10 HP, +18% маг. урона. Снаряд наносит ближайшему врагу 20 маг. урона.",
    "+8% маг. урона, +4 HP. Лечит на 40% маг. урона по врагам. Следующие копии дают 40% / номер копии.",
    "+24 HP, +3 урона. +35% HP и урона призывов однократно. На 30 с призывает свинозомби с ослеплением и лучника, наносящего убийце 45 маг. урона.",
    "+14 HP, +12% маг. урона. Превращает врага в пределах 5 блоков в овцу на 2,5 с. Скорость 20%, атаки, предметы и навыки запрещены.",
    "+4 регенерации. Сокращает КД способностей и предметов на 25% один раз.",
    "+4 HP, +0,8 регенерации, +1 урона.",
    "+8 HP, +22% магзащиты. Щит поглощает 12 маг. урона за 10 с.",
    "+10 HP, +1,4 регенерации. При падении ниже 35% HP останавливает урон на пороге. На 3 с ты неуязвим и не можешь атаковать.",
    "+4 HP, +1 урона. На 5 с даёт +15% скорости и защиту от отбрасывания.",
    "+10 HP. На 9 с даёт свечение и иммунитет к магическому урону, негативным зельям и контролю.",
    "+8 HP, 20% магзащиты. Негативные эффекты на 35% короче.",
    "+72 HP.",
    "+2,5 регенерации, +4 HP, +1 урона. Блокирует направленную способность.",
    "+23% уклонения. Ускорение на 30% на 6 с.",
    "+6 HP, +3 урона. Невидимость и +15% скорости на 13 с. Первый удар наносит двойной физ. урон, отключает пассивные эффекты предметов и замедляет на 35% на 6 с.",
    "+32 HP, +6% к регенерации (до 10%). Удваивает регенерацию на 6 с.",
    "+4% маг. урона, +1 регенерации, +4 HP, +1 урона. Зелья действуют на 50% дольше.",
    "+2 HP, +0,8 регенерации. В 20 блоках лечит на 10 HP, даёт +8 HP и снижает урон на 5% на 20 с.",
    "Прыжок вперёд и ускорение на 15% на 9 с.",
    "+5 HP, +0,5 урона. В радиусе 20 блоков сокращает негативные эффекты на 20%.",
    "+1,4 регенерации. Аура 20 блоков даёт +1 регенерации и шанс 25% вернуть 20% урона ближних и дальних атак.",
    "Аура в 30 блоках даёт +1 регенерации. Активация на 10 с даёт ещё +1 регенерации и +20% уклонения.",
    "+18 HP, +25% магзащиты. Аура 20 блоков даёт 8% магзащиты. Щит поглощает 8 маг. урона за 10 с.",
    "+1,5 урона, +2 HP. В 20 блоках даёт +1 урона и +15% урона по мобам на 20 с."};
    final Relics relic=new Relics();
    final int[] until=new int[77];
    final Map<Mob,Integer> fishExpiry=new HashMap<>();
    final List<Mob> fish=new ArrayList<>();
    final Map<LivingEntity,Integer> slowed=new HashMap<>();
    final Map<UUID,Integer> orders=new HashMap<>();
    int cloak,astral,reveal,fishTime,income,nextMidas,drain;
    boolean cookie,glove,crit;
    static final Identifier ATK=id("supply"),HP=id("heart"),FAST=id("mantle"),ICE=id("chill");
    static Identifier id(String key){return Identifier.parse("arenacore:"+key);}
    String status(Session s){
        var b=new StringBuilder(used+":"+cap()+":"+count[19]+":"+count[23]);
        for(int i=0;i<77;i++)b.append(':').append(Math.max(0,i==8||i==9?until[i]-s.waves.round-(s.waves.fighting?1:0):i==19?nextMidas-s.waves.round:(until[i]-s.server.getTickCount()+19)/20));
        for(int n:count)b.append(':').append(n);for(int i:new int[]{52,53,55,64})b.append(':').append(stage[i]);return b.append(':').append(Math.round(magicBonus()*1000)).toString();
    }
    static String title(int k,int stage){
        if(levels[k]==null)return names[k];
        return names[k].substring(0,names[k].lastIndexOf(' '))+" "+new String[]{"I","II","III","IV"}[stage];
    }
    static String description(int k,int stage){
        double f=scale(k,stage+1);
        return switch(k){
            case 64->stage==0?"+36 HP. Улучшение до II за 4 000.":" +72 HP.";
            case 52->String.format(java.util.Locale.ROOT,"+%.0f урона, +%.1f%% по существам. Другим врагам в радиусе 2,5 блока достаётся %.1f%% урона.",10*f,42*f,28*f);
            case 53->String.format(java.util.Locale.ROOT,"+%.0f HP, +%.1f%% маг. урона. Снаряд наносит ближайшему врагу %.0f маг. урона.",10*f,18*f,20*f);
            case 55->String.format(java.util.Locale.ROOT,"+%.0f HP, +%.2f урона. +%.2f%% HP и урона призывов. Свинозомби и лучник на 30 с. Ослепление 1 с. Лучник наносит убийце %.2f маг. урона.",24*f,3*f,35*f,45*f);
            default->tips[k];
        };
    }
    static ItemStack icon(int k){
        var t=Pain.model("shop_"+k);Prizes.flag(t,"arena_shop");t.set(DataComponents.MAX_STACK_SIZE,1);
        t.set(DataComponents.CUSTOM_NAME,c(names[k]));
        t.set(DataComponents.LORE,new ItemLore(List.of(c(tips[k]),c("ПКМ или клавиша слота"))));return t;
    }
    static int key(ItemStack t){
        if(!t.is(Items.PAPER)||!Prizes.has(t,"arena_shop"))return -1;
        var model=t.get(DataComponents.ITEM_MODEL);
        if(model!=null)for(int k=0;k<77;k++)if(model.equals(id("shop_"+k)))return k;
        return -1;
    }
    static Shop of(ServerPlayer p){
        var s=worlds.get(p.level().getServer());return s==null?null:s.stores.get(p.getUUID());
    }
    static float summon(ServerPlayer p){var a=of(p);return a==null?1:1+(a.count[21]>0?.3f:0)+(float)(.35*a.best(55));}
    static void note(ServerPlayer p,String msg){p.sendSystemMessage(c(msg));}
    static boolean active(int k){return k==0||cds[k]>0&&k!=60&&k!=65;}
    final Wards ward=new Wards();
    int findToken(ServerPlayer p,int k,List<Integer> skip){
        for(int j=0;j<=40;j++){
            var t=p.getInventory().getItem(j);
            if(skip.contains(j)||key(t)!=k)continue;
            if(stage[k]>0&&!t.getHoverName().getString().equals(title(k,stage[k]-1)))continue;
            return j;
        }
        return -1;
    }
    void sell(Session s,ServerPlayer p,int k){
        var uid=p.getUUID();
        if(cookie||p.isSpectator()||s.waves.duel(p)||s.waves.mobs.containsKey(uid)||resale(k)<=0)return;
        int slot=findToken(p,k,List.of());
        if(slot<0){note(p,"Верни предмет в инвентарь");return;}
        int refund=sellOne(k);
        p.getInventory().setItem(slot,ItemStack.EMPTY);
        if(count[k]==0){
            if(k==51)relic.convert=false;
            if(k==14)glove=false;
            if(k==19)income=0;
        }
        s.gold.merge(uid,refund,Integer::sum);Winter.personal(p,"sale");
        apply(p);p.setHealth(Math.min(p.getHealth(),p.getMaxHealth()));
        note(p,"Продано • "+names[k]+" • +"+refund+" золота");
    }
    void buy(Session s,ServerPlayer p,int k){
        UUID uid=p.getUUID();int amount=cost(k);
        if(amount<=0||cookie||p.isSpectator())return;
        if(s.waves.duel(p)||s.waves.mobs.containsKey(uid)){note(p,"Вернись в лобби");return;}
        if(s.gold.get(uid)<amount){note(p,"Недостаточно золота");return;}
        if(!allowed(k)){note(p,"Лимит слотов или максимальный уровень предмета");return;}
        if(k==8||k==9){
            if(orders.values().stream().anyMatch(v->(v&(1<<(k-8)))!=0)){note(p,"Призыв ещё ожидает волны");return;}
            if(s.draft.members.size()<2||s.waves.round+(s.waves.fighting?1:0)<until[k]){note(p,"Нужен соперник и готовая перезарядка");return;}
            until[k]=s.waves.round+(s.waves.fighting?1:0)+4;
            for(var target:s.draft.members)if(!uid.equals(target))orders.merge(target,1<<(k-8),Integer::sum);
        }
        if(k==7){
            
            s.draft.offers.remove(uid);
            if(s.draft.offer(uid,6).isEmpty()){note(p,"Нет свободных героев");return;}
            cookie=true;
        }
        var removed=new ArrayList<Integer>();
        var inv=p.getInventory();
        int step=stage[k];
        if(k>=10||k==0){
            boolean upgrading=step>0||((k==19||k==23)&&count[k]>0);
            if(upgrading){
                int j=findToken(p,k,removed);
                if(j<0){note(p,"Верни предмет в инвентарь");return;}
                removed.add(j);
            }else if(k>=42){
                var left=count.clone();
                for(int part:parts[k-42]){
                    if(left[part]--<=0||part==64&&stage[64]!=1)continue;
                    int j=findToken(p,part,removed);
                    if(j<0){note(p,"Верни в инвентарь предмет «"+names[part]+"»");return;}
                    removed.add(j);
                }
            }
            int slot=removed.isEmpty()?-1:removed.remove(0);
            if(slot<0&&active(k))for(int j=13;j<18;j++)if(inv.getItem(j).isEmpty()){slot=j;break;}
            if(slot<0)for(int j=0;j<36;j++){
                int index=(j+18)%36;
                if(inv.getItem(index).isEmpty()){slot=index;break;}
            }
            if(slot<0){note(p,"Освободи место");return;}
            var item=icon(k);
            String label=title(k,step);
            if(k==19||k==23)label+=upgrading?" II":" I";
            item.set(DataComponents.CUSTOM_NAME,c(label));
            String description=description(k,step);
            if(k==23&&upgrading)description="Освобождает тяжёлый слот.";
            if(k==19&&upgrading)description+=" +120 золота в минуту.";
            var lines=TrioInfo.lore(description);
            lines.add(c(active(k)||k==0||k==19?"ПКМ или клавиша слота":"Пассивный предмет"));
            item.set(DataComponents.LORE,new ItemLore(lines));
            inv.setItem(slot,item);
            for(int j:removed)inv.setItem(j,ItemStack.EMPTY);
        }
        if(k==6)s.lives.merge(uid,1,Integer::sum);
        recordPurchase(k);Winter.personal(p,"purchase");
        s.gold.merge(uid,-amount,Integer::sum);
        float old=p.getMaxHealth();apply(p);p.setHealth(Math.max(1,p.getHealth()+p.getMaxHealth()-old));
        note(p,title(k,step)+" • −"+amount+" золота");
        if(cookie)s.sync(p,true);
    }
    void expire(Session s,UUID id){
        orders.keySet().retainAll(s.draft.members);if(cookie){cookie=false;s.draft.offers.remove(id);s.gold.merge(id,prices[7],Integer::sum);count[7]--;if(s.player(id)!=null)s.sync(s.player(id),false);}
    }
    void change(Session s,ServerPlayer p,Draft.Hero h){
        var uid=p.getUUID();
        if(!cookie||s.waves.duel(p)||s.waves.mobs.containsKey(uid)||!s.draft.offer(uid,6).contains(h))return;
        var inv=p.getInventory();
        if(p.containerMenu!=p.inventoryMenu||!p.containerMenu.getCarried().isEmpty()){note(p,"Освободи курсор");return;}
        int free=0;
        for(int i=0;i<36;i++)if(inv.getItem(i).isEmpty()||Sasuke.token(inv.getItem(i)))free++;
        int need=h==Draft.Hero.SPIRIT?5:4;if(free<need){note(p,"Нужно свободных мест под способности — "+need);return;}
        for(int i=0;i<=40;i++)if(Sasuke.token(inv.getItem(i)))inv.setItem(i,ItemStack.EMPTY);
        var before=s.draft.picks.put(uid,h);var prev=s.ninja.remove(uid);if(prev!=null)prev.clear();
        var hp=p.getAttribute(Attributes.MAX_HEALTH);hp.removeModifier(Winter.HP);hp.setBaseValue(hp.getBaseValue()+h.hp-before.hp);
        s.ready.remove(uid);s.equip(p,h);p.setHealth(p.getMaxHealth());cookie=false;s.draft.offers.remove(uid);
        note(p,"Новый герой • "+h.title);
    }
    void send(Session s,ServerPlayer p,List<Mob> team){
        var uid=p.getUUID();int n=orders.getOrDefault(uid,0);
        for(int k=0;k<2;k++)if((n&(1<<k))!=0&&s.waves.spawn(p,team,k==0?"witch":"stone",team.get(0).position()))n-=1<<k;
        if(n==0)orders.remove(uid);else orders.put(uid,n);
    }
    static void mod(LivingEntity p,net.minecraft.core.Holder<Attribute> a,Identifier key,double n){
        var attr=p.getAttribute(a);if(attr==null)return;
        attr.removeModifier(key);
        if(n!=0)attr.addTransientModifier(new AttributeModifier(key,n,a==Attributes.MOVEMENT_SPEED?AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL:AttributeModifier.Operation.ADD_VALUE));
    }
    void apply(ServerPlayer p){
        mod(p,Attributes.ATTACK_DAMAGE,ATK,power()+.5*(count[10]+count[21])+count[12]+1.75*(count[13]+count[14])+2*(count[15]+count[16])+count[17]+count[41]+(glove?7:0));
        mod(p,Attributes.MAX_HEALTH,HP,extraHealth()+4*count[17]+2*(count[18]+count[20]));
    }
    void clear(ServerPlayer p){endSupport();relic.clear();ward.clear(p);
        for(var m:fish)m.discard();fish.clear();fishExpiry.clear();
        for(var e:slowed.keySet())mod(e,Attributes.MOVEMENT_SPEED,ICE,0);slowed.clear();
        mod(p,Attributes.ATTACK_DAMAGE,ATK,0);mod(p,Attributes.MAX_HEALTH,HP,0);uncloak(p);
    }
    void uncloak(ServerPlayer p){
        if(cloak>0)p.removeEffect(MobEffects.INVISIBILITY);
        cloak=0;mod(p,Attributes.MOVEMENT_SPEED,FAST,0);
    }
    void expose(Session s,ServerPlayer p){
        var a=s.ninja.get(p.getUUID());if(a instanceof Duo it)it.hidden=0;if(a instanceof Fighters f)f.invis=0;
        p.removeEffect(MobEffects.INVISIBILITY);uncloak(p);crit=false;
    }
    static InteractionResult use(ServerPlayer p,InteractionHand hand,Mob m){
        var store=of(p);if(store==null)return InteractionResult.PASS;
        store.cast(worlds.get(p.level().getServer()),p,p.getItemInHand(hand),m);
        return InteractionResult.SUCCESS;
    }
    int cast(Session s,ServerPlayer p,ItemStack t,Mob target){
        int k=key(t),now=s.server.getTickCount();var uid=p.getUUID();
        if(k==0&&(!s.waves.duel(p)||s.waves.fight.frozen(p))){note(p,"Пыль можно использовать после начала дуэли");return 0;}
        if(k<0||k==60||k==65||count[k]<=0||until[k]>now||!p.isAlive()||p.isSpectator()||Duo.stunned(s,p)||!Sasuke.combat(s,p))return 0;
        switch(k){
            case 0->{
                if(!s.waves.duel(p))return 0;
                for(var other:s.waves.fight.pair.keySet())if(!uid.equals(other)){
                    var q=s.player(other);if(q==null)return 0;
                    var b=s.shop(other);b.reveal=duration(q,300);b.expose(s,q);s.sync(q,false);
                }
                count[k]--;t.shrink(1);
                p.getInventory().setChanged();p.inventoryMenu.broadcastFullState();
                p.level().playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_BLAST,net.minecraft.sounds.SoundSource.PLAYERS,1,1);
                note(p,"Пыль активирована • Соперник раскрыт на 15 с");
            }
            case 14->{glove=!glove;Winter.audio(p,glove?"glove_on":"glove_off");apply(p);note(p,glove?"Перчатка включена":"Перчатка выключена");}
            case 17->{ward.ambush=false;if(reveal>0)return 0;Winter.audio(p,"invis");cloak=260;crit=true;p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,260,0,false,false));mod(p,Attributes.MOVEMENT_SPEED,FAST,.15);}
            case 19->{
                if(s.waves.round<nextMidas)return 0;
                if(target==null){var v=p.getEyePosition();if(Sasuke.ray(s,p,v,v.add(p.getLookAngle().scale(5)),.15) instanceof Mob found)target=found;}
                if(target==null||!s.waves.mobs.getOrDefault(uid,List.of()).contains(target)||!target.isAlive()||target.distanceToSqr(p)>36||!p.hasLineOfSight(target)||target.entityTags().contains("arena.boss")||target.getType()==EntityTypes.ZOMBIFIED_PIGLIN)return 0;
                Winter.audio(p,"midas");target.kill(p.level());s.funds.reward(uid,220);nextMidas=s.waves.round+2;
            }
            case 20->{
                var spawned=new ArrayList<Mob>();
                for(int i=0;i<2;i++){
                    var m=Spawns.build(p.level(),"silverfish").getFirst();m.setNoAi(true);m.setPersistenceRequired();
                    m.addTag("arena.helper");m.addTag("owner."+uid);
                    m.getAttribute(Attributes.MAX_HEALTH).setBaseValue((35+.4*p.getMaxHealth())*summon(p));m.setHealth(m.getMaxHealth());
                    if(!ArenaEffects.place(p,m,i)||!p.level().addFreshEntity(m)){spawned.forEach(Entity::discard);return 0;}
                    spawned.add(m);
                }
                for(var m:spawned){fish.add(m);fishExpiry.put(m,now+520);}
                fishTime=520;
            }
            case 24->astral=80;
            case 26->{boots=180;runner=p;mod(p,Attributes.MOVEMENT_SPEED,BOOT,.15);}
            case 31->{
                var dir=p.getLookAngle().horizontal().normalize();
                if(dir.lengthSqr()<.01)return 0;
                Winter.audio(p,"jump");p.setDeltaMovement(dir.x*1.05,.47,dir.z*1.05);p.hurtMarked=true;
            }
            case 35->{thorns=100;Winter.audio(p,"spikes");}
            case 38,40,41->support(p,k);
            case 25->{Winter.audio(p,"refresh");
                var hero=s.ninja.get(uid);if(hero!=null)Arrays.fill(hero.until,0);s.ready.remove(uid);
                Arrays.fill(until,10,77,0);nextMidas=0;
            }
            default->{if(k>=58){if(!ward.use(this,p,k,now))return 0;}else if(!relic.use(s,p,k,now))return 0;}
        }
        if(k>=42)Wards.sound(p,k);until[k]=now+Relics.cd(p,cds[k]);s.sync(p,false);return 1;
    }
    void tick(Session s,ServerPlayer p){
        if(count[19]==2&&++income>=1200){income=0;s.funds.reward(p.getUUID(),60*count[19]);}
        if(Sasuke.combat(s,p)){ward.tick(this,p);supportTick(s,p);relic.tick(s,p);}
        else{relic.clear();ward.clear(p);endSupport();drain=0;
            if(glove){glove=false;apply(p);}
            if(cloak>0)uncloak(p);
            crit=false;astral=reveal=fishTime=0;
        }
        if(reveal>0){expose(s,p);reveal--;}
        if(astral>0)astral--;
        if(cloak>0&&(--cloak==0||!p.hasEffect(MobEffects.INVISIBILITY)))uncloak(p);
        if(glove&&++drain>=20){drain=0;var velocity=p.getDeltaMovement();try{Sasuke.magic(p,p,p.getMaxHealth()*.01f);}finally{p.setDeltaMovement(velocity);p.hurtMarked=true;}}
        if(fishTime<=0){for(var m:fish)m.discard();fish.clear();fishExpiry.clear();return;}
        fishTime--;
        int tick=s.server.getTickCount();
        fish.removeIf(m->{if(m.isAlive()&&fishExpiry.getOrDefault(m,0)>tick)return false;m.discard();fishExpiry.remove(m);return true;});
        for(var m:List.copyOf(fish))if(m.isAlive()){
            ArenaEffects.ground(m);if(Duo.stunned(s,m))continue;
            var target=p.level().getEntitiesOfClass(LivingEntity.class,m.getBoundingBox().inflate(30),e->Sasuke.enemy(s,p,e)).stream().min(Comparator.comparingDouble(e->m.distanceToSqr(e))).orElse(null);
            if(target==null)continue;
            ArenaEffects.face(m,target);if(m.distanceToSqr(target)<3&&m.hasLineOfSight(target)){
                if(m.onGround()&&(tick-fishExpiry.get(m))%20==0){int previous=target.invulnerableTime;target.invulnerableTime=0;try{m.swing(net.minecraft.world.InteractionHand.MAIN_HAND);target.hurtServer(p.level(),m.damageSources().mobAttack(m),(3.5f+.3f*(float)Traders.damage(p))*summon(p));}finally{target.invulnerableTime=previous;}}
            }else{
                var v=target.position().subtract(m.position()).multiply(1,0,1).normalize().scale(.21*1.05);
                m.move(MoverType.SELF,v);if(m.horizontalCollision&&m.onGround())m.setDeltaMovement(0,.45,0);
            }
        }
    }
    static void slowTick(Session s){
        for(var a:s.stores.values())a.slowed.entrySet().removeIf(entry->{
            if(entry.getValue()>s.server.getTickCount()&&entry.getKey().isAlive())return false;
            mod(entry.getKey(),Attributes.MOVEMENT_SPEED,ICE,0);return true;
        });
    }
    public static void cleave(LivingEntity victim,DamageSource d,float lost){
        if(lost<=0||!(d.getEntity() instanceof ServerPlayer p)||p==victim||d.getDirectEntity()!=p||!d.is(DamageTypes.PLAYER_ATTACK)||!Sasuke.physical(d))return;
        var a=of(p);if(a!=null)a.relic.cleave(a,p,victim,lost);
    }
    static void hit(LivingEntity victim,DamageSource d,float amount){
        Wards.drain(d,amount);if(!(d.getEntity() instanceof ServerPlayer p)||victim==p||Wards.muted(p))return;
        var a=of(p);if(a==null)return;
        a.relic.hit(a,p,victim,d,amount);if(!Sasuke.physical(d)||a.relic.splash)return;
        if(a.crit&&a.ward.ambush)a.ward.strike(victim);
        if(a.count[13]>0&&!clock(victim)&&!Wards.frozen(victim)){mod(victim,Attributes.MOVEMENT_SPEED,ICE,-.1);a.slowed.put(victim,p.level().getServer().getTickCount()+duration(victim,60));}
        if(a.count[22]>0&&Sasuke.melee(d)&&p.getRandom().nextFloat()<.25f)p.setHealth(p.getHealth()+amount*.2f);
        if(a.crit){a.crit=false;a.uncloak(p);}
    }
    public static float modify(LivingEntity victim,DamageSource d,float amount){
        boolean phys=Sasuke.physical(d),magic=d.is(DamageTypes.INDIRECT_MAGIC)||d.is(DamageTypes.MAGIC);
        if(magic&&victim.level() instanceof ServerLevel w&&worlds.get(w.getServer()) instanceof Session s)
            for(var store:s.stores.values())if(store.relic.curse.containsKey(d.getEntity())){amount*=.85f;break;}
        if(phys)amount=Wards.boost(d.getEntity(),victim,amount);
        if(phys&&buff(d.getEntity(),2))amount+=1;
        if(buff(victim,0))amount*=.95f;
        if(d.getEntity() instanceof ServerPlayer p&&victim!=p){
            var a=of(p);
            if(a!=null){
                if(magic)amount=a.magicDamage(amount);
                if(phys){
                    if(a.relic.splash)return amount;
                    if(victim instanceof Mob){
                        if(d.getDirectEntity()==p)amount+=3*a.count[48];
                        amount*=1+(a.count[47]>0?.20:0)+(d.getDirectEntity()==p?.42*a.best(52):0);
                    }
                    if(!Wards.muted(p)&&a.count[46]>0&&p.getRandom().nextFloat()<.40f){Winter.audio(victim,"spear");amount+=2;}
                    if(!Wards.muted(p)&&a.count[50]>0&&p.getRandom().nextFloat()<.25f)amount*=1.4f;
                    if(victim instanceof Mob&&a.count[10]>0)amount+=1.5f;
                    if(d.is(DamageTypes.ARROW)&&d.getDirectEntity()!=null){
                        amount+=2*a.count[43];if(a.glove)amount+=7;
                        for(String tag:d.getDirectEntity().entityTags())if(tag.startsWith("plume."))amount+=Float.parseFloat(tag.substring(6));
                    }
                    if(a.crit)amount*=a.ward.ambush?2:1.9f;
                    if(!Wards.muted(p)&&a.count[16]>0&&p.getRandom().nextFloat()<.2f)amount*=1.25f;
                }
            }
        }
        if(victim instanceof ServerPlayer q){
            var b=of(q);if(b!=null){
                if(magic)amount*=1-b.magicGuard();if(b.astral>0){if(phys)return 0;if(magic)amount*=1.25f;}
                if(b.glove&&d.getEntity()!=q)amount*=1.02f;
            }
        }
        return magic?Wards.guard(victim,amount):amount;
    }
    static final Identifier BOOT=id("stride"),LIFE=id("aid");
    int boots,thorns;
    ServerPlayer runner;
    final Map<LivingEntity,int[]> buffs=new HashMap<>();
    public static boolean clock(LivingEntity e){return Wards.protectedByClock(e);}
    public static float limit(ServerPlayer p,float hp){return Core.revivalProtected(p)?Math.max(hp,p.getHealth()):Trio.limit(p,Wards.clampHealth(p,hp));}
    float healing(ServerPlayer p){
        return extraRegen()+(Wards.muted(p)?0:(count[73]>0?1:0)+(count[74]>0?1:0))+(ward.rim.getOrDefault(p,0)>Wards.now(p)?1:0);
    }
    static int duration(LivingEntity e,int ticks){
        var a=Wards.owner(e,20);
        return a==null?ticks:Math.max(1,Math.round(ticks*(1-(e instanceof ServerPlayer?a.resistance():diminishing(.2f,a.count[72])))));
    }
    public static MobEffectInstance shorten(ServerPlayer p,MobEffectInstance fx){
        var a=of(p);return a==null||a.resistance()==0?fx:fx.withScaledDuration(1-a.resistance());
    }
    public static float scale(LivingEntity e){
        var a=e instanceof ServerPlayer p?of(p):null;return a==null?1:a.potionScale();
    }
    static List<LivingEntity> helpers(ServerPlayer p,int radius){
        return p.level().getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(radius),m->
            m.isAlive()&&m.entityTags().contains("arena.helper")&&m.entityTags().contains("owner."+p.getUUID())&&m.distanceToSqr(p)<=radius*radius);
    }
    void support(ServerPlayer p,int k){
        var allies=new ArrayList<>(helpers(p,k==38?18:20));allies.add(p);
        for(var ally:allies){
            int[] time=buffs.computeIfAbsent(ally,e->new int[3]);
            if(k==40&&time[1]==0){
                mod(ally,Attributes.MAX_HEALTH,LIFE,8);ally.setHealth(ally.getHealth()+8);
            }
            time[k==38?0:k==40?1:2]=400;
        }
    }
    static void trim(LivingEntity e){
        mod(e,Attributes.MAX_HEALTH,LIFE,0);
        if(e.getHealth()>e.getMaxHealth())e.setHealth(e.getMaxHealth());
    }
    void endSupport(){
        if(runner!=null)mod(runner,Attributes.MOVEMENT_SPEED,BOOT,0);
        runner=null;boots=thorns=0;
        buffs.forEach((e,t)->{if(t[1]>0)trim(e);});buffs.clear();
    }
    void supportTick(Session s,ServerPlayer p){
        if(boots>0&&--boots==0){mod(runner,Attributes.MOVEMENT_SPEED,BOOT,0);runner=null;}
        if(thorns>0)thorns--;
        buffs.entrySet().removeIf(entry->{
            var t=entry.getValue();var e=entry.getKey();
            if(t[1]>0&&--t[1]==0)trim(e);
            if(t[0]>0)t[0]--;if(t[2]>0)t[2]--;
            return !e.isAlive()||t[0]+t[1]+t[2]==0;
        });
        if(count[36]>0&&s.server.getTickCount()%20==0)
            for(var m:helpers(p,30))m.setHealth(m.getHealth()+count[36]);
        if(count[39]>0&&!Wards.muted(p)){
            for(var m:p.level().getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(20),
                q->q.distanceToSqr(p)<=400&&Sasuke.enemy(s,p,q))){
                if(m instanceof ServerPlayer q){
                    var b=s.shop(q.getUUID());b.reveal=Math.max(b.reveal,2);b.expose(s,q);
                }else if(!m.entityTags().contains("arena.stone")&&m.hasEffect(MobEffects.INVISIBILITY))m.removeEffect(MobEffects.INVISIBILITY);
            }
        }
    }
    static boolean buff(Entity e,int index){
        if(e==null||!(e.level() instanceof ServerLevel w))return false;
        var s=worlds.get(w.getServer());if(s==null)return false;
        for(var a:s.stores.values()){
            var t=a.buffs.get(e);if(t!=null&&t[index]>0)return true;
        }
        return false;
    }
    public static void reflect(LivingEntity victim,Entity source,float lost){
        if(lost>0&&victim instanceof ServerPlayer v){var session=worlds.get(v.level().getServer());if(session!=null)session.waves.fight.recordDamage(v,source,lost);}
        if(lost<=0||!(victim instanceof ServerPlayer p)||!(source instanceof LivingEntity attacker)||!attacker.isAlive())return;
        var a=of(p);if(a==null||a.thorns<=0)return;
        var s=worlds.get(p.level().getServer());if(!Sasuke.enemy(s,p,attacker))return;
        if(attacker instanceof ServerPlayer q&&Core.revivalProtected(q))return;
        float before=attacker.getHealth();
        attacker.setHealth(Math.max(0,before-Core.revivalDamage(p.damageSources().thorns(p),lost*.45f)));
        if(attacker instanceof ServerPlayer q)s.waves.fight.recordDamage(q,p,Math.max(0,before-attacker.getHealth()));
        if(attacker.getHealth()<=0&&attacker instanceof ServerPlayer q&&s.waves.duel(q)&&!s.waves.fight.lethal){
            q.setHealth(q.getMaxHealth());s.waves.fight.finish(s,q.getUUID());return;
        }
        if(attacker.getHealth()<=0)attacker.die(p.damageSources().indirectMagic(p,p));
    }
}
