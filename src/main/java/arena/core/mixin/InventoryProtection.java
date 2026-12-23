package arena.core.mixin;
import arena.core.Core;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(AbstractContainerMenu.class)
abstract class InventoryProtection {
    @Inject(method="clicked",at=@At("HEAD"),cancellable=true)
    private void arena$click(int slot,int button,ContainerInput input,Player player,CallbackInfo ci){
        var menu=(AbstractContainerMenu)(Object)this;
        if(player instanceof ServerPlayer sp&&Core.inArena(sp)&&(input==ContainerInput.THROW||slot==-999&&!menu.getCarried().isEmpty())){
            menu.broadcastFullState();ci.cancel();return;
        }
        boolean skill=Core.skillToken(menu.getCarried())||slot>=0&&slot<menu.slots.size()&&Core.skillToken(menu.getSlot(slot).getItem())
            ||input==ContainerInput.SWAP&&button>=0&&button<=40&&Core.skillToken(player.getInventory().getItem(button));
        if(player instanceof ServerPlayer&&skill&&!(menu==player.inventoryMenu&&slot>=9&&slot<=45&&
            (input==ContainerInput.PICKUP||input==ContainerInput.SWAP||input==ContainerInput.QUICK_MOVE))){
            menu.broadcastFullState();ci.cancel();return;
        }
        if(player instanceof ServerPlayer sp&&menu==sp.inventoryMenu&&input==ContainerInput.PICKUP&&slot>=9&&slot<=45&&
            (Core.stashPickup(sp,menu.getCarried())||Core.stashPickup(sp,menu.getSlot(slot).getItem())))return;
        if(player instanceof ServerPlayer p&&Core.protectedPlayer(p)&&!Core.duelPrep(p)&&!Core.isDraftMenu((AbstractContainerMenu)(Object)this)){
            ((AbstractContainerMenu)(Object)this).broadcastFullState();ci.cancel();
        }
    }
}
