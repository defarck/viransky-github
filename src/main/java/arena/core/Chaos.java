package arena.core;
import net.minecraft.client.KeyMapping;
import arena.core.mixin.ActionClick;
import static arena.core.ArenaUI.*;
final class Chaos {
    static KeyMapping held;static int left;
    static void release(){if(held!=null)held.setDown(false);held=null;}
    static void tick(){if(held!=null&&(--left<=0||mc().gui.screen()!=null||mc().player==null))release();}
    static void action(int n){
        release();
        if(n<0||n>=17||mc().player==null||mc().gui.screen()!=null||state.length==0||!state[0].equals("RUNNING"))return;
        var o=mc().options;
        var key=switch(n){
            case 0->o.keyLeft;case 1->o.keyDown;case 2->o.keyRight;case 3->o.keyUp;
            case 4->o.keyJump;case 5->o.keyShift;case 6->o.keyUse;case 7->o.keyAttack;
            default->o.keyHotbarSlots[n-8];
        };
        if(n>=6){var action=(ActionClick)key;action.arenaClicks(action.arenaClicks()+1);}
        else if(!key.isDown()){held=key;left=10;key.setDown(true);}
    }
}
