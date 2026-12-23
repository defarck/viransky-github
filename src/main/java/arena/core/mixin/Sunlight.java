package arena.core.mixin;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Mob.class)
abstract class Sunlight {
    @Inject(method="isSunBurnTick",at=@At("HEAD"),cancellable=true)
    private void arena$shade(CallbackInfoReturnable<Boolean> ci){
        if(((Mob)(Object)this).entityTags().contains("arena.wave")||((Mob)(Object)this).entityTags().contains("arena.helper"))ci.setReturnValue(false);
    }
}
