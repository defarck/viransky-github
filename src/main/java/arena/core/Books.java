package arena.core;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import static arena.core.Core.*;

public final class Books {
    private static final String KEY="arenacore_book";
    private static final String[] names={"Книга урона","Книга регенерации","Книга здоровья"};
    private static final String[] effects={"+1 к атаке","+1 к регену (1 HP за 5 с до штрафа)","+5 HP"};
    static ItemStack model(ItemStack t,int slot){
        String id=switch(slot){
            case 28->"damage";case 29->"regen";case 30->"health";
            case 31->"upgrade";case 33->"reroll";default->throw new IllegalArgumentException();
        };
        t.set(DataComponents.ITEM_MODEL,net.minecraft.resources.Identifier.parse("arenacore:book_"+id));
        t.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,false);
        return t;
    }
    static void refresh(ItemStack t){
        if(!t.is(Items.ENCHANTED_BOOK))return;
        var tag=t.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        int k=tag.getBooleanOr("arena_reroll",false)?33:tag.getIntOr(KEY,0);
        if((k>=28&&k<=31)||k==33)model(t,k);
    }
    static ItemStack create(int slot){
        var t=new ItemStack(Items.ENCHANTED_BOOK);
        CustomData.update(DataComponents.CUSTOM_DATA,t,tag->tag.putInt(KEY,slot));
        t.set(DataComponents.CUSTOM_NAME,c(names[slot-28]+" • ПКМ"));
        return model(t,slot);
    }
    static ItemStack voucher(){
        var t=new ItemStack(Items.ENCHANTED_BOOK);
        CustomData.update(DataComponents.CUSTOM_DATA,t,tag->tag.putInt(KEY,31));
        t.set(DataComponents.CUSTOM_NAME,c("Книга улучшения • бесплатно у кузнеца"));
        return model(t,31);
    }
    static ItemStack coin(int wave){
        int value=HeroRules.coin(wave);
        var t=new ItemStack(Items.GOLD_NUGGET);
        CustomData.update(DataComponents.CUSTOM_DATA,t,tag->{tag.putInt(KEY,32);tag.putInt("coin_value",value);});
        t.set(DataComponents.ITEM_MODEL,net.minecraft.resources.Identifier.fromNamespaceAndPath("arenacore","coin"));
        t.set(DataComponents.CUSTOM_NAME,c("Монета • +"+value+" золота • ПКМ"));
        return t;
    }
    static ItemStack ticket(net.minecraft.world.entity.player.Player p){
        var inv=p.getInventory();
        for(int i=0;i<=40;i++){
            var t=inv.getItem(i);
            if(t.is(Items.ENCHANTED_BOOK)&&t.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getIntOr(KEY,0)==31)return t;
        }
        return ItemStack.EMPTY;
    }
    static ItemStack rerollBook(){
        var book=new ItemStack(Items.ENCHANTED_BOOK);
        Prizes.flag(book,"arena_reroll");
        book.set(DataComponents.CUSTOM_NAME,c("Книга реролла"));
        return model(book,33);
    }
    public static void drop(ServerLevel level,Mob m){
        if(m.entityTags().contains("arena.helper"))return;
        var session=worlds.get(level.getServer());int wave=session==null?1:session.waves.round;
        if(m.entityTags().contains("arena.boss")){
            int first=m.getRandom().nextInt(6);
            m.spawnAtLocation(level,loot(wave,first));
            m.spawnAtLocation(level,loot(wave,Overtime.other(first,m.getRandom().nextInt(5))));
            return;
        }
        if(!RoundPlan.bookRoll(m.getRandom().nextInt(100)))return;
        m.spawnAtLocation(level,loot(wave,m.getRandom().nextInt(6)));
    }
    static ItemStack loot(int wave,int pick){
        return switch(pick){
            case 3->voucher();
            case 4->coin(wave);
            case 5->rerollBook();
            default->create(28+pick);
        };

    }
    static boolean give(ServerPlayer p,int slot){
        var inv=p.getInventory();
        var old=inv.getSelectedItem();
        var book=create(slot);Prizes.flag(book,"arena_bought_book");
        if(!old.isEmpty()){
            int free=inv.getFreeSlot();
            if(free<0)return false;
            inv.setItem(free,old);
        }
        inv.setSelectedItem(book);
        inv.setChanged();
        p.containerMenu.broadcastChanges();
        return true;
    }
    static InteractionResult use(Session s,ServerPlayer p,InteractionHand hand){
        var t=p.getItemInHand(hand);
        if(s!=null&&s.waves.fight.frozen(p))return t.is(Items.POTION)?InteractionResult.PASS:InteractionResult.FAIL;
        if(t.is(Items.GOLD_NUGGET)&&t.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getIntOr(KEY,0)==32){
            if(!Traders.allowed(s,p)||!p.isAlive()||p.isSpectator())return InteractionResult.FAIL;
            int value=t.get(DataComponents.CUSTOM_DATA).copyTag().getIntOr("coin_value",200);s.funds.reward(p.getUUID(),value);t.shrink(1);p.getInventory().setChanged();
            p.sendSystemMessage(c("+"+value+" золота"),true);s.sync(p,false);return InteractionResult.SUCCESS;
        }
        int slot=t.is(Items.ENCHANTED_BOOK)?t.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getIntOr(KEY,0):0;
        if(slot<28||slot>30)return protectedPlayer(p)?InteractionResult.FAIL:InteractionResult.PASS;
        if(!Traders.allowed(s,p)||!p.isAlive()||p.isSpectator())return InteractionResult.FAIL;
        var b=s.bonus.computeIfAbsent(p.getUUID(),u->new Traders.Bonuses());
        switch(slot){
            case 28->{
                p.getAttribute(Attributes.ATTACK_DAMAGE).removeModifier(Traders.POWER);
                p.getAttribute(Attributes.ATTACK_DAMAGE).addTransientModifier(new AttributeModifier(Traders.POWER,++b.damage,AttributeModifier.Operation.ADD_VALUE));
            }
            case 29->b.regen++;
            case 30->{
                var a=p.getAttribute(Attributes.MAX_HEALTH);
                a.setBaseValue(a.getBaseValue()+5);p.heal(5);
            }
        }
        t.shrink(1);
        p.getInventory().setChanged();
        p.sendSystemMessage(c(names[slot-28]+" • "+effects[slot-28]),true);
        s.sync(p,false);
        return InteractionResult.SUCCESS;
    }
}
