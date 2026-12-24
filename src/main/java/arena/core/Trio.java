package arena.core;

import java.util.*;
import arena.core.Draft.Hero;
import static arena.core.Core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.effect.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import com.mojang.math.Transformation;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

final class Trio extends Sasuke {
    final Hero hero;
    ServerPlayer player;
    final TrioInfo.Skill[] skills;
    static final Identifier LIFE=Identifier.parse("arenacore:souls"),FAST=Identifier.parse("arenacore:sweets");
    int souls,hidden,haste,linkEnd,nextMind,fear,chaos,flight,escapeUntil;
    Display.BlockDisplay thread;
    LivingEntity linked,scared;
    Mob puppet;
    ServerPlayer confused;
    Vec3 orb,stop;
    final List<Integer> boosts=new ArrayList<>();
    record Trap(Vec3 at,int id){}
    final List<Trap> boxes=new ArrayList<>();
    boolean placeTrap(){
        var at=player.position();
        var marker=EntityTypes.ITEM_DISPLAY.create(player.level(),EntitySpawnReason.COMMAND);
        if(marker==null)return false;
        marker.getSlot(0).set(Pain.model("trick_box"));
        marker.setNoGravity(true);
        // Only the owner receives this client-side display.
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(marker.getId(),marker.getUUID(),
            at.x,at.y+.24,at.z,0,0,marker.getType(),0,Vec3.ZERO,0));
        var values=marker.getEntityData().getNonDefaultValues();
        if(values!=null)player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket(marker.getId(),values));
        boxes.add(new Trap(at,marker.getId()));return true;
    }
    void erase(Trap trap){
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(trap.id));
    }
    final Set<UUID> inside=new HashSet<>();
    final Map<UUID,Integer> hits=new HashMap<>();
    final Map<Entity,Integer> arrows=new HashMap<>();
    record Pet(LivingEntity mob,float damage,int end,boolean bow,boolean clonePet){}
    final List<Pet> pets=new ArrayList<>();
    Trio(Hero h,ServerPlayer p){hero=h;skills=TrioInfo.list(h);player=p;}
    static Trio of(ServerPlayer p){
        var s=worlds.get(p.level().getServer());
        return s!=null&&s.ninja.get(p.getUUID()) instanceof Trio t?t:null;
    }
    int now(){return player.level().getServer().getTickCount();}
    boolean revealed(){var shop=Shop.of(player);return shop!=null&&shop.reveal>0;}
    @Override int visual(){return hidden>now()&&!revealed()?32:0;}
    @Override int cd(int k,int tick){return k>=skills.length?0:Math.max(0,(until[k]-tick+19)/20);}
    static ItemStack icon(TrioInfo.Skill skill,int k){
        var t=new ItemStack(Items.PAPER);
        Prizes.flag(t,"arena_sasuke");Prizes.flag(t,"trio_"+k);
        t.set(DataComponents.ITEM_MODEL,Identifier.parse("minecraft:"+skill.icon()));
        t.set(DataComponents.CUSTOM_NAME,c(skill.name()));
        var lines=TrioInfo.lore(skill.desc());
        lines.add(c(skill.timer()));t.set(DataComponents.LORE,new ItemLore(lines));return t;
    }
    @Override void equip(ServerPlayer p){
        var inv=p.getInventory();
        for(int k=0;k<skills.length;k++){
            var old=inv.getItem(9+k);inv.setItem(9+k,icon(skills[k],k));
            if(!old.isEmpty()&&!token(old)&&!inv.add(old))p.drop(old,false);
        }
        count(0);inv.setChanged();p.inventoryMenu.broadcastFullState();
    }
    void count(int delta){
        if(hero!=Hero.SPIRIT)return;
        souls=Math.clamp(souls+delta,0,50);
        var inv=player.getInventory();
        for(int i=0;i<inv.getContainerSize();i++){
            var t=inv.getItem(i);
            if(token(t)&&Prizes.has(t,"trio_0")){
                t.setCount(Math.max(1,souls));
                t.set(DataComponents.CUSTOM_NAME,c("Собиратель душ • "+souls+"/50"));inv.setChanged();break;
            }
        }
    }
    void maxHp(){
        Shop.mod(player,Attributes.MAX_HEALTH,LIFE,5*boosts.size());
        if(player.getHealth()>player.getMaxHealth())player.setHealth(player.getMaxHealth());
    }
    void fast(boolean on){
        var a=player.getAttribute(Attributes.ATTACK_SPEED);a.removeModifier(FAST);
        if(on)a.addTransientModifier(new AttributeModifier(FAST,1,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    void hide(int ticks){
        hidden=now()+ticks;
        var s=worlds.get(player.level().getServer());
        // Spirit is visually hidden in the wave, but vanilla mob AI must retain full visibility.
        if(!revealed()&&(hero!=Hero.SPIRIT||s==null||s.waves.duel(player)))player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,ticks,0,false,false));
        if(hero!=Hero.SPIRIT&&!revealed())for(var m:player.level().getEntitiesOfClass(Mob.class,player.getBoundingBox().inflate(60),m->m.getTarget()==player))m.setTarget(null);
    }
    void explode(Session s,Vec3 at,int base){
        var w=player.level();
        w.sendParticles(ParticleTypes.FIREWORK,at.x,at.y+.8,at.z,100,.5,.5,.5,.28);
        w.playSound(null,player.blockPosition(),net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_BLAST,net.minecraft.sounds.SoundSource.PLAYERS,1,1);
        for(var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(4),e->enemy(s,player,e)&&e.distanceToSqr(at)<=16))
            if(combat(s,player)&&enemy(s,player,e))magic(player,e,TrioRules.blast(base,s.waves.round));
    }
    static float limit(ServerPlayer p,float hp){
        var t=of(p);if(t==null||t.hero!=Hero.JESTER)return hp;
        if(t.hidden>t.now()&&hp<p.getHealth())return p.getHealth();
        var s=worlds.get(p.level().getServer());
        if(hp<=0&&p.isAlive()&&t.escapeUntil<=t.now()&&combat(s,p)){
            t.escapeUntil=t.now()+Relics.cd(p,130);t.hide(60);
            t.pending=true;return 1;
        }
        return hp;
    }
    boolean pending;
    @Override float protect(ServerPlayer p,DamageSource d,float amount){
        if(hero==Hero.JESTER&&hidden>now())return 0;
        if(amount>0&&physical(d)&&linked!=null&&linked.isAlive()&&linkEnd>now()&&!d.is(net.minecraft.world.damagesource.DamageTypes.THORNS)){
            var s=worlds.get(p.level().getServer());
            if(enemy(s,p,linked)&&combat(s,p)){
                linked.hurtServer(p.level(),p.damageSources().thorns(p),amount*.25f);
                return amount*.75f;
            }
        }
        return amount;
    }
    static void move(LivingEntity q,Vec3 v){q.setDeltaMovement(v);q.hurtMarked=true;}
    void pull(){
        var q=linked;var v=player.position().subtract(q.position()).multiply(1,0,1).normalize();
        var velocity=q instanceof ServerPlayer sp?sp.getKnownMovement():q.getDeltaMovement();
        int ticks=TrioRules.fear(!q.onGround(),q.isShiftKeyDown(),q.isSprinting(),velocity.multiply(1,0,1).normalize().dot(v));
        scared=q;stop=ticks==0?q.position():null;
        fear=now()+(ticks==0?20:ticks+6);
        if(stop==null)move(q,v.scale(ticks/48.).add(0,.15,0));
        retreat=now()+6;
    }
    int retreat;
    void control(Session s){
        if(scared!=null&&now()<fear&&enemy(s,player,scared)){
            if(stop!=null){if(scared instanceof ServerPlayer p)hold(p,stop);else{move(scared,Vec3.ZERO);scared.setPos(stop);}}
            else if(now()>=retreat){
                var away=scared.position().subtract(player.position()).multiply(1,0,1).normalize();
                scared.setSprinting(false);move(scared,away.scale(.215).add(0,scared.getDeltaMovement().y,0));
            }
        }else scared=null;
    }
    void candy(){
        int i=player.getRandom().nextInt(5);
        player.level().sendParticles(ParticleTypes.HAPPY_VILLAGER,player.getX(),player.getY()+1,player.getZ(),15,.3,.35,.3,.05);
        if(i==4){haste=now()+600;player.sendSystemMessage(c("Меч • двойная скорость атак на 30 с"),true);}
        else player.addEffect(new MobEffectInstance(i==0?MobEffects.STRENGTH:i==1?MobEffects.SPEED:i==2?MobEffects.JUMP_BOOST:MobEffects.REGENERATION,60,1));
    }
    @Override int cast(Session s,ServerPlayer p,int k){
        if(k<0||k>=skills.length||skills[k].cd()<0||cd(k,now())>0||!combat(s,p)||Duo.stunned(s,p))return 0;
        if(hero==Hero.PUPPET){
            if(k==0){
                var q=ray(s,p,p.getEyePosition(),p.getEyePosition().add(p.getLookAngle().scale(28)),.25);
                if(q==null||q==puppet)return 0;
                if(!Wards.block(q)){linked=q;linkEnd=now()+300;q.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,300,1));}
            }else if(k==1){
                if(linked==null||now()>=linkEnd||!enemy(s,p,linked))return 0;
                pull();
            }else{
                if(!spawn(0,p.position()))return 0;
                if(!spawn(1,p.position())){pets.removeLast().mob.discard();return 0;}
            }
        }else if(hero==Hero.SPIRIT){
            if(k==1||k==2){
                if(souls<5){p.sendSystemMessage(c("Нужно 5 душ"),true);return 0;}
                if(k==1){boosts.add(now()+600);maxHp();p.setHealth(p.getHealth()+5);}
                else {
                    if(!spawn(2,p.position()))return 0;
                    if(!spawn(2,p.position().add(1.25,0,0))){pets.removeLast().mob.discard();return 0;}
                }
                count(-5);
            }else if(k==3){
                if(!s.waves.duel(p))return 0;
                orb=p.getEyePosition();flight=160;
            }else{hide(300);p.addEffect(new MobEffectInstance(MobEffects.SPEED,300,0,false,false));}
        }else if(k==0){if(!spawn(3,p.position()))return 0;}
        else if(k==1)candy();else if(!placeTrap())return 0;
        until[k]=now()+Relics.cd(p,skills[k].cd());s.sync(p,false);return 1;
    }
    boolean spawn(int kind,Vec3 at){
        var w=player.level();
        LivingEntity m=switch(kind){
            case 2->EntityTypes.ZOMBIE.create(w,EntitySpawnReason.COMMAND);
            case 4->EntityTypes.SKELETON.create(w,EntitySpawnReason.COMMAND);
            default->EntityTypes.MANNEQUIN.create(w,EntitySpawnReason.COMMAND);
        };
        if(m==null)return false;
        double fraction=kind==2?.25:kind==4?1./3:kind==3?1:.5;
        float attack=(float)(Traders.damage(player)*fraction);
        if(m instanceof Mannequin copy){
            var skin=(arena.core.mixin.CopySkin)copy;
            skin.arenaProfile(ResolvableProfile.createResolved(player.getGameProfile()));skin.arenaHide(true);
            m.setCustomName(player.getName());m.setCustomNameVisible(true);
            for(var slot:List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET,EquipmentSlot.OFFHAND))
                m.setItemSlot(slot,player.getItemBySlot(slot).copy());
            if(kind==3){
                ItemStack blade=player.getMainHandItem();
                if(!blade.is(net.minecraft.tags.ItemTags.SWORDS))for(int i=0;i<36;i++){
                    var it=player.getInventory().getItem(i);if(it.is(net.minecraft.tags.ItemTags.SWORDS)){blade=it;break;}
                }
                m.setItemSlot(EquipmentSlot.MAINHAND,blade.copy());
            }else{
                var mask=new ItemStack(Items.PAPER);
                mask.set(DataComponents.ITEM_MODEL,Identifier.parse("arenacore:mask_"+kind));
                m.setItemSlot(EquipmentSlot.HEAD,mask);
                m.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(kind==0?Items.STONE_SWORD:Items.BOW));
            }
        }else if(m instanceof Mob mob){mob.setNoAi(true);mob.setPersistenceRequired();mob.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);}
        m.addTag("arena.helper");m.addTag("owner."+player.getUUID());
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(kind==3?1:player.getMaxHealth()*fraction);
        if(kind==3)Shop.mod(m,Attributes.MAX_HEALTH,Identifier.parse("arenacore:copy"),1-m.getMaxHealth());
        m.setHealth(m.getMaxHealth());
        boolean placed=false;
        for(int i=0;i<13;i++){
            var pos=ArenaEffects.floor(player,at.add(i==12?0:1.25*Math.cos(i*.52+kind*3),0,i==12?0:1.25*Math.sin(i*.52+kind*3)));
            if(pos==null)continue;
            m.setPos(pos);
            if(w.noCollision(m)){placed=true;break;}
        }
        if(!placed||!w.addFreshEntity(m))return false;
        pets.add(new Pet(m,attack,kind<2?now()+1000:Integer.MAX_VALUE,kind==1,kind==3));return true;
    }
    LivingEntity closest(Session s,LivingEntity m){
        return player.level().getEntitiesOfClass(LivingEntity.class,m.getBoundingBox().inflate(40),q->q!=puppet&&enemy(s,player,q))
            .stream().min(Comparator.comparingDouble(m::distanceToSqr)).orElse(null);
    }
    void advance(Session s,Pet pet){
        var m=pet.mob;var q=closest(s,m);if(q==null||Duo.stunned(s,m))return;
        Vec3 v=q.position().subtract(m.position());float yaw=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
        m.setYRot(yaw);m.setYHeadRot(yaw);m.yBodyRot=yaw;
        boolean sight=m.hasLineOfSight(q);
        if(m instanceof Mob mob)ArenaEffects.ground(mob);
        if(pet.clonePet&&now()%5==0){
            int hp=(int)Math.ceil(player.getHealth()),max=(int)Math.ceil(player.getMaxHealth());
            int color=hp*4<=max?0xff4747:hp*2<=max?0xffbf43:0x65ed88;
            m.setCustomName(player.getName().copy().append(net.minecraft.network.chat.Component.literal("  ♥ "+hp+"/"+max).withColor(color)));
        }
        if(!sight||v.length()>(pet.bow?13:1.55)){
            var step=v.multiply(1,0,1).normalize().scale(pet.clonePet?.22:.17);
            m.move(MoverType.SELF,step);
            if(m.horizontalCollision&&m.onGround())m.setDeltaMovement(0,.42,0);
        }
        if(!sight||now()%(pet.bow?25:20)!=0)return;
        if(pet.bow){
            var arrow=EntityTypes.ARROW.create(player.level(),EntitySpawnReason.COMMAND);
            if(arrow==null)return;
            arrow.setOwner(m);arrow.setPos(m.getEyePosition());arrow.setNoGravity(true);
            arrow.setDeltaMovement(q.getEyePosition().subtract(m.getEyePosition()).normalize().scale(1.6));
            arrow.addTag("frostshot."+pet.damage);
            if(player.level().addFreshEntity(arrow))arrows.put(arrow,now()+40);
        }else if(v.length()<2.6){
            m.swing(InteractionHand.MAIN_HAND,true);q.hurtServer(player.level(),m.damageSources().mobAttack(m),pet.damage);
        }
    }
    void revenge(Session s,LivingEntity dead,DamageSource d){
        if(!combat(s,player)||hero!=Hero.JESTER||pets.stream().noneMatch(t->t.clonePet&&t.mob==dead))return;
        if(d.getEntity() instanceof LivingEntity q&&enemy(s,player,q)){
            int i=player.getRandom().nextInt(5);
            if(i==4)explode(s,dead.position(),10);
            else q.addEffect(new MobEffectInstance(switch(i){
                case 0->MobEffects.SLOWNESS;case 1->MobEffects.POISON;case 2->MobEffects.WEAKNESS;default->MobEffects.BLINDNESS;
            },600,1));
        }
    }
    void release(){
        if(puppet!=null){puppet.removeTag("arena.puppet");puppet.setTarget(null);puppet=null;}
    }
    void removeThread(){if(thread!=null){thread.discard();thread=null;}}
    void drawThread(){
        if(linked==null){removeThread();return;}
        var origin=player.getEyePosition().add(0,-.4,0);
        var delta=linked.getEyePosition().add(0,-.25,0).subtract(origin);
        float length=(float)delta.length();if(length<.001f){removeThread();return;}
        if(thread==null||!thread.isAlive()){
            thread=EntityTypes.BLOCK_DISPLAY.create(player.level(),EntitySpawnReason.COMMAND);
            if(thread==null)return;
            thread.setNoGravity(true);thread.addTag("arena.construct");
            thread.setPos(origin);
            if(!player.level().addFreshEntity(thread)){thread=null;return;}
        }
        ((arena.core.mixin.BlockDisplayAccess)thread).arenaBlockState((linked instanceof ServerPlayer?Blocks.WOOL.white():Blocks.WOOL.red()).defaultBlockState());
        var rotation=new Quaternionf().rotationTo(0,0,1,(float)(delta.x/length),(float)(delta.y/length),(float)(delta.z/length));
        var model=new Matrix4f().rotation(rotation).scale(.045f,.045f,length).translate(-.5f,-.5f,0f);
        thread.setPos(origin);
        ((arena.core.mixin.DisplayAccess)thread).arenaTransformation(new Transformation(model));
    }
    void strings(Session s){
        if(linked!=null&&(linkEnd<=now()||!enemy(s,player,linked)))linked=null;
        drawThread();
        control(s);
        if(puppet!=null&&!puppet.isAlive()){release();nextMind=now()+200;}
        if(puppet==null&&now()>=nextMind&&now()%5==0){
            var team=s.waves.mobs.get(player.getUUID());
            if(team!=null)puppet=team.stream().filter(m->m.isAlive()&&m!=linked&&!m.entityTags().contains("arena.boss"))
                .min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
            if(puppet!=null)puppet.addTag("arena.puppet");
        }
        if(puppet!=null){
            var target=closest(s,puppet);if(puppet.getTarget()!=target)puppet.setTarget(target);
            if(target!=null&&now()%10==0)puppet.getNavigation().moveTo(target,1.1);
        }
    }
    void spirit(Session s){
        var w=player.level();
        if(orb!=null){
            var end=orb.add(player.getLookAngle().scale(.35));
            var hit=w.clip(new ClipContext(orb,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
            var q=w.getEntitiesOfClass(ServerPlayer.class,new AABB(orb,hit.getLocation()).inflate(.25),u->enemy(s,player,u)).stream().findFirst().orElse(null);
            orb=end;w.sendParticles(ParticleTypes.SOUL,end.x,end.y,end.z,6,.09,.09,.09,.01);
            if(q!=null){if(!Wards.block(q)){confused=q;chaos=200;}orb=null;}
            else if(--flight<=0||hit.getType()!=HitResult.Type.MISS)orb=null;
        }
        if(confused!=null){
            if(chaos<=0||!enemy(s,player,confused))confused=null;
            else if(chaos--%10==0&&!Bots.fake(confused)&&ServerPlayNetworking.canSend(confused,Panel.ID))
                ServerPlayNetworking.send(confused,new Panel("chaos;"+player.getRandom().nextInt(17)));
        }
        if(hidden>now()){
            var touching=new HashSet<UUID>();
            for(var q:w.getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(.08),e->enemy(s,player,e))){
                var id=q.getUUID();touching.add(id);
                if(!inside.contains(id)&&hits.getOrDefault(id,0)<=now()){
                    hits.put(id,now()+20);magic(player,q,TrioRules.blast(1,s.waves.round));
                }
            }
            inside.retainAll(touching);inside.addAll(touching);
        }else inside.clear();
    }
    void tricks(Session s){
        var w=player.level();
        if(pending){pending=false;explode(s,player.position(),15);}
        boolean sword=haste>now()&&player.getMainHandItem().is(net.minecraft.tags.ItemTags.SWORDS);
        if(sword!=player.getAttribute(Attributes.ATTACK_SPEED).hasModifier(FAST))fast(sword);
        for(var trap:List.copyOf(boxes)){
            var at=trap.at;
            var targets=w.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(.48,.38,.48),q->enemy(s,player,q));
            if(targets.isEmpty())continue;
            erase(trap);boxes.remove(trap);var q=targets.getFirst();
            if(player.getRandom().nextBoolean()||!spawn(4,q.position().add(q.getLookAngle().multiply(1,0,1).normalize().scale(1.3))))explode(s,at,5);
        }
    }
    @Override void tick(Session s,ServerPlayer p){
        if(boosts.removeIf(end->end<=now()))maxHp();
        if(!combat(s,p)){clearFight();return;}
        if(hero==Hero.PUPPET)strings(s);else if(hero==Hero.SPIRIT)spirit(s);else tricks(s);
        arrows.entrySet().removeIf(e->{if(e.getValue()>now()&&e.getKey().isAlive())return false;e.getKey().discard();return true;});
        for(var pet:List.copyOf(pets)){
            if(!pet.mob.isAlive()||pet.end<=now()){pet.mob.discard();pets.remove(pet);}
            else if(combat(s,p))advance(s,pet);
        }
    }
    void clearFight(){
        if(hidden>0&&hidden>now()){player.removeEffect(MobEffects.INVISIBILITY);hidden=0;}
        hidden=0;if(haste>0){fast(false);haste=0;}
        pending=false;linked=scared=null;orb=null;confused=null;release();removeThread();
        boxes.forEach(this::erase);boxes.clear();hits.clear();inside.clear();
        pets.forEach(p->p.mob.discard());pets.clear();arrows.keySet().forEach(Entity::discard);arrows.clear();
    }
    @Override void clear(){clearFight();if(!boosts.isEmpty()){boosts.clear();maxHp();}super.clear();}
}
