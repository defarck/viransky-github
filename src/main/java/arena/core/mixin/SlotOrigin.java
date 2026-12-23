package arena.core.mixin;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(AbstractContainerScreen.class)
public interface SlotOrigin {
    @Accessor("hoveredSlot") net.minecraft.world.inventory.Slot arenaHoveredSlot();
    @Accessor("leftPos") int arenaLeft();
    @Accessor("topPos") int arenaTop();
}
