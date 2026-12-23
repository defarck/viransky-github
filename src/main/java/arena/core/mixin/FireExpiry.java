package arena.core.mixin;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FireBlock.class)
abstract class FireExpiry {
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void arena$expire(BlockState state,ServerLevel w,BlockPos pos,RandomSource random,CallbackInfo ci){
        if(arena.core.Gear.configured(w)){ci.cancel();w.removeBlock(pos,false);}
    }
}
