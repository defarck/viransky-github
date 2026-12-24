package arena.core.mixin;
import arena.core.Books;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(LivingEntity.class)
abstract class WaveLoot {
    @ModifyVariable(method="addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private net.minecraft.world.effect.MobEffectInstance arena$shorten(net.minecraft.world.effect.MobEffectInstance fx){
        if((Object)this instanceof ServerPlayer p&&fx.getEffect().value().getCategory()==net.minecraft.world.effect.MobEffectCategory.HARMFUL)
            return arena.core.Shop.shorten(p,fx);
        return fx;
    }
    @Inject(method="addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),cancellable=true)
    private void arena$ward(net.minecraft.world.effect.MobEffectInstance fx,Entity source,org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci){
        if((Object)this instanceof ServerPlayer p&&arena.core.Shop.clock(p)&&fx.getEffect().value().getCategory()==net.minecraft.world.effect.MobEffectCategory.HARMFUL)ci.setReturnValue(false);
    }
    @ModifyVariable(method="setHealth",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private float arena$threshold(float hp){
        return (Object)this instanceof ServerPlayer p&&p.level()!=null&&p.getHealth()>hp?arena.core.Shop.limit(p,hp):hp;
    }
    @ModifyVariable(method="heal",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private float arena$heal(float amount){
        return (Object)this instanceof ServerPlayer p&&arena.core.Gear.member(p)?arena.core.HeroRules.heal(p.getMaxHealth(),amount):amount;
    }
    @ModifyVariable(method="hurtServer",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private float arena$guard(float damage,ServerLevel w,DamageSource src,float original){
        damage=arena.core.Fighters.outgoing(src,damage);
        if((Object)this instanceof ServerPlayer player)damage=arena.core.Core.scaleHit(player,w,src,damage);
        damage=arena.core.Shop.modify((LivingEntity)(Object)this,src,damage);
        if((Object)this instanceof Mob m&&m.entityTags().contains("arena.baby")&&arena.core.Core.guarded(m))return damage*.25f;
        return damage;
    }
    @ModifyVariable(method="actuallyHurt",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private float arena$reviveDamage(float damage,ServerLevel w,DamageSource src,float original){
        return arena.core.Core.revivalDamage(src,damage);
    }
    @Inject(method="doPush",at=@At("HEAD"),cancellable=true)
    private void arena$phase(Entity other,CallbackInfo ci){
        if(arena.core.Core.phasing((LivingEntity)(Object)this)||arena.core.Core.phasing(other))ci.cancel();
    }
    @Inject(method="dropAllDeathLoot",at=@At("HEAD"),cancellable=true)
    private void arena$books(ServerLevel level,DamageSource source,CallbackInfo ci){
        if(((LivingEntity)(Object)this).entityTags().contains("arena.helper")){ci.cancel();return;}
        if((Object)this instanceof Mob mob && arena.core.Gear.configured(level)){
            ci.cancel();
            Books.drop(level,mob);
        }
    }
}
