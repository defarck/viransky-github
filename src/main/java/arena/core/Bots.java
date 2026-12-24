package arena.core;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import static arena.core.Core.*;

final class Bots {
    final Session session;
    private final Map<UUID,BotPlayer> active=new LinkedHashMap<>();
    private final Random random=new Random();
    private int serial;
    Bots(Session session){this.session=session;}
    int size(){return active.size();}
    BotPlayer player(UUID id){return active.get(id);}
    static boolean fake(ServerPlayer p){return p instanceof BotPlayer;}

    int spawn(int requested){
        var s=session;
        if(s.build!=null||s.lobby==null||s.lobby.level(s.server)==null||
            s.draft.phase!=Draft.Phase.WAITING&&s.draft.phase!=Draft.Phase.COUNTDOWN)return 0;
        int count=BotRules.additions(requested,size(),s.draft.members.size(),s.draft.rules.max());
        var point=s.entry==null?s.lobby:s.entry;
        var level=point.level(s.server);if(level==null)return 0;
        int added=0;
        for(int i=0;i<count;i++){
            String name;
            do{name=String.format(Locale.ROOT,"CSC_Bot_%03d",++serial);}
            while(s.server.getPlayerList().getPlayer(name)!=null);
            var profile=new GameProfile(UUID.randomUUID(),name);
            var p=new BotPlayer(this,level,profile);
            p.setPos(point.x(),point.y(),point.z());
            p.setYRot(point.yaw());p.setXRot(point.pitch());
            active.put(p.getUUID(),p);
            try{
                s.server.getPlayerList().broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(p)));
                level.addNewPlayer(p);
                s.join(p);
                if(s.draft.members.contains(p.getUUID()))added++;else remove(p);
            }catch(RuntimeException e){
                remove(p);throw e;
            }
        }
        return added;
    }
    void sendProfiles(ServerPlayer viewer){
        if(!active.isEmpty())viewer.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(new ArrayList<>(active.values())));
    }
    void remove(BotPlayer p){
        if(active.remove(p.getUUID())==null)return;
        p.level().removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);
        p.getTextFilter().leave();
        session.server.getPlayerList().broadcastAll(new ClientboundPlayerInfoRemovePacket(List.of(p.getUUID())));
    }
    int clear(){
        int n=size();
        for(var p:List.copyOf(active.values())){
            if(session.draft.members.contains(p.getUUID()))session.leave(p,true);
            else remove(p);
        }
        return n;
    }
    void defeated(BotPlayer p){
        var s=session;UUID id=p.getUUID();
        if(!active.containsKey(id))return;
        if(s.draft.phase!=Draft.Phase.RUNNING||!s.draft.members.contains(id)){remove(p);return;}
        boolean duel=s.waves.duel(p);
        if(!duel&&s.waves.revive(s,p))return;
        if(!duel&&!s.waves.mobs.containsKey(id)){p.setHealth(p.getMaxHealth());return;}
        if(!duel||s.waves.fight.lethal){
            var store=s.stores.get(id);if(store!=null)store.endSupport();
            var hero=s.ninja.get(id);if(hero!=null)hero.clear();
        }
        p.stopUsingItem();p.setHealth(p.getMaxHealth());p.clearFire();p.fallDistance=0;
        s.waves.defeat(s,id);
        Gear.recover(p);
        if(!duel&&s.lobby!=null)s.lobby.go(p,s.server);
    }

    void draftTick(){
        var s=session;
        for(var p:List.copyOf(active.values()))
            if(s.draft.members.contains(p.getUUID()))BotRules.draft(s.draft,p.getUUID(),random);
    }
    void tick(){
        var s=session;
        if(s.draft.phase!=Draft.Phase.PREPARE&&s.draft.phase!=Draft.Phase.RUNNING)return;
        int now=s.server.getTickCount();
        for(var p:List.copyOf(active.values())){
            UUID id=p.getUUID();
            if(!s.draft.members.contains(id)||!p.isAlive()||s.lives.getOrDefault(id,0)<=0)continue;
            if(s.waves.fight.frozen(p)||Duo.stunned(s,p)){p.setSprinting(false);continue;}
            if(s.waves.duel(p)||s.waves.mobs.containsKey(id)){
                if(s.draft.phase==Draft.Phase.RUNNING)fight(p,now);
            }else if(now>=p.nextShop){
                p.nextShop=now+20+random.nextInt(10);
                prepare(p);
            }
        }
    }
    void prepare(BotPlayer p){
        var s=session;UUID id=p.getUUID();
        var duel=s.waves.fight;
        var candidates=duel.shown();
        if(candidates.size()==2&&!candidates.contains(id)&&duel.countdown(s)>0&&duel.fans.bets.get(id)==null){
            int stake=BotRules.stake(s.gold.getOrDefault(id,0));
            if(stake>0)duel.fans.bet(s,p,duel.fans.sequence,random.nextInt(2),stake);
        }
        var offer=s.prizes.offers.get(id);
        if(offer!=null){
            int best=0;
            double score=-1;
            for(int i=0;i<offer.items().length;i++){
                var item=Prizes.item(p,offer.items()[i]);
                double value=prizeScore(p,item);
                if(value>score){score=value;best=i;}
            }
            s.prizes.choose(p,offer.token(),best);
        }
        equip(p);
        useBooks(p);
        var shop=s.shop(id);
        int gold=s.gold.getOrDefault(id,0);
        // Prefer meaningful weapon, health and regen purchases; reserve some gold for later.
        int[] plan={10,12,27,28,15,16,30,32,42,46,48,50,64,65,68,5};
        for(int i:plan)if(shop.count[i]==0&&shop.allowed(i)&&shop.cost(i)>0&&shop.cost(i)<=gold){
            int before=s.gold.get(id);shop.buy(s,p,i);
            if(s.gold.getOrDefault(id,0)<before)return;
        }
        if(s.lives.getOrDefault(id,0)<2&&gold>=ShopRules.prices[6])shop.buy(s,p,6);
        else if(gold>=s.price(id,28)&&s.price(id,28)>0&&p.getInventory().getFreeSlot()>=0&&Books.give(p,28)){
            s.gold.put(id,gold-s.price(id,28));
            s.bonus.computeIfAbsent(id,k->new Traders.Bonuses()).counts[0]++;
            Books.use(s,p,InteractionHand.MAIN_HAND);
        }
    }

    private static double attr(ItemStack stack,net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> key){
        var mods=stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if(mods==null)return 0;
        return mods.modifiers().stream().filter(m->m.attribute().equals(key)).mapToDouble(m->m.modifier().amount()).sum();
    }
    private static double weapon(ServerPlayer p,ItemStack t){
        return t.is(ItemTags.SWORDS)?Math.max(1,attr(t,Attributes.ATTACK_DAMAGE))+Traders.sharp(p,t)*.5:0;
    }
    private static double armor(ItemStack t){return attr(t,Attributes.ARMOR)+attr(t,Attributes.ARMOR_TOUGHNESS)*.25;}
    private static int armorSlot(ItemStack t){
        return t.is(ItemTags.HEAD_ARMOR)?39:t.is(ItemTags.CHEST_ARMOR)?38:t.is(ItemTags.LEG_ARMOR)?37:t.is(ItemTags.FOOT_ARMOR)?36:-1;
    }
    private static double prizeScore(ServerPlayer p,ItemStack t){
        var inv=p.getInventory();
        int slot=armorSlot(t);
        if(slot>=0)return 3+Math.max(0,armor(t)-armor(inv.getItem(slot)))*5;
        if(t.is(ItemTags.SWORDS)){
            double old=0;for(int i=0;i<36;i++)old=Math.max(old,weapon(p,inv.getItem(i)));
            return Math.max(1,weapon(p,t)-old)*7;
        }
        if(t.is(Items.BOW))return inv.contains(new ItemStack(Items.BOW))?1:8;
        if(t.is(Items.SHIELD))return inv.getItem(40).is(Items.SHIELD)?1:7;
        return t.is(Items.GOLDEN_APPLE)?6:2;
    }
    private static void swap(ServerPlayer p,int a,int b){
        if(a==b)return;
        var inv=p.getInventory();var old=inv.getItem(b);
        inv.setItem(b,inv.getItem(a));inv.setItem(a,old);inv.setChanged();
    }
    private static void equip(ServerPlayer p){
        var inv=p.getInventory();
        for(int i=0;i<36;i++){
            var t=inv.getItem(i);int slot=armorSlot(t);
            if(slot>=0&&(inv.getItem(slot).isEmpty()||armor(t)>armor(inv.getItem(slot))))swap(p,i,slot);
            else if(t.is(Items.SHIELD)&&inv.getItem(40).isEmpty())swap(p,i,40);
        }
        selectSword(p);
    }
    private static boolean select(ServerPlayer p,int slot){
        if(slot<0||slot>=36)return false;
        if(slot>=9){swap(p,slot,8);slot=8;}
        p.getInventory().setSelectedSlot(slot);return true;
    }
    private static void selectSword(ServerPlayer p){
        double best=0;int slot=-1;
        for(int i=0;i<36;i++){
            double w=weapon(p,p.getInventory().getItem(i));if(w>best){best=w;slot=i;}
        }
        if(slot>=0)select(p,slot);
        else{
            for(int i=0;i<9;i++)if(p.getInventory().getItem(i).isEmpty()){p.getInventory().setSelectedSlot(i);break;}
        }
    }
    private void useBooks(ServerPlayer p){
        if(p.isUsingItem())return;
        var inv=p.getInventory();
        for(int i=0;i<36;i++){
            var t=inv.getItem(i);
            if(t.is(Items.ENCHANTED_BOOK)||t.is(Items.GOLD_NUGGET)){
                int slot=t.getOrDefault(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).copyTag().getIntOr("arenacore_book",0);
                if(slot>=28&&slot<=30||slot==32){
                    select(p,i);Books.use(session,p,InteractionHand.MAIN_HAND);break;
                }
            }
        }
        selectSword(p);
    }
    private LivingEntity target(BotPlayer p){
        var s=session;UUID id=p.getUUID();
        if(s.waves.duel(p)){
            for(var other:s.waves.fight.pair.keySet())if(!other.equals(id)){
                var q=s.player(other);if(q!=null&&q.isAlive())return q;
            }
            return null;
        }
        var mobs=s.waves.mobs.get(id);if(mobs==null)return null;
        return mobs.stream().filter(m->m.isAlive()&&!m.entityTags().contains("arena.puppet"))
            .min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
    }
    void fight(BotPlayer p,int now){
        var t=target(p);if(t==null||p.level()!=t.level()){p.setSprinting(false);return;}
        double dist=p.distanceToSqr(t);
        p.lookAt(EntityAnchorArgument.Anchor.EYES,t.getEyePosition());p.setYHeadRot(p.getYRot());
        if(p.isUsingItem()){
            if(p.getUseItem().is(Items.BOW)){
                if(dist<9||!p.hasLineOfSight(t))p.stopUsingItem();
                else if(p.getTicksUsingItem()>=20)p.releaseUsingItem();
            }
            return;
        }
        if(now>=p.nextConsumable&&p.getHealth()<p.getMaxHealth()*.55){
            p.nextConsumable=now+60;
            for(int i=0;i<36;i++){
                var item=p.getInventory().getItem(i);
                if(item.is(Items.GOLDEN_APPLE)||item.is(Items.POTION)&&
                    (item.getHoverName().getString().contains("Исцеление")||item.getHoverName().getString().contains("Регенерация"))){
                    select(p,i);p.gameMode.useItem(p,p.level(),p.getMainHandItem(),InteractionHand.MAIN_HAND);return;
                }
            }
        }
        if(now>=p.nextSkill&&dist<100){
            p.nextSkill=now+12+random.nextInt(15);
            int first=random.nextInt(9);
            for(int i=0;i<9;i++)if(Core.useSlot(session,p,(first+i)%9)>0)break;
        }
        if(dist>30&&dist<225&&p.hasLineOfSight(t)&&p.getInventory().contains(new ItemStack(Items.ARROW))){
            for(int i=0;i<36;i++)if(p.getInventory().getItem(i).is(Items.BOW)){
                select(p,i);p.gameMode.useItem(p,p.level(),p.getMainHandItem(),InteractionHand.MAIN_HAND);return;
            }
        }
        selectSword(p);
        if(dist<=9&&p.hasLineOfSight(t)&&p.getAttackStrengthScale(0.5f)>=.9f){
            p.setSprinting(false);Winter.prepare(p,t);p.attack(t);p.swing(InteractionHand.MAIN_HAND);return;
        }
        if(dist>5.5)walk(p,t.position());
    }

    private static void walk(BotPlayer p,Vec3 target){
        Vec3 d=target.subtract(p.position());Vec3 flat=new Vec3(d.x,0,d.z);
        if(flat.lengthSqr()<.01)return;
        double speed=Math.clamp(p.getAttributeValue(Attributes.MOVEMENT_SPEED)*1.8,.08,.29);
        Vec3 step=flat.normalize().scale(speed);
        p.setSprinting(true);
        for(int i=0;i<5;i++){
            double a=i==0?0:(i%2==0?-1:1)*((i+1)/2)*Math.PI/4;
            Vec3 move=step.yRot((float)a);Vec3 next=p.position().add(move);
            var ground=BlockPos.containing(next.x,p.getY()-.15,next.z);
            if(p.level().getBlockState(ground).isAir()&&p.level().getBlockState(ground.below()).isAir())continue;
            if(p.level().noCollision(p,p.getBoundingBox().move(move))){
                p.move(MoverType.SELF,move);return;
            }
            if(i==0&&p.onGround()&&p.level().noCollision(p,p.getBoundingBox().move(move.add(0,1,0)))){
                p.jumpFromGround();p.move(MoverType.SELF,move.add(0,.38,0));return;
            }
        }
        p.setSprinting(false);
    }
}
