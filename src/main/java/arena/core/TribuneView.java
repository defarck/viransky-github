package arena.core;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class TribuneView extends Screen {
    static KeyMapping key;
    static String[] data=new String[0];
    static final int GOLD=0xffffc857;
    static final int[] steps={50,100,500,1000};
    int amount;

    TribuneView(){super(Component.literal("Поддержка зрителей"));}

    @Override public boolean isPauseScreen(){return false;}

    static boolean active(){return data.length>=9;}
    static int value(int i){
        try{return Integer.parseInt(data[i]);}catch(Exception e){return 0;}
    }

    static void open(){
        if(!active())return;
        ArenaUI.mc().gui.setScreen(new TribuneView());
    }

    static void receive(String raw){
        data=raw.split(";");
        if(data.length>1&&"1".equals(data[1])){
            ArenaUI.mc().gui.setScreen(new TribuneView());
        }else if(!active()&&ArenaUI.mc().gui.screen() instanceof TribuneView){
            ArenaUI.mc().gui.setScreen(null);
        }
    }

    static String clock(){
        int ticks=Math.max(0,value(5));
        int sec=(ticks+19)/20;
        return sec/60+":"+(sec%60<10?"0":"")+sec%60;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float pt){
        super.extractRenderState(g,mx,my,pt);
        if(!active()){
            ArenaUI.center(g,"Сейчас нет дуэли",width/2,height/2,0xFFFFFFFF);
            return;
        }
        int cx=width/2,top=height/2-80;
        ArenaUI.box(g,cx-150,top,300,160,0xfa101825);
        ArenaUI.center(g,"ТРИБУНА  •  "+clock(),cx,top+9,GOLD);
        ArenaUI.center(g,"Сердца "+value(6)+"   •   Выбрано "+amount,cx,top+25,0xffffffff);
        for(int i=0;i<2;i++){
            var info=data[7+i].split(",");
            if(info.length<9)continue;
            int x=cx-73+i*146;
            ArenaUI.box(g,x-70,top+42,140,78,0xff223749);
            ArenaUI.center(g,info[0],x,top+48,0xffffffff);
            ArenaUI.center(g,info[1],x,top+61,GOLD);
            ArenaUI.center(g,"HP "+info[2]+"/"+info[3]+"  •  +"+info[5]+"/с",x,top+75,0xff90e9cd);
            ArenaUI.center(g,"Урон "+info[4]+"  •  "+info[6]+"/"+info[7],x,top+89,0xffffffff);
            ArenaUI.center(g,"♥ "+info[8],x,top+104,0xffff8999);
        }
        if(value(2)!=0||value(5)<=0){
            ArenaUI.center(g,"Поддержка недоступна",cx,top+135,GOLD);return;
        }
        for(int i=0;i<6;i++)
            ArenaUI.center(g,i<4?"+"+steps[i]:i==4?"Макс":"Сброс",cx-120+i*48,top+127,GOLD);
        ArenaUI.center(g,"Нажми на карточку, чтобы отправить сердца",cx,top+144,0xffaabccc);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean dbl){
        if(!active()||e.button()!=0||value(2)!=0||value(5)<=0)return false;
        double x=e.x()-width/2,y=e.y()-height/2+80;
        if(y>=122&&y<141&&x>=-144&&x<144){
            int i=(int)((x+144)/48);
            amount=i==5?0:i==4?value(6):Math.min(value(6),amount+steps[i]);
            return true;
        }
        var p=ArenaUI.mc().player;
        if(y>=42&&y<120&&Math.abs(x)>=3&&Math.abs(x)<=143&&amount>0&&p!=null){
            p.connection.sendCommand("csc cheer "+value(3)+" "+(x<0?0:1)+" "+amount);
            amount=0;return true;
        }
        return false;
    }
}
