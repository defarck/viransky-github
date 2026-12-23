package arena.core.mixin;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(IronGolem.class)
abstract class GolemHit {
    @Redirect(method="doHurtTarget",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean arena$crit(Entity victim,ServerLevel world,DamageSource source,float damage){
        var g=(IronGolem)(Object)this;
        boolean crit=victim instanceof ServerPlayer&&g.entityTags().contains("arena.golem")&&g.getRandom().nextInt(4)==0;
        if(crit)g.addTag("arena.critical");
        boolean hit;
        try{hit=victim.hurtServer(world,source,crit?damage*2:damage);}
        finally{if(crit)g.removeTag("arena.critical");}
        if(hit&&crit){
            victim.push(0,1.05,0);victim.hurtMarked=true;
            world.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,victim.getX(),victim.getY()+1,victim.getZ(),20,.4,.6,.4,.25);
        }
        return hit;
    }
}
