package arena.core.mixin;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.component.ResolvableProfile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Mannequin.class)
public interface CopySkin {
    @Invoker("setProfile") void arenaProfile(ResolvableProfile profile);
    @Invoker("setHideDescription") void arenaHide(boolean hide);
}
