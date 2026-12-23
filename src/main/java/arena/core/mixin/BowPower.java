package arena.core.mixin;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(AbstractArrow.class)
public abstract class BowPower {
    @org.spongepowered.asm.mixin.gen.Invoker("isInGround") public abstract boolean arena$ground();
    @Inject(method="tick",at=@At("TAIL"))
    private void arena$cleanup(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci){
        var arrow=(AbstractArrow)(Object)this;
        if(arrow.getType()!=net.minecraft.world.entity.EntityTypes.TRIDENT
            &&arrow.level() instanceof net.minecraft.server.level.ServerLevel w
            &&arena$ground()&&arena.core.Gear.configured(w))arrow.discard();
    }
    @ModifyArg(method="onHitEntity",index=4,at=@At(value="INVOKE",
        target="Lnet/minecraft/world/item/enchantment/EnchantmentHelper;modifyDamage(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float arena$power(float damage){
        var bow=((AbstractArrow)(Object)this).getWeaponItem();
        if(bow==null||!bow.is(Items.BOW))return damage;
        return damage+.5f*bow.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getIntOr("arena_power",0);
    }
}
