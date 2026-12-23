package arena.core.mixin;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(KeyMapping.class)
public interface ActionClick {
    @Accessor("clickCount") int arenaClicks();
    @Accessor("clickCount") void arenaClicks(int count);
}
