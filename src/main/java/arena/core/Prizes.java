package arena.core;
import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.effect.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import static arena.core.Core.*;

final class Prizes {
    record Offer(int token,int[] items){}
    final Map<UUID,Offer> offers=new HashMap<>();
    final Random rng=new Random();
    int seq;
    static final String[] tiers={"leather","chainmail","iron","golden","diamond","netherite"};
    static final String[] parts={"helmet","chestplate","leggings","boots"};
    static final String[] names={"Регенерация","Сила I","Сила II","Огнестойкость","Исцеление I","Исцеление II"};
    static void flag(ItemStack t,String key){CustomData.update(DataComponents.CUSTOM_DATA,t,d->d.putBoolean(key,true));}
    static boolean has(ItemStack t,String key){return t.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getBooleanOr(key,false);}
    static void top(Player p,ItemStack t,boolean upgrade){
        var reg=p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for(var key:List.of(Enchantments.KNOCKBACK,Enchantments.BANE_OF_ARTHROPODS,Enchantments.SMITE,Enchantments.FIRE_ASPECT)){
            var ench=reg.getOrThrow(key);
            int n=upgrade?EnchantmentHelper.getItemEnchantmentLevel(ench,t)+1:1;
            t.enchant(ench,Math.min(n,ench.value().getMaxLevel()));
        }
    }
    static ItemStack item(Player p,int code){
        int i=code%100,r=code/100;
        var reg=p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        if(i<24){
            var t=new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:"+tiers[i/4]+"_"+parts[i%4])));
            if(r%4==0)t.enchant(reg.getOrThrow(Enchantments.THORNS),1);
            return t;
        }
        if(i<30)return new ItemStack(new Item[]{Items.WOODEN_SWORD,Items.STONE_SWORD,Items.GOLDEN_SWORD,Items.IRON_SWORD,Items.DIAMOND_SWORD,Items.NETHERITE_SWORD}[i-24]);
        if(i<32){
            var t=new ItemStack(Items.BOW);t.set(DataComponents.UNBREAKABLE,net.minecraft.util.Unit.INSTANCE);t.enchant(reg.getOrThrow(Enchantments.INFINITY),1);
            if(i==31)t.enchant(reg.getOrThrow(Enchantments.FLAME),1);return t;
        }
        if(i==32)return new ItemStack(Items.GOLDEN_APPLE);
        if(i==33){var t=new ItemStack(Items.SHIELD);Gear.init(t);return t;}
        if(i==34){
            var t=new ItemStack(Items.IRON_SWORD);flag(t,"arena_ice");
            t.set(DataComponents.ITEM_MODEL,Identifier.parse("arenacore:frost"));
            t.set(DataComponents.CUSTOM_NAME,c("Ледяной клинок"));return t;
        }
        if(i>=59){
            var sword=new ItemStack(i==60?Items.NETHERITE_SWORD:Items.DIAMOND_SWORD);
            sword.set(DataComponents.UNBREAKABLE,net.minecraft.util.Unit.INSTANCE);
            if(i==61){
                flag(sword,"arena_frostmourne");sword.set(DataComponents.ITEM_MODEL,Identifier.parse("arenacore:frostmourne"));
                sword.set(DataComponents.CUSTOM_NAME,c("Фростморн"));
            }else{flag(sword,"arena_top");top(p,sword,false);}
            return sword;
        }
        if(i>=54){
            var arrow=new ItemStack(Items.TIPPED_ARROW,8);
            var fx=i<56?MobEffects.SLOWNESS:i<58?MobEffects.POISON:MobEffects.WEAKNESS;
            arrow.set(DataComponents.POTION_DURATION_SCALE,1f);
            arrow.set(DataComponents.POTION_CONTENTS,new PotionContents(Optional.empty(),Optional.empty(),List.of(new MobEffectInstance(fx,40,i==55||i==57?1:0)),Optional.empty()));
            arrow.set(DataComponents.CUSTOM_NAME,c(new String[]{"Замедление I","Замедление II","Отравление I","Отравление II","Слабость I"}[i-54]+" • 2 с"));
            return arrow;
        }
        boolean black=i==35;
        int form=black?1:(i-36)/6,e=black?0:(i-36)%6;
        var t=new ItemStack(new Item[]{Items.POTION,Items.SPLASH_POTION,Items.LINGERING_POTION}[form]);
        var type=switch(e){case 0->MobEffects.REGENERATION;case 1,2->MobEffects.STRENGTH;case 3->MobEffects.FIRE_RESISTANCE;default->MobEffects.INSTANT_HEALTH;};
        if(!black)t.set(DataComponents.POTION_DURATION_SCALE,1f);
        int duration=e>=4?1:(16+r)*20;
        var effect=new MobEffectInstance(type,duration,e==2||e==5?1:0);
        t.set(DataComponents.POTION_CONTENTS,new PotionContents(Optional.empty(),black?Optional.of(0x090610):Optional.empty(),black?List.of():List.of(effect),Optional.empty()));
        t.set(DataComponents.CUSTOM_NAME,c(black?"Чёрные узы • 8 с":new String[]{"","Взрывное • ","Оседающее • "}[form]+names[e]+(e>=4?"":" • "+(16+r)+" с")));
        if(black)flag(t,"arena_link");
        flag(t,"arena_refill");return t;
    }
    static ItemStack reroll(Player p){
        for(int i=0;i<=40;i++){
            var t=p.getInventory().getItem(i);
            if(t.is(Items.ENCHANTED_BOOK)&&has(t,"arena_reroll"))return t;
        }
        return ItemStack.EMPTY;
    }
    void open(ServerPlayer p){
        var o=offers.get(p.getUUID());if(o==null)return;
        if(!Bots.fake(p)&&ServerPlayNetworking.canSend(p,Panel.ID))ServerPlayNetworking.send(p,new Panel("reward;"+o.token+";"+String.join(";",Arrays.stream(o.items).mapToObj(Integer::toString).toList())));
    }
    void offer(ServerPlayer p){
        var old=offers.get(p.getUUID());
        var pool=PrizePlan.choices(rng,old==null?null:old.items);
        PrizePlan.frost(rng,pool,old==null?null:old.items,Winter.eligible(p));
        offers.put(p.getUUID(),new Offer(++seq,pool));
        open(p);
    }
    void grant(ServerPlayer p,ItemStack t){
        if(!p.getInventory().add(t)&&!t.isEmpty())p.drop(t,false);
    }
    int choose(ServerPlayer p,int token,int k){
        var o=offers.get(p.getUUID());
        if(o==null||token!=o.token||!p.isAlive()||p.isSpectator())return 0;
        if(k==PrizePlan.SIZE){
            var b=reroll(p);if(b.isEmpty()){p.sendSystemMessage(c("Нужна книга реролла"));return 0;}
            b.shrink(1);p.getInventory().setChanged();offer(p);return 1;
        }
        if(o.items[k]==61&&!Winter.claim(p))return 0;
        var t=item(p,o.items[k]);offers.remove(p.getUUID());boolean bow=t.is(Items.BOW);
        grant(p,t);
        if(bow&&!p.getInventory().contains(new ItemStack(Items.ARROW)))grant(p,new ItemStack(Items.ARROW));
        return 1;
    }
}
