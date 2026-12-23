package arena.core;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;

public final class Spawns {
    static final String[] POOL=("rider baby king skeleton endermite zombified_piglin silverfish cave_spider vindicator evoker warrior venomloom blaze wither_skeleton wolf").split(" ");
    public static String roll(ServerLevel w,boolean slime){
        String[] extras=slime?new String[]{"witch","zombie","spider","creeper"}:new String[]{"slime"};
        int i=w.getRandom().nextInt(POOL.length+extras.length);
        return i<POOL.length?POOL[i]:extras[i-POOL.length];
    }
    static void equip(Mob m,EquipmentSlot slot,Item item){m.setItemSlot(slot,new ItemStack(item));}
    public static List<Mob> build(ServerLevel w,String id){
        String path=switch(id){
            case "baby","king","warrior"->"zombie";
            case "rider"->"spider";case "stone"->"iron_golem";
            default->id;
        };
        boolean acid=Set.of("venomloom","athena","illusionist").contains(id);
        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath(acid?"acid":"minecraft",path)).orElse(null);
        if(type==null||!(type.create(w,EntitySpawnReason.TRIGGERED) instanceof Mob m))return List.of();
        switch(id){
            case "rider"->{var rider=build(w,"skeleton");return List.of(m,rider.get(0));}
            case "stone"->{m.addTag("arena.stone");m.setCustomName(Core.c("Каменный голем"));}
            case "skeleton"->equip(m,EquipmentSlot.MAINHAND,Items.BOW);
            case "venomloom"->m.addTag("arena.weaver");
            case "baby"->{((Zombie)m).setBaby(true);m.addTag("arena.baby");}
            case "king"->{equip(m,EquipmentSlot.HEAD,Items.GOLDEN_HELMET);m.addTag("arena.king");m.setCustomName(net.minecraft.network.chat.Component.literal("Король зомби"));}
            case "warrior"->{
                equip(m,EquipmentSlot.HEAD,Items.IRON_HELMET);equip(m,EquipmentSlot.CHEST,Items.IRON_CHESTPLATE);
                equip(m,EquipmentSlot.LEGS,Items.IRON_LEGGINGS);equip(m,EquipmentSlot.FEET,Items.IRON_BOOTS);
                equip(m,EquipmentSlot.MAINHAND,Items.IRON_SWORD);
            }
            case "wither_skeleton"->equip(m,EquipmentSlot.MAINHAND,Items.STONE_SWORD);
            case "vindicator"->equip(m,EquipmentSlot.MAINHAND,Items.IRON_AXE);
            case "zombified_piglin"->equip(m,EquipmentSlot.MAINHAND,Items.GOLDEN_SWORD);
            case "slime"->((Slime)m).setSize(3,true);
            case "iron_golem"->{m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300);m.setHealth(300);m.addTag("arena.golem");}
        }
        if(Set.of("iron_golem","athena","illusionist").contains(id))m.addTag("arena.boss");
        return List.of(m);
    }
    public static boolean add(ServerLevel w,List<Mob> group,ServerPlayer p){
        for(var m:group){
            if(!w.addFreshEntity(m)){for(var a:group)a.discard();return false;}
            if(p!=null)m.setTarget(p);
        }
        if(group.size()==2&&!group.get(1).startRiding(group.get(0),true,true)){
            for(var a:group)a.discard();return false;
        }
        return true;
    }
}
