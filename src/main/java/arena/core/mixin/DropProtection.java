package arena.core.mixin;
import arena.core.Core;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ServerPlayer.class)
abstract class DropProtection {
    @Inject(method="drop(Z)V",at=@At("HEAD"),cancellable=true)
    private void arena$drop(boolean all,CallbackInfo ci){
        ServerPlayer p=(ServerPlayer)(Object)this;
        if(Core.inArena(p)||Core.protectedPlayer(p)||Core.skillToken(p.getMainHandItem())){p.containerMenu.broadcastFullState();ci.cancel();}
    }
}
