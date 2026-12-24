package arena.core;

import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import static arena.core.ArenaUI.*;

final class TribuneView extends Screen {
    static KeyMapping key;
    static String[] data=new String[0];
    static DuelInventory inventory;
    static long profitAt;
    static int profitGold;
    static final int W=324,H=234,BLUE_BUTTON=0xff215e9d;
    static final int[] steps={50,100,500,1000};
    int amount,selected=-1,viewSide=0;

    TribuneView(){
        super(Component.literal("Ставки"));
        if(active()&&locked()>=0){selected=locked();viewSide=value(2)>=0?1-value(2):selected;}
    }
    @Override public boolean isPauseScreen(){return false;}
    static boolean active(){return data.length>=15;}
    static int value(int i){
        try{return Integer.parseInt(data[i]);}catch(Exception e){return 0;}
    }
    static String[] card(int i){return data[7+i].split(",");}
    static long pool(int i){
        try{return Long.parseLong(data[11+i]);}catch(Exception e){return 0;}
    }
    static String multiplier(int side){return pool(side)>0?String.format(java.util.Locale.ROOT,"×%.2f",(double)(pool(0)+pool(1))/pool(side)):"—";}
    static int locked(){return value(2)>=0?value(2):value(10)>0?value(9):-1;}
    int available(){return Math.max(0,value(6));}
    boolean canSend(){return active()&&value(2)<0&&value(5)>0&&value(13)==1;}
    float scale(){return Math.min(width*.94f/W,height*.94f/H);}
    float ox(){return (width-W*scale())/2;}
    float oy(){return (height-H*scale())/2;}

