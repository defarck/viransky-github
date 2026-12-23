package arena.core.mixin;
import arena.core.Gear;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(BlocksAttacks.class)
abstract class ShieldHit {
    @Inject(method="hurtBlockingItem",at=@At("HEAD"),cancellable=true)
    private void arena$shield(Level level,ItemStack t,LivingEntity user,InteractionHand hand,float damage,CallbackInfo ci){
        if(damage>0&&user instanceof ServerPlayer p&&Gear.block(p,t))ci.cancel();
    }
}
@Mixin(ServerExplosion.class)
abstract class Terrain {
    @Inject(method="interactsWithBlocks",at=@At("HEAD"),cancellable=true)
    private void arena$terrain(CallbackInfoReturnable<Boolean> ci){
        var e=((ServerExplosion)(Object)this).getDirectSourceEntity();
        if(e!=null&&e.getType()==EntityTypes.CREEPER)ci.setReturnValue(false);
    }
}
@Mixin(PotionContents.class)
abstract class Drink {
    @Redirect(method="onConsume",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/alchemy/PotionContents;applyToLivingEntity(Lnet/minecraft/world/entity/LivingEntity;F)V"))
    private void arena$longer(PotionContents potion,LivingEntity e,float scale){potion.applyToLivingEntity(e,scale*arena.core.Shop.scale(e));}
    @Inject(method="onConsume",at=@At("HEAD"))
    private void arena$drink(Level level,LivingEntity user,ItemStack t,Consumable consumable,CallbackInfo ci){
        if(user instanceof ServerPlayer p)Gear.used(p,t);
    }
}
@Mixin(ThrowablePotionItem.class)
abstract class Throw {
    @Inject(method="use",at=@At("HEAD"),cancellable=true)
    private void arena$throw(Level level,net.minecraft.world.entity.player.Player user,InteractionHand hand,CallbackInfoReturnable<InteractionResult> ci){
        if(user instanceof ServerPlayer p){
            if(Gear.blockThrow(p)){
                ci.setReturnValue(InteractionResult.FAIL);
                p.inventoryMenu.broadcastFullState();
                return;
            }
            Gear.used(p,p.getItemInHand(hand));
        }
    }
}
@Mixin(AbstractThrownPotion.class)
abstract class Splash {
    @Inject(method="onHit",at=@At("HEAD"))
    private void arena$splash(HitResult hit,CallbackInfo ci){Gear.splash((AbstractThrownPotion)(Object)this,hit);}
}
@Mixin(LivingEntity.class)
abstract class Share {
    @Unique private float arena$before;
    @Inject(method="actuallyHurt",at=@At("HEAD"))
    private void arena$start(ServerLevel w,DamageSource src,float damage,CallbackInfo ci){
        arena$before=((LivingEntity)(Object)this).getHealth();
    }
    @Inject(method="actuallyHurt",at=@At("RETURN"))
    private void arena$end(ServerLevel w,DamageSource src,float damage,CallbackInfo ci){
        if((Object)this instanceof Mob m){
            float lost=arena$before-m.getHealth();
            arena.core.Shop.cleave(m,src,lost);
            Gear.hit(w,m,src,lost);
        }
    }
}
@Mixin(net.minecraft.world.entity.player.Player.class)
abstract class ReflectHit {
    @Unique private float arena$startHealth;
    @Inject(method="actuallyHurt",at=@At("HEAD"))
    private void arena$record(ServerLevel level,DamageSource src,float dmg,CallbackInfo ci){
        arena$startHealth=((LivingEntity)(Object)this).getHealth();
    }
    @Inject(method="actuallyHurt",at=@At("RETURN"))
    private void arena$reflect(ServerLevel level,DamageSource src,float dmg,CallbackInfo ci){
        var e=(LivingEntity)(Object)this;
        arena.core.Shop.cleave(e,src,arena$startHealth-e.getHealth());
        arena.core.Shop.reflect(e,src.getEntity(),arena$startHealth-e.getHealth());
    }
}
