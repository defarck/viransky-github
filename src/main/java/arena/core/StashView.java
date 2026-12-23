package arena.core;

import arena.core.mixin.SlotOrigin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.item.ItemStack;
import static arena.core.ArenaUI.*;

final class StashView {
    static final int OPEN=163,REVISION=164,FIRST=165;
    static boolean visible(){
        return state.length>=34&&(state[0].equals("PREPARE")||state[0].equals("RUNNING"))&&mc().player!=null;
    }
    static int x(Screen screen){return Math.min(((SlotOrigin)screen).arenaLeft()+179,screen.width-37);}
    static int y(Screen screen){return ((SlotOrigin)screen).arenaTop()+22;}
    static int cell(Screen screen,double mx,double my){
        double dx=mx-x(screen)-7,dy=my-y(screen)-17;
        return dx>=0&&dx<22&&dy>=0&&dy<96&&dy%24<22?(int)dy/24:-1;
    }
    static boolean allow(Screen screen,MouseButtonEvent e){
        if(!visible()||e.x()<x(screen)||e.x()>=x(screen)+36||e.y()<y(screen)||e.y()>=y(screen)+129)return true;
        int i=cell(screen,e.x(),e.y());
        if(i>=0&&e.button()==0&&Market.status(OPEN)==1)
            mc().player.connection.sendCommand("csc stash "+i+" "+Market.status(REVISION));
        return false;
    }
    static void draw(Screen screen,GuiGraphicsExtractor g,int mx,int my){
        if(!visible())return;
        int x=x(screen),y=y(screen),hover=cell(screen,mx,my),occupied=0;
        boolean open=Market.status(OPEN)==1,holding=!mc().player.inventoryMenu.getCarried().isEmpty();
        int accent=open?0xff74e1c5:0xffaab7c4;
        box(g,x,y,36,129,0xfa101825);
        g.fill(x+1,y+1,x+35,y+2,accent);
        center(g,"СТЭШ",x+18,y+5,accent);
        String name="";
        for(int i=0;i<4;i++){
            int top=y+17+i*24,code=Market.status(FIRST+i),k=code/10-1,level=code%10;
            boolean hot=hover==i;
            box(g,x+7,top,22,22,hot&&open?0xff377469:0xff34455a);
            g.fill(x+8,top+1,x+28,top+21,hot&&open?0xff1c3e42:0xff0a101b);
            if(code>0){
                occupied++;
                ItemStack t=k>=100?Books.create(k-100):Shop.icon(k);
                g.item(t,x+10,top+3);
                if(hot)name=k>=100?t.getHoverName().getString():Shop.title(k,level-1)+((k==19||k==23)?level==2?" II":" I":"");
            }else center(g,"+",x+18,top+7,hot&&open?accent:0xff687c94);
            if(!open)g.fill(x+8,top+1,x+28,top+21,0x8209111c);
        }
        center(g,open?occupied+"/4":"БОЙ",x+18,y+115,accent);
        if(hover<0)return;
        String hint=!open?"Доступно в лобби":holding?(name.isEmpty()?"ЛКМ • Убрать в стэш":"ЛКМ • Обменять"):name.isEmpty()?"Возьми покупку на курсор":"ЛКМ • Вернуть в инвентарь";
        if(name.isEmpty())name="Ячейка "+(hover+1);
        int width=Math.max(mc().font.width(name),mc().font.width(hint))+12;
        int left=Math.max(1,x-width-4),top=y+13+24*hover;
        box(g,left,top,width,30,0xfc101827);
        txt(g,name,left+6,top+5,WHITE);txt(g,hint,left+6,top+16,accent);
    }
}
