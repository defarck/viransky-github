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
    boolean betting=true;

    TribuneView(){super(Component.literal("Трибуна дуэли"));}

    @Override public boolean isPauseScreen(){return false;}

    static boolean active(){return data.length>=9;}
    static int value(int i){
        try{return Integer.parseInt(data[i]);}catch(Exception e){return 0;}
    }
    static long pool(int side){
        try{return Long.parseLong(data[12+side]);}catch(Exception e){return 0;}
    }

    static void open(){
        if(!active())return;
        ArenaUI.mc().gui.setScreen(new TribuneView());
    }

    static void receive(String raw){
        int previous=value(3);
        data=raw.split(";");
        if(data.length>1&&"1".equals(data[1])){
            ArenaUI.mc().gui.setScreen(new TribuneView());
        }else if(!active()&&ArenaUI.mc().gui.screen() instanceof TribuneView){
            ArenaUI.mc().gui.setScreen(null);
        }else if(previous!=value(3)&&ArenaUI.mc().gui.screen() instanceof TribuneView view){
            view.amount=0;
        }
    }

    static String clock(){
        int ticks=Math.max(0,value(5));
        int sec=(ticks+19)/20;
        return sec/60+":"+(sec%60<10?"0":"")+sec%60;
    }
    int available(){return Math.max(0,value(betting?9:6));}
    boolean canSend(){return value(2)==0&&value(5)>0&&(!betting||value(14)==1);}

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float pt){
        super.extractRenderState(g,mx,my,pt);
        if(!active()){
            ArenaUI.center(g,"Сейчас нет дуэли",width/2,height/2,0xFFFFFFFF);
            return;
        }
        int cx=width/2,top=height/2-90;
        amount=Math.min(amount,available());
        ArenaUI.box(g,cx-150,top,300,180,0xfa101825);
        ArenaUI.center(g,"ТРИБУНА  •  "+clock(),cx,top+8,GOLD);
        ArenaUI.box(g,cx-145,top+20,143,16,betting?0xff57452a:0xff223749);
        ArenaUI.box(g,cx+2,top+20,143,16,!betting?0xff57452a:0xff223749);
        ArenaUI.center(g,"Ставки",cx-73,top+23,betting?GOLD:0xffffffff);
        ArenaUI.center(g,"Сердца",cx+73,top+23,!betting?GOLD:0xffffffff);
        ArenaUI.center(g,betting?"Золото "+available()+" • Ставка "+value(11)+" • Выбрано "+amount:
            "Сердца "+available()+" • Выбрано "+amount,cx,top+42,0xffffffff);
        for(int i=0;i<2;i++){
            var info=data[7+i].split(",");
            if(info.length<9)continue;
            int x=cx-73+i*146;
            boolean chosen=betting&&value(11)>0&&value(10)==i;
            ArenaUI.box(g,x-70,top+57,140,78,chosen?0xff57452a:0xff223749);
            ArenaUI.center(g,info[0]+(chosen?" ✓":""),x,top+62,0xffffffff);
            ArenaUI.center(g,info[1],x,top+75,GOLD);
            ArenaUI.center(g,"HP "+info[2]+"/"+info[3]+"  •  +"+info[5]+"/с",x,top+88,0xff90e9cd);
            ArenaUI.center(g,"Урон "+info[4]+"  •  "+info[6]+"/"+info[7],x,top+101,0xffffffff);
            ArenaUI.center(g,betting?"Банк "+pool(i):"♥ "+info[8],x,top+117,betting?GOLD:0xffff8999);
        }
        if(!canSend()){
            ArenaUI.center(g,betting?"Ставки закрыты":"Поддержка недоступна",cx,top+151,GOLD);return;
        }
        for(int i=0;i<6;i++)
            ArenaUI.center(g,i<4?"+"+steps[i]:i==4?"Макс":"Сброс",cx-120+i*48,top+144,GOLD);
        ArenaUI.center(g,betting?"Нажми на участника • без встречных ставок ×1.5":"Нажми на карточку, чтобы отправить сердца",cx,top+163,0xffaabccc);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean dbl){
        if(!active()||e.button()!=0)return false;
        double x=e.x()-width/2,y=e.y()-height/2+90;
        if(y>=20&&y<36&&x>=-145&&x<=145){
            boolean mode=x<0;
            if(betting!=mode){betting=mode;amount=0;}
            return true;
        }
        if(!canSend())return false;
        if(y>=139&&y<158&&x>=-144&&x<144){
            int i=(int)((x+144)/48);
            amount=i==5?0:i==4?available():(int)Math.min(available(),(long)amount+steps[i]);
            return true;
        }
        var p=ArenaUI.mc().player;
        if(y>=57&&y<135&&Math.abs(x)>=3&&Math.abs(x)<=143&&amount>0&&p!=null){
            int side=x<0?0:1;
            if(betting&&value(11)>0&&value(10)!=side)return true;
            p.connection.sendCommand("csc "+(betting?"bet":"cheer")+" "+value(3)+" "+side+" "+amount);
            amount=0;return true;
        }
        return false;
    }
}
