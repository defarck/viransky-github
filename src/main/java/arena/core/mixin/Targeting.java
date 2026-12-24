package arena.core.mixin;
import net.minecraft.world.entity.*;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(Mob.class)
abstract class Targeting {
    @ModifyVariable(method="setTarget",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private LivingEntity arena$target(LivingEntity target){
        if(((Mob)(Object)this).entityTags().contains("arena.puppet")&&target instanceof ServerPlayer)return null;
        return target instanceof ServerPlayer p&&arena.core.Core.hidden(p)
            &&!(arena.core.Core.phasing(p)&&((Mob)(Object)this).entityTags().contains("arena.wave"))?null:target;
    }
}
