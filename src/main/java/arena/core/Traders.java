package arena.core;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.*;
import static arena.core.Core.*;

final class Traders {
    static final String[] ids={"forecast","upgrade","shop","trash"};
    static final String[] names={"Трибуна","Кузнец","Лавка","Мусорка"};
    static final Identifier POWER=Identifier.fromNamespaceAndPath("arenacore","book_attack"),
        EXTRA=Identifier.fromNamespaceAndPath("arenacore","sharp_extra");
    static int role(Entity e){
        if(e instanceof Villager)for(int i=0;i<4;i++)if(e.entityTags().contains("arena."+ids[i]))return i;
        return -1;
    }
    static int spawn(ServerPlayer p,int i){
        var v=EntityTypes.VILLAGER.create(p.level(),EntitySpawnReason.COMMAND);
        if(v==null)return 0;
        v.snapTo(p.getX(),p.getY(),p.getZ(),p.getYRot(),0);
        v.setNoAi(true);v.setPersistenceRequired();v.setInvulnerable(true);v.setSilent(true);
        v.setCustomName(c(names[i]));v.setCustomNameVisible(true);v.addTag("arena."+ids[i]);
        return p.level().addFreshEntity(v)?1:0;
    }
    static class Bonuses {int damage,regen;final int[] counts=new int[3];}
    static int overflow(ItemStack t){
        if(t.is(Items.BOW))return t.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getIntOr("arena_power",0);
        return (int)Math.round(2*t.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.EMPTY).modifiers().stream().filter(m->m.modifier().id().equals(EXTRA)).mapToDouble(m->m.modifier().amount()).sum());
    }
    static int sharp(ServerPlayer p,ItemStack stack){
        return EnchantmentHelper.getItemEnchantmentLevel(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS),stack);
    }
    static double damage(ServerPlayer p){
        int n=sharp(p,p.getMainHandItem());
        return (p.getAttributeValue(Attributes.ATTACK_DAMAGE)+(n==0?0:.5*n+.5))*Fighters.sword(p)*Winter.mult(p);
    }
    static void clear(ServerPlayer p){
        p.getAttribute(Attributes.MAX_HEALTH).removeModifier(Winter.HP);
        p.getAttribute(Attributes.ATTACK_DAMAGE).removeModifier(POWER);
    }
    static boolean allowed(Session s,ServerPlayer p){
        return s!=null&&s.draft.members.contains(p.getUUID())&&s.gold.containsKey(p.getUUID())&&
            (s.draft.phase==Draft.Phase.PREPARE||s.draft.phase==Draft.Phase.RUNNING);
    }
    static InteractionResult interact(Session s,ServerPlayer p,Entity e,InteractionHand hand){
        int i=role(e);
        if(i<0)return protectedPlayer(p)?InteractionResult.FAIL:InteractionResult.PASS;
        if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.SUCCESS;
        if(!allowed(s,p)){
            p.sendSystemMessage(c("Доступно после подготовки к матчу"),true);return InteractionResult.SUCCESS;
        }
        if(i==0){s.waves.fight.fans.update(s,p,true);return InteractionResult.SUCCESS;}
        if((i==1||i==2)&&net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p,Panel.ID)){
            s.sync(p,false);
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,new Panel("trade;"+e.getId()+";"+i));
            return InteractionResult.SUCCESS;
        }
        p.openMenu(new SimpleMenuProvider((id,inv,pl)->new Window(id,inv,s,p,e,i),c(names[i])));
        return InteractionResult.SUCCESS;
    }
    static final class Window extends ChestMenu {
        final Session s;final ServerPlayer p;final Entity npc;final int type;
        final UUID uid;
        int pending=-1;
        ItemStack sample=ItemStack.EMPTY;
        final int[] source=new int[54];
        final UUID[] targets=new UUID[54];
        Window(int id,Inventory inv,Session session,ServerPlayer owner,Entity entity,int role){
            super(MenuType.GENERIC_9x6,id,inv,new SimpleContainer(54),6);
            s=session;p=owner;npc=entity;type=role;uid=p.getUUID();draw();
        }
        public boolean stillValid(Player user){
            return user==p&&p.isAlive()&&npc.isAlive()&&p.level()==npc.level()&&p.distanceToSqr(npc)<64&&
                allowed(s,p);
        }
        public ItemStack quickMoveStack(Player user,int slot){return ItemStack.EMPTY;}
        void put(int k,Item item,String name,String... hint){
            var icon=tile(item,name,ChatFormatting.GOLD,hint);
            if(type==2&&k>=28&&k<=30)Books.model(icon,k);
            getContainer().setItem(k,icon);
        }
        void note(String text){p.sendSystemMessage(c(text));}
        boolean armor(ItemStack t){return t.is(ItemTags.HEAD_ARMOR)||t.is(ItemTags.CHEST_ARMOR)||t.is(ItemTags.LEG_ARMOR)||t.is(ItemTags.FOOT_ARMOR);}
        boolean skill(ItemStack t){return Core.skillToken(t)||Skills.resolve(t,1,0)>=0;}
        void draw(){
            getContainer().clearContent();Arrays.fill(source,-1);Arrays.fill(targets,null);
            int balance=s.gold.getOrDefault(uid,0);
            put(4,Items.GOLD_INGOT,"Баланс • "+balance);
            if(type==0){
                put(4,Items.PAPER,"Кто победит в матче?","Бесплатный выбор участника","Можно изменить до окончания матча");
                int j=9;
                for(var id:s.draft.members){
                    var q=s.player(id);if(q==null)continue;
                    targets[j]=id;put(j++,id.equals(s.predictions.get(uid))?Items.EMERALD:Items.PLAYER_HEAD,q.getName().getString());
                }
            }else if(type==2){
                put(28,Items.ENCHANTED_BOOK,"Книга урона • "+s.price(uid,28),"+1 к атаке до конца матча");
                put(29,Items.ENCHANTED_BOOK,"Книга регенерации • "+s.price(uid,29),"+1 к регену (1 HP за 5 с до штрафа) до конца матча");
                put(30,Items.ENCHANTED_BOOK,"Книга здоровья • "+s.price(uid,30),"+5 HP до конца матча");
                put(32,Items.NETHER_STAR,"Шард","Пока недоступен");
            }else{
                put(0,Items.BOOK,type==1?"Нажми на свою экипировку":"Выбери стопку для удаления",type==1?"Мощь и Острота • 75 зол.   Защита • 50 зол.":"Способности защищены");
                for(int i=0;i<Math.min(41,p.getInventory().getContainerSize());i++){
                    var t=p.getInventory().getItem(i);
                    if(t.isEmpty()||(type==1&&!armor(t)&&!t.is(Items.SHIELD)&&!t.is(Items.BOW)&&!t.is(ItemTags.SWORDS)))continue;
                    int pos=9+i;source[pos]=i;getContainer().setItem(pos,t.copy());
                }
                if(pending>=0)put(53,Items.BARRIER,"Удалить всю стопку?",sample.getHoverName().getString()+" × "+sample.getCount(),"Нажми для подтверждения");
            }
        }
        void buy(int k){
            int cost=s.price(uid,k);
            if(cost==0)return;
            int gold=s.gold.get(uid);if(gold<cost){note("Недостаточно золота");return;}
            if(!Books.give(p,k)){note("Освободи место в инвентаре");return;}
            Winter.personal(p,"purchase");s.gold.put(uid,gold-cost);s.bonus.computeIfAbsent(uid,x->new Bonuses()).counts[k-28]++;
        }
        void upgrade(ItemStack t){
            boolean bow=t.is(Items.BOW),weapon=bow||t.is(ItemTags.SWORDS);
            boolean shield=t.is(Items.SHIELD);if(!shield&&!weapon&&!armor(t))return;
            var ench=p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(bow?Enchantments.POWER:weapon?Enchantments.SHARPNESS:Enchantments.PROTECTION);
            int n=EnchantmentHelper.getItemEnchantmentLevel(ench,t);
            if(!shield&&!weapon&&n>=5){note("Защита уже максимальная");return;}
            var voucher=Books.ticket(p);
            long required=voucher.isEmpty()?HeroRules.cost(shield?t.getMaxDamage()-3:n+(weapon?overflow(t):0)):0;
            if(required>s.gold.get(uid)){note("Недостаточно золота");return;}
            int price=(int)required;
            if(s.gold.get(uid)<price){note("Недостаточно золота");return;}
            if(shield){Gear.init(t);t.set(DataComponents.MAX_DAMAGE,t.getMaxDamage()+1);}
            else if(n<255)t.enchant(ench,n+1);
            else if(bow){
                int extra=overflow(t)+1;
                CustomData.update(DataComponents.CUSTOM_DATA,t,tag->tag.putInt("arena_power",extra));
            }
            else{
                var mods=t.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.EMPTY);
                double bonus=mods.modifiers().stream().filter(m->m.modifier().id().equals(EXTRA)).mapToDouble(m->m.modifier().amount()).sum()+.5;
                t.set(DataComponents.ATTRIBUTE_MODIFIERS,mods.withModifierAdded(Attributes.ATTACK_DAMAGE,new AttributeModifier(EXTRA,bonus,AttributeModifier.Operation.ADD_VALUE),EquipmentSlotGroup.MAINHAND));
                note("Эффективная острота "+(255+Math.round(2*bonus)));
            }
            if(Prizes.has(t,"arena_top"))Prizes.top(p,t,true);
            if(price==0){voucher.shrink(1);note("Использована книга улучшения");}
            s.gold.put(uid,s.gold.get(uid)-price);p.getInventory().setChanged();
        }
        public void clicked(int k,int button,ContainerInput input,Player user){
            if(!stillValid(user)||input!=ContainerInput.PICKUP||button!=0||k<0||k>=90){broadcastFullState();return;}
            if(type==0){
                if(k<54&&targets[k]!=null&&s.draft.members.contains(targets[k])){
                    s.predictions.put(uid,targets[k]);note("Прогноз сохранён");
                }
            }else if(type==2)buy(k);
            else{
                int index=k<54?source[k]:k<81?k-54+9:k-81;
                if(type==3&&k==53&&pending>=0){
                    var current=p.getInventory().getItem(pending);
                    if(ItemStack.matches(current,sample)&&!skill(current))p.getInventory().removeItemNoUpdate(pending);
                    p.getInventory().setChanged();pending=-1;
                }else if(index>=0){
                    var t=p.getInventory().getItem(index);
                    if(!t.isEmpty()&&(k>=54||ItemStack.matches(t,getContainer().getItem(k)))){
                        if(type==1)upgrade(t);
                        else if(skill(t)){pending=-1;note("Способности нельзя удалить");}
                        else{pending=index;sample=t.copy();}
                    }
                }
            }
            draw();broadcastFullState();s.sync(p,false);
        }
    }
}
