package arena.core;
import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.*;
import net.minecraft.world.damagesource.*;
import static arena.core.Shop.*;
import static arena.core.Core.*;

public final class Wards {
    int watch,soul,steel,fox,horns,broken;
    boolean ambush;
    record Shield(int end,float hp){}
    final Map<LivingEntity,Shield> shields=new HashMap<>();
    final Map<LivingEntity,Integer> rim=new HashMap<>(),banner=new HashMap<>(),silence=new HashMap<>();
    static int now(Entity e){return ((ServerLevel)e.level()).getServer().getTickCount();}
    static void sound(ServerPlayer p,int k){if(k==67)return;
        p.level().playSound(null,p.getX(),p.getY(),p.getZ(),SoundEvent.createVariableRangeEvent(id("recipe_"+k)),SoundSource.PLAYERS,.85f,1);
    }
    static boolean protectedByClock(Entity e){
        return e instanceof ServerPlayer p&&of(p)!=null&&of(p).ward.watch>now(p);
    }
    static boolean frozen(Entity e){
        return e instanceof ServerPlayer p&&of(p)!=null&&of(p).ward.soul>now(p);
    }
    static boolean muted(Entity e){
        return e instanceof ServerPlayer p&&of(p)!=null&&of(p).ward.broken>now(p);
    }
    static boolean block(LivingEntity e){
        if(protectedByClock(e)||frozen(e))return true;
        if(!(e instanceof ServerPlayer p))return false;
        var a=of(p);
        if(a==null||muted(p)||a.count[65]==0||a.until[65]>now(p))return false;
        a.until[65]=now(p)+Relics.cd(p,26);sound(p,65);note(p,"Сфера истины • способность заблокирована");return true;
    }
    static Shop owner(Entity e,int range){
        if(e instanceof ServerPlayer p)return of(p);
        if(e==null||!e.entityTags().contains("arena.helper")||!(e.level() instanceof ServerLevel w))return null;
        var s=worlds.get(w.getServer());if(s==null)return null;
        for(var id:s.stores.keySet())if(e.entityTags().contains("owner."+id)){
            var p=s.player(id);return p!=null&&p.level()==w&&p.distanceToSqr(e)<=range*range?s.stores.get(id):null;
        }
        return null;
    }
    static boolean stop(LivingEntity e,DamageSource d){
        if(frozen(e)||frozen(d.getEntity()))return true;
        if(protectedByClock(e)&&(d.is(DamageTypes.INDIRECT_MAGIC)||d.is(DamageTypes.MAGIC)||d.is(DamageTypes.WITHER)||d.is(DamageTypes.DRAGON_BREATH)||d.is(DamageTypes.SONIC_BOOM)))return true;
        if(!Sasuke.physical(d)||Relics.sure(d))return false;
        var a=owner(e,30);if(a==null)return false;
        float chance=e instanceof ServerPlayer&&!muted(e)?a.dodge():0;
        if(a.ward.rim.getOrDefault(e,0)>now(e))chance+=.2f;
        return chance>0&&e.getRandom().nextFloat()<chance;
    }
    static float guard(LivingEntity e,float amount){
        if(protectedByClock(e))return 0;
        var a=owner(e,20);
        if(a!=null&&a.count[75]>0&&!muted(e))amount*=.92f;
        if(e.level() instanceof ServerLevel w&&worlds.get(w.getServer()) instanceof Session s)
            for(var b:s.stores.values()){
                var shield=b.ward.shields.get(e);
                if(shield==null||shield.end<=now(e))continue;
                float used=Math.min(shield.hp,amount);amount-=used;
                b.ward.shields.put(e,new Shield(shield.end,shield.hp-used));
            }
        return amount;
    }
    static float regen(ServerPlayer p){
        var a=of(p);return a==null?1:(1+Math.min(.1f,.06f*a.count[68]))*(a.ward.horns>now(p)?2:1);
    }
    static float boost(Entity attacker,LivingEntity e,float amount){
        var a=owner(attacker,1000);
        if(a!=null&&a.ward.banner.getOrDefault(attacker,0)>now(attacker))return (amount+1)*(e instanceof Mob?1.15f:1);
        return amount;
    }
    static void drain(DamageSource d,float amount){
        if(!Sasuke.physical(d)||!(d.getEntity() instanceof LivingEntity e)||muted(e))return;
        var a=owner(e,20);
        if(a!=null&&a.count[73]>0&&e.getRandom().nextFloat()<.25f)e.setHealth(e.getHealth()+amount*.2f);
    }
    static float clampHealth(ServerPlayer p,float hp){
        var a=of(p);
        if(a==null||hp>=p.getHealth()||!p.isAlive())return hp;
        if(frozen(p))return p.getHealth();
        if(a.count[60]==0||muted(p)||a.until[60]>now(p)||hp>=p.getMaxHealth()*.35f)return hp;
        var s=worlds.get(p.level().getServer());if(!Sasuke.combat(s,p))return hp;
        a.ward.soul=now(p)+60;a.until[60]=now(p)+Relics.cd(p,240);sound(p,60);
        note(p,"Осколок души • защита на 3 с");
        return Math.min(p.getHealth(),p.getMaxHealth()*.35f);
    }
    boolean use(Shop a,ServerPlayer p,int k,int t){
        switch(k){
            case 59->shields.put(p,new Shield(t+200,12));
            case 61->{steel=t+100;mod(p,Attributes.KNOCKBACK_RESISTANCE,id("steel"),1);mod(p,Attributes.MOVEMENT_SPEED,id("steel"),.15);}
            case 62->{watch=t+180;p.addEffect(new MobEffectInstance(MobEffects.GLOWING,180,0,false,true,true));}
            case 66->{fox=t+120;mod(p,Attributes.MOVEMENT_SPEED,id("fox"),.3);}
            case 67->{
                if(a.reveal>0)return false;
                Winter.audio(p,"invis");a.cloak=260;ambush=a.crit=true;
                p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,260,0,false,false));mod(p,Attributes.MOVEMENT_SPEED,FAST,.15);
            }
            case 68->horns=t+120;
            case 70,74,75,76->{
                var team=new ArrayList<>(helpers(p,k==74?30:20));team.add(p);
                if(k==70){a.support(p,40);for(var e:team){a.buffs.get(e)[0]=400;e.setHealth(e.getHealth()+10);}}
                if(k==76)banner.clear();
                for(var e:team){
                    if(k==74)rim.put(e,t+200);
                    if(k==75)shields.put(e,new Shield(t+200,8));
                    if(k==76)banner.put(e,t+400);
                }
            }
            case 71->{
                var v=p.getLookAngle().horizontal().normalize();if(v.lengthSqr()<.01)return false;
                p.setDeltaMovement(v.x*1.05,.47,v.z*1.05);p.hurtMarked=true;
                a.boots=180;a.runner=p;mod(p,Attributes.MOVEMENT_SPEED,BOOT,.15);
            }
            default->{return false;}
        }
        return true;
    }
    void strike(LivingEntity e){
        ambush=false;if(protectedByClock(e))return;
        int end=now(e)+duration(e,120);
        silence.put(e,end);mod(e,Attributes.MOVEMENT_SPEED,id("broken"),-.35);
        if(e instanceof ServerPlayer q&&of(q)!=null)of(q).ward.broken=end;
    }
    void tick(Shop a,ServerPlayer p){
        int t=now(p);
        if(steel>0&&steel<=t)unsteel(p);
        if(fox>0&&fox<=t){fox=0;mod(p,Attributes.MOVEMENT_SPEED,id("fox"),0);}
        silence.entrySet().removeIf(x->{if(x.getValue()>t)return false;mod(x.getKey(),Attributes.MOVEMENT_SPEED,id("broken"),0);return true;});
        if(t%20==0){
            if(!muted(p)&&a.count[73]>0)for(var m:helpers(p,20))m.setHealth(m.getHealth()+1);
            if(!muted(p)&&a.count[74]>0)for(var m:helpers(p,30))m.setHealth(m.getHealth()+1);
            rim.forEach((m,end)->{if(m!=p&&end>=t&&m.isAlive())m.setHealth(m.getHealth()+1);});
        }
        rim.values().removeIf(end->end<=t);banner.values().removeIf(end->end<=t);shields.values().removeIf(v->v.end<=t);
    }
    void unsteel(ServerPlayer p){steel=0;mod(p,Attributes.KNOCKBACK_RESISTANCE,id("steel"),0);mod(p,Attributes.MOVEMENT_SPEED,id("steel"),0);}
    void clear(ServerPlayer p){
        if(steel>0)unsteel(p);if(fox>0)mod(p,Attributes.MOVEMENT_SPEED,id("fox"),0);
        if(watch>now(p)&&p.getEffect(MobEffects.GLOWING) instanceof MobEffectInstance fx&&fx.getDuration()<=180)p.removeEffect(MobEffects.GLOWING);
        silence.keySet().forEach(e->mod(e,Attributes.MOVEMENT_SPEED,id("broken"),0));
        silence.clear();shields.clear();rim.clear();banner.clear();ambush=false;watch=fox=horns=soul=broken=0;
    }
}
