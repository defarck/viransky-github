package arena.core;

import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.effect.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;

public final class Gear {
    record Return(int slot,ItemStack item){}
    static final Map<UUID,List<Return>> pending=new HashMap<>();
    record Link(long expires,List<Mob> group){}
    static final Map<UUID,Link> links=new HashMap<>();
    static boolean sharing;
    public static boolean configured(ServerLevel w){
        var s=Core.worlds.get(w.getServer());return s!=null&&(s.lobby!=null||!s.arenas.isEmpty());
    }
    public static boolean blockThrow(ServerPlayer p){
        var s=Core.worlds.get(p.level().getServer());
        if(s==null||!s.draft.members.contains(p.getUUID()))return false;
        return s.waves.fight.frozen(p)||s.draft.phase!=Draft.Phase.RUNNING||(!s.waves.mobs.containsKey(p.getUUID())&&!s.waves.duel(p));
    }
    public static boolean member(ServerPlayer p){
        var s=Core.worlds.get(p.level().getServer());return s!=null&&s.draft.members.contains(p.getUUID());
    }
    static void init(ItemStack t){
        if(!Prizes.has(t,"arena_shield")){
            t.setDamageValue(0);t.set(DataComponents.MAX_DAMAGE,3);
            Prizes.flag(t,"arena_shield");
        }
    }
    static void tick(ServerPlayer p,boolean fighting,boolean duel){
        for(int i=0;i<=40;i++){
            var piece=p.getInventory().getItem(i);
            if(piece.is(net.minecraft.tags.ItemTags.SWORDS)||piece.is(Items.BOW)||piece.is(net.minecraft.tags.ItemTags.HEAD_ARMOR)||piece.is(net.minecraft.tags.ItemTags.CHEST_ARMOR)||piece.is(net.minecraft.tags.ItemTags.LEG_ARMOR)||piece.is(net.minecraft.tags.ItemTags.FOOT_ARMOR)){
                if(piece.getDamageValue()>0)piece.setDamageValue(0);
                if(!piece.has(DataComponents.UNBREAKABLE))piece.set(DataComponents.UNBREAKABLE,net.minecraft.util.Unit.INSTANCE);
            }
        }
        for(int i=0;i<=40;i++){var t=p.getInventory().getItem(i);if(t.is(Items.SHIELD))init(t);}
        if(fighting||duel)pending.computeIfAbsent(p.getUUID(),k->new ArrayList<>());
        else if(pending.containsKey(p.getUUID()))finish(p);
    }
    static void store(ServerPlayer p,ItemStack t){
        var list=pending.get(p.getUUID());if(list==null)return;
        int slot=p.getInventory().getSelectedSlot();
        if(t==p.getOffhandItem())slot=40;
        list.add(new Return(slot,t.copyWithCount(1)));
    }
    public static void used(ServerPlayer p,ItemStack t){
        if(!p.isCreative()&&Prizes.has(t,"arena_refill"))store(p,t);
    }
    public static boolean block(ServerPlayer p,ItemStack t){
        if(!member(p)||!t.is(Items.SHIELD))return false;
        init(t);
        if(t.getDamageValue()+1>=t.getMaxDamage()){
            var list=pending.get(p.getUUID());
            t.setDamageValue(0);if(list!=null)store(p,t);
            t.shrink(1);p.stopUsingItem();
            p.sendSystemMessage(Core.c("Щит сломан"),true);
        }else t.setDamageValue(t.getDamageValue()+1);
        p.getInventory().setChanged();return true;
    }
    static void recover(ServerPlayer p){
        p.stopUsingItem();finish(p);p.clearFire();p.fallDistance=0;
        p.removeAllEffects();p.setHealth(p.getMaxHealth());
    }
    static void finish(ServerPlayer p){
        var list=pending.remove(p.getUUID());if(list==null)return;
        p.removeAllEffects();
        var inv=p.getInventory();
        for(var r:list){
            var old=inv.getItem(r.slot);
            if(old.isEmpty()||old.is(Items.GLASS_BOTTLE)&&old.getCount()==1&&r.item.is(Items.POTION))inv.setItem(r.slot,r.item);
            else if(!inv.add(r.item)&&!r.item.isEmpty())p.drop(r.item,false);
        }
        inv.setChanged();
    }
    public static void splash(AbstractThrownPotion potion,net.minecraft.world.phys.HitResult hit){
        if(potion.getOwner() instanceof ServerPlayer owner&&Shop.scale(owner)>1){
            var t=potion.getItem();t.set(DataComponents.POTION_DURATION_SCALE,t.getOrDefault(DataComponents.POTION_DURATION_SCALE,1f)*Shop.scale(owner));
        }
        if(!(potion.level() instanceof ServerLevel w)||!Prizes.has(potion.getItem(),"arena_link"))return;
        var area=potion.getBoundingBox().move(hit.getLocation().subtract(potion.position()));
        float margin=net.minecraft.world.entity.projectile.ProjectileUtil.computeMargin(potion);
        var group=w.getEntitiesOfClass(Mob.class,area.inflate(4,2,4),m->m.isAlive()&&area.distanceToSqr(m.getBoundingBox().inflate(margin))<16);
        var link=new Link(w.getGameTime()+160,group);
        for(var m:group){
            links.put(m.getUUID(),link);
            w.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL,m.getX(),m.getY()+1,m.getZ(),30,.4,.5,.4,.1);
        }
    }
    public static void hit(ServerLevel w,Mob target,DamageSource src,float lost){
        if(lost<=0||sharing)return;
        if(Sasuke.melee(src)&&src.getDirectEntity() instanceof ServerPlayer p&&Prizes.has(p.getMainHandItem(),"arena_ice")){
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,300,0));
            w.sendParticles(net.minecraft.core.particles.ParticleTypes.SNOWFLAKE,target.getX(),target.getY()+1,target.getZ(),18,.4,.5,.4,.02);
        }
        var l=links.get(target.getUUID());
        if(l==null||w.getGameTime()>=l.expires)return;
        sharing=true;
        try{
            for(var m:l.group)if(m!=target&&m.isAlive()&&m.level()==w&&links.get(m.getUUID())==l){
                float hp=m.getHealth();
                m.setHealth(Math.max(0,hp-lost*.5f));
                w.sendParticles(net.minecraft.core.particles.ParticleTypes.DAMAGE_INDICATOR,m.getX(),m.getY()+1,m.getZ(),5,.25,.25,.25,.02);
                if(m.getHealth()<=0)m.die(src);
            }
        }finally{sharing=false;}
    }
}