    static void receive(String raw){
        int prev=value(3);data=raw.split(";",-1);
        if(!active())inventory=null;
        if(data.length>1&&"1".equals(data[1]))ArenaUI.mc().gui.setScreen(new TribuneView());
        else if(!active()&&ArenaUI.mc().gui.screen() instanceof TribuneView){inventory=null;ArenaUI.mc().gui.setScreen(null);}
        else if(prev!=value(3)&&ArenaUI.mc().gui.screen() instanceof TribuneView view){
            view.amount=0;view.selected=locked();view.viewSide=value(2)>=0?1-value(2):Math.max(0,view.selected);
        }
    }
    static String clock(){
        int sec=(Math.max(0,value(5))+19)/20;
        return sec/60+":"+(sec%60<10?"0":"")+sec%60;
    }
    static void frame(GuiGraphicsExtractor g,int x,int y,int w,int h,int fill,int edge){
        g.fill(x,y,x+w,y+h,edge);
        g.fill(x+1,y+1,x+w-1,y+h-1,fill);
        g.fill(x+2,y+2,x+w-2,y+3,0x40ffffff);
    }
    static void button(GuiGraphicsExtractor g,String t,int x,int y,int w,int h,boolean on,int mx,int my,int color){
        boolean hover=mx>=x&&mx<x+w&&my>=y&&my<y+h;
        frame(g,x,y,w,h,on?(hover?0xff327cc5:color):0xff3a4855,on?0xff65a8e0:0xff59616a);
        center(g,ArenaUI.fit(t,w-4),x+w/2,y+(h-8)/2,on?WHITE:0xffa5a8ae);
    }
    static ItemStack slot(GuiGraphicsExtractor g,List<ItemStack> items,int index,int x,int y,boolean stash,int mx,int my){
        boolean hover=mx>=x&&mx<x+18&&my>=y&&my<y+18;
        frame(g,x,y,18,18,stash?(hover?0xdd285c91:0xb326486a):(hover?0xbb676767:0x992f3031),stash?0xff5188bf:0xff5d5e60);
        if(index>=items.size())return ItemStack.EMPTY;
        ItemStack t=items.get(index);
        if(!t.isEmpty()){g.item(t,x+1,y+1);g.itemDecorations(mc().font,t,x+1,y+1);}
        return hover?t:ItemStack.EMPTY;
    }
    static void side(GuiGraphicsExtractor g,int i,int x,int selected,int viewing,int mx,int my){
        String[] info=card(i);boolean picked=selected==i;
        frame(g,x,42,60,127,picked?0xbb766a12:0xaa36383a,picked?0xffd6c82f:0xff777c82);
        frame(g,x+16,48,28,28,picked?0xffe4d446:0xff45494d,picked?0xffffed58:0xff777c82);
        var player=mc().player;
        var pi=player==null?null:player.connection.getPlayerInfo(info[0]);
        if(pi!=null)PlayerFaceExtractor.extractRenderState(g,pi.getSkin(),x+18,50,24);
        else g.item(new ItemStack(Items.PLAYER_HEAD),x+22,54);
        center(g,ArenaUI.fit(info[0],54),x+30,82,WHITE);
        center(g,ArenaUI.fit(info[1],54),x+30,94,GOLD);
        center(g,"HP "+info[2]+"/"+info[3],x+30,106,GREEN);
        center(g,"П "+info[6]+" / ПР "+info[7],x+30,118,WHITE);
        center(g,value(2)>=0?"—":ArenaUI.fit("Банк "+pool(i),55),x+30,130,GOLD);
        if(value(2)<0&&pool(i)>0)center(g,fit(multiplier(i),55),x+30,139,GOLD);
        String t=value(2)>=0?"Осмотр":picked?"Выбрано":locked()>=0?"Осмотр":"Выбрать";
        button(g,t,x+4,148,52,16,true,mx,my,picked?0xff9b690d:0xffd17a19);
        if(viewing==i)g.fill(x+4,166,x+56,167,0xff78b7ff);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float pt){
        super.extractRenderState(g,mx,my,pt);
        g.fill(0,0,width,height,0x84000000);
        if(!active()){
            center(g,"Сейчас нет дуэли",width/2,height/2,WHITE);return;
        }
        if(locked()>=0)selected=locked();
        amount=Math.min(amount,available());
        int x=(int)((mx-ox())/scale()),y=(int)((my-oy())/scale());
        var pose=g.pose();pose.pushMatrix();pose.translate(ox(),oy());pose.scale(scale(),scale());
        center(g,"СТАВКИ",W/2,3,WHITE);
        center(g,"Арена №"+value(4)+"  •  Волна "+value(14)+"  •  "+clock(),W/2,21,GREEN);
        side(g,0,4,selected,viewSide,x,y);side(g,1,260,selected,viewSide,x,y);

        frame(g,69,42,186,130,0xa52c2d2e,0xff777c82);
        center(g,"Стэш",94,45,0xff78b7ff);
        center(g,"Инвентарь: "+ArenaUI.fit(card(viewSide)[0],90),180,45,WHITE);
        List<ItemStack> items=inventory==null||inventory.sequence()!=value(3)?List.of():viewSide==0?inventory.left():inventory.right();
        ItemStack hovered=ItemStack.EMPTY;
        for(int i=0;i<4;i++){
            ItemStack t=slot(g,items,41+i,75+(i%2)*19,57+(i/2)*19,true,x,y);
            if(!t.isEmpty())hovered=t;
        }
        for(int i=0;i<4;i++){
            var t=slot(g,items,39-i,132+i*19,57,false,x,y);
            if(!t.isEmpty())hovered=t;
        }
        var off=slot(g,items,40,227,57,true,x,y);if(!off.isEmpty())hovered=off;
        for(int i=0;i<36;i++){
            int column=i%9,row=i/9;
            var t=slot(g,items,i<27?9+i:i-27,75+column*19,99+row*18,false,x,y);
            if(!t.isEmpty())hovered=t;
        }
        // The last row is the hotbar; all 45 slots are copies, never a container menu.
        frame(g,69,173,186,36,0xd76e481a,0xffc08234);
        center(g,value(2)>=0?"Автоставка: "+value(10):canSend()?"Ваша ставка: "+value(10)+"   +"+amount:"Ставки закрыты • "+value(10),162,177,GOLD);
        for(int i=0;i<4;i++)button(g,"+"+steps[i],73+i*34,189,31,16,canSend(),x,y,BLUE_BUTTON);
        button(g,available()+"",212,189,39,16,canSend(),x,y,BLUE_BUTTON);
        frame(g,69,211,186,20,0xb5353537,0xff64676a);
        button(g,"Сделать ставку",73,213,106,16,canSend()&&selected>=0&&amount>0,x,y,BLUE_BUTTON);
        button(g,"Сброс",200,213,51,16,canSend(),x,y,BLUE_BUTTON);
        int hoverSide=x>=4&&x<64&&y>=48&&y<76?0:x>=260&&x<320&&y>=48&&y<76?1:-1;
        if(hoverSide>=0){
            String[] info=card(hoverSide);
            int bx=hoverSide==0?34:136,by=75;
            frame(g,bx,by,152,54,0xff424448,0xff888b8e);
            txt(g,fit(info[0]+" ["+info[1]+"]",142),bx+5,by+4,GREEN);
            txt(g,"Побед: "+info[6]+"  Поражений: "+info[7],bx+5,by+15,WHITE);
            txt(g,"Заработано: "+info[8],bx+5,by+26,GOLD);
            txt(g,"HP "+info[2]+"  Урон "+info[4]+"  Реген "+info[5],bx+5,by+37,WHITE);
        }
        pose.popMatrix();
        if(!hovered.isEmpty())g.setTooltipForNextFrame(mc().font,hovered,mx,my);
    }

