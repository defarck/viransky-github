package arena.core;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.level.ClipContext;
final class ArenaEffects {
    static Vec3 floor(ServerPlayer p,Vec3 v){
        var hit=p.level().clip(new ClipContext(v.add(0,.4,0),v.add(0,-48,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        return hit.getType()==HitResult.Type.BLOCK&&hit.getDirection()==net.minecraft.core.Direction.UP?hit.getLocation():null;
    }
    static boolean place(ServerPlayer p,Mob m,int slot){
        var w=p.level();
        for(int i=0;i<25;i++){
            double a=Math.toRadians(p.getYRot()+slot*180+i*30),r=i==24?0:i<12?1.6:2.6;
            var v=floor(p,p.position().add(r*Math.cos(a),0,r*Math.sin(a)));
            if(v==null)continue;
            m.setPos(v);m.setNoGravity(false);m.setDeltaMovement(Vec3.ZERO);
            if(w.noCollision(m)&&w.getEntitiesOfClass(Mob.class,m.getBoundingBox(),q->q.entityTags().contains("arena.helper")).isEmpty()){
                m.setOnGround(true);return true;
            }
        }
        return false;
    }
    static void ground(Mob m){
        if(m.isPassenger())return;
        m.move(MoverType.SELF,new Vec3(0,-.35,0));
    }
    static void face(Mob m,LivingEntity q){
        var d=q.position().subtract(m.position());
        float y=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
        m.setYRot(y);m.setYHeadRot(y);m.yBodyRot=y;
    }
    static void pure(Core.Session s,ServerPlayer p,LivingEntity q,float amount){
        if(!Sasuke.enemy(s,p,q)||Wards.frozen(q)||Shop.of(p)!=null&&Shop.of(p).astral>0||q instanceof ServerPlayer target&&Core.revivalProtected(target))return;
        float before=q.getHealth();
        q.setHealth(Math.max(0,before-Core.revivalDamage(p.damageSources().playerAttack(p),amount)));
        float lost=Math.max(0,before-q.getHealth());
        if(q.getHealth()<=0&&q instanceof ServerPlayer u&&s.waves.duel(u)&&!s.waves.fight.lethal){
            s.waves.fight.recordDamage(u,p,lost);u.setHealth(u.getMaxHealth());s.waves.fight.finish(s,u.getUUID());return;
        }
        Shop.reflect(q,p,lost);
        if(q.getHealth()<=0)q.die(p.damageSources().playerAttack(p));
    }
}
