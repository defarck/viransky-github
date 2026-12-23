package arena.core.mixin;
import arena.core.Gear;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
abstract class ArenaFood {
    @Shadow private float exhaustionLevel;
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void arena$food(ServerPlayer p,CallbackInfo ci){
        if(!Gear.member(p))return;
        var data=(FoodData)(Object)this;
        data.setFoodLevel(20);
        data.setSaturation(0);
        exhaustionLevel=0;
        ci.cancel();
    }
}
