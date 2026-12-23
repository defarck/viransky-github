package arena.core.mixin;

import arena.core.ArenaUI;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
abstract class PlayerHealth {
    @Inject(method="shouldRender",at=@At("HEAD"),cancellable=true)
    private void arena$hide(Entity e,net.minecraft.client.renderer.culling.Frustum f,double x,double y,double z,org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci){
        if(e instanceof Player p&&(ArenaUI.fx(p.getName().getString())&32)!=0)ci.setReturnValue(false);
    }
    @Inject(method="extractRenderState",at=@At("TAIL"))
    private void arena$hp(Entity entity,EntityRenderState state,float delta,CallbackInfo ci){
        if(entity instanceof Player user)arena.core.Spirit.remember(state,arena.core.ArenaUI.fx(user.getName().getString()),user.yBodyRot);
        else arena.core.Spirit.remember(state,0,0);
        if(state.nameTag==null||!(entity instanceof Player p)||!p.isAlive()||p.isInvisible()
            ||!ArenaUI.participant(p.getName().getString()))return;
        int hp=(int)Math.ceil(p.getHealth()),max=(int)Math.ceil(p.getMaxHealth());
        int color=hp*4<=max?0xff4747:hp*2<=max?0xffbf43:0x65ed88;
        state.nameTag=state.nameTag.copy().append(Component.literal("  ♥ "+hp+"/"+max).withColor(color));
    }
    @Inject(method="submit",at=@At("TAIL"))
    private void arena$draw(EntityRenderState state,com.mojang.blaze3d.vertex.PoseStack pose,net.minecraft.client.renderer.SubmitNodeCollector nodes,net.minecraft.client.renderer.state.level.CameraRenderState camera,CallbackInfo ci){
        arena.core.Spirit.draw(state,pose,nodes);
    }
}
@Mixin(net.minecraft.client.renderer.ItemInHandRenderer.class)
abstract class HiddenHands {
    @Inject(method="submitHandsWithItems",at=@At("HEAD"),cancellable=true)
    private void arena$hands(CallbackInfo ci){
        var p=net.minecraft.client.Minecraft.getInstance().player;
        if(p!=null&&(ArenaUI.fx(p.getName().getString())&32)!=0)ci.cancel();
    }
}