    static void profit(String raw){
        try{profitGold=Integer.parseInt(raw.substring("betProfit;".length()));profitAt=System.nanoTime();}
        catch(NumberFormatException ignored){}
    }
    static void clear(){
        data=new String[0];inventory=null;profitAt=0;
    }
    static void hud(GuiGraphicsExtractor g){
        if(mc().player==null||!ArenaUI.roster())return;
        if(profitAt!=0){
            double t=(System.nanoTime()-profitAt)/1_000_000_000.0;
            if(t<3.5){
                float scale=(float)Math.min(1.25,Math.max(.8,g.guiWidth()/360.0));
                var pose=g.pose();pose.pushMatrix();pose.translate(g.guiWidth()/2f,g.guiHeight()*.72f-(float)Math.min(t,1)*18);
                pose.scale(scale,scale);
                int alpha=(int)(255*Math.clamp((3.5-t)*2,0,1));
                center(g,"Прибыль ставки +"+profitGold,0,0,(alpha<<24)|(GOLD&0xFFFFFF));
                pose.popMatrix();
            }else profitAt=0;
        }
        if(!active()||mc().gui.screen() instanceof TribuneView)return;
        float scale=Math.min(1f,(g.guiWidth()-8f)/384);
        var pose=g.pose();pose.pushMatrix();pose.translate(g.guiWidth()/2f,44);pose.scale(scale,scale);
        center(g,"Дуэль",0,0,WHITE);
        center(g,(value(17)==1?"Бой • ":"До боя • ")+clock(),0,11,WHITE);
        String label=(value(2)>=0?"Осмотр":"Ставки")+" ["+(key==null?"U":key.getTranslatedKeyMessage().getString())+"]";
        button(g,label,-48,24,96,16,true,-999,-999,BLUE_BUTTON);
        for(int side=0;side<2;side++){
            String[] info=card(side);
            int x=side==0?-118:58;
            frame(g,x,0,60,42,0x9b20232a,0x95697481);
            var pi=mc().player.connection.getPlayerInfo(info[0]);
            if(pi!=null)PlayerFaceExtractor.extractRenderState(g,pi.getSkin(),x+22,3,16);
            center(g,fit(info[0],56),x+30,21,WHITE);
            double hp=Double.parseDouble(info[2]),max=Double.parseDouble(info[3]);
            meter(g,x+3,31,54,9,hp/Math.max(1,max),0xff24c85b);
            center(g,fit(info[2]+"/"+info[3],52),x+30,31,WHITE);
            if(value(2)>=0)continue;
            center(g,multiplier(side),x+30,43,GOLD);
            if(data.length<=15+side||data[15+side].isEmpty())continue;
            int row=0;
            for(String entry:data[15+side].split(",")){
                int colon=entry.lastIndexOf(':');if(colon<0)continue;
                String name=entry.substring(0,colon),stake=entry.substring(colon+1);
                int y=54+row++*11,left=side==0?-185:64,right=side==0?-64:185;
                int stakeWidth=mc().font.width(stake);
                txt(g,fit(name,right-left-stakeWidth-5),left,y,WHITE);
                txt(g,stake,right-stakeWidth,y,GOLD);
            }
        }
        pose.popMatrix();
    }

    @Override public boolean mouseClicked(MouseButtonEvent e,boolean dbl){
        if(!active()||e.button()!=0)return false;
        double x=(e.x()-ox())/scale(),y=(e.y()-oy())/scale();
        int side=x>=4&&x<64&&y>=42&&y<169?0:x>=260&&x<320&&y>=42&&y<169?1:-1;
        if(side>=0){
            viewSide=side;
            if(y>=148&&y<164&&canSend()&&(locked()<0||locked()==side))selected=side;
            return true;
        }
        if(!canSend())return false;
        if(y>=189&&y<205){
            for(int i=0;i<4;i++)if(x>=73+i*34&&x<104+i*34){
                amount=(int)Math.min(available(),(long)amount+steps[i]);return true;
            }
            if(x>=212&&x<251){amount=available();return true;}
        }
        if(y>=213&&y<229&&x>=200&&x<251){amount=0;return true;}
        if(y>=213&&y<229&&x>=73&&x<179&&selected>=0&&amount>0&&mc().player!=null){
            mc().player.connection.sendCommand("csc bet "+value(3)+" "+selected+" "+amount);
            amount=0;return true;
        }
        return false;
    }
}
