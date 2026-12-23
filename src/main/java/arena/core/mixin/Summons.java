package arena.core.mixin;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(targets="acid.Athena",remap=false)
abstract class Summons {
    @Inject(method="place",at=@At("RETURN"))
    private static void arena$child(ServerLevel w,Mob source,Mob child,double distance,double angle,CallbackInfoReturnable<Boolean> ci){
        if(ci.getReturnValueZ())arena.core.Core.child(source,child);
    }
}
