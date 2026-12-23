package arena.core;
import net.minecraft.world.item.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
final class Skills {
    static final String[] names={"Боевой клич","Вспышка","Шаг тени","Бастион","Обновление","Ярость"};
    static final String[] text={"Сила I на 6 секунд","Свечение врагов","Скорость III на 4 с","Защита II на 5 с","Лечение 8 HP","Сила II на 4 с"};
    static final String[] items={"Железный слиток","Аметист","Перо","Щит","Золотое яблоко","Огненный порошок"};
    static final Item[] icons={Items.IRON_INGOT,Items.AMETHYST_SHARD,Items.FEATHER,Items.SHIELD,Items.GOLDEN_APPLE,Items.BLAZE_POWDER};
    static final int[] cd={15,12,10,18,16,18};
    static int resolve(ItemStack stack,int slot,int hero){
        if(stack.isEmpty())return slot==0&&hero>=0?Draft.Hero.values()[hero].skill:-1;
        for(int i=0;i<6;i++)if(stack.is(icons[i]))return i;
        return -1;
    }
    static boolean activate(ServerPlayer p,int i){
        return switch(i){
            case 0->p.addEffect(new MobEffectInstance(MobEffects.STRENGTH,120,0));
            case 1->{
                var enemies=p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,p.getBoundingBox().inflate(12),m->m.isAlive()&&m.distanceToSqr(p)<=144&&m.getType().getCategory()==net.minecraft.world.entity.MobCategory.MONSTER);
                for(var m:enemies)m.addEffect(new MobEffectInstance(MobEffects.GLOWING,120,0));
                yield !enemies.isEmpty();
            }
            case 2->p.addEffect(new MobEffectInstance(MobEffects.SPEED,80,2));
            case 3->p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE,100,1));
            case 4->{if(p.getHealth()>=p.getMaxHealth())yield false;p.heal(8);yield true;}
            case 5->p.addEffect(new MobEffectInstance(MobEffects.STRENGTH,80,1));
            default->false;
        };
    }
}
