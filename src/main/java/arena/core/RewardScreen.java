package arena.core;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import static arena.core.ArenaUI.*;

final class RewardScreen extends Screen {
    final int token;
    final ItemStack[] options=new ItemStack[PrizePlan.SIZE];
    int choice=-1;
    RewardScreen(String[] packet){
        super(Component.literal("Выбор предмета"));
        token=Integer.parseInt(packet[1]);
        for(int i=0;i<PrizePlan.SIZE;i++)options[i]=Prizes.item(mc().player,Integer.parseInt(packet[i+2]));
    }
    public boolean isPauseScreen(){return false;}
    float zoom(){return Math.min(width*.7f/194,height*.56f/168);}
    int slot(int x,int y){
        for(int i=0;i<PrizePlan.SIZE;i++){
            int a=9+45*(i%4),b=40+45*(i/4);
            if(x>=a&&x<a+41&&y>=b&&y<b+44)return i;
        }
        return -1;
    }
    public boolean mouseClicked(MouseButtonEvent e,boolean twice){
        if(e.button()!=0)return false;
        int x=(int)((e.x()-width*.5)/zoom()+97),y=(int)((e.y()-height*.5)/zoom()+84);
        int hit=slot(x,y);
        if(hit>=0)choice=hit;
        if(y>=138&&y<159){
            if(x>=165&&x<185&&!Prizes.reroll(mc().player).isEmpty())mc().player.connection.sendCommand("csc reward "+token+" "+PrizePlan.SIZE);
            if(x>=9&&x<159&&choice>=0){mc().player.connection.sendCommand("csc reward "+token+" "+choice);onClose();}
        }
        return true;
    }
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){
        int x=(int)((mx-width*.5)/zoom()+97),y=(int)((my-height*.5)/zoom()+84),hover=slot(x,y);
        g.fill(0,0,width,height,0x98030609);
        var m=g.pose();m.pushMatrix();m.translate(width*.5f,height*.5f);m.scale(zoom(),zoom());m.translate(-97,-84);
        box(g,0,0,194,168,0xf12e2e30);
        m.pushMatrix();m.translate(9,8);m.scale(1.45f,1.45f);txt(g,"Выбор предмета",0,0,WHITE);m.popMatrix();
        txt(g,"Выбери один из восьми",9,26,0xffcdced1);
        for(int i=0;i<PrizePlan.SIZE;i++){
            int a=9+45*(i%4),b=40+45*(i/4);
            box(g,a,b,41,44,i==choice?0xff2c669f:i==hover?0xff636366:0xff414144);
            Market.icon(g,options[i],a+7,b+8,1.75f);
        }
        box(g,9,138,150,21,choice<0?0xff193357:0xff1e61ac);
        center(g,"Выбрать предмет",84,145,WHITE);
        boolean can=!Prizes.reroll(mc().player).isEmpty();
        box(g,165,138,20,21,can?0xff266dc2:0xff46464a);
        center(g,"↻",175,145,can?WHITE:0xffaaaaaa);
        m.popMatrix();
        if(hover>=0)g.setTooltipForNextFrame(mc().font,options[hover],mx,my);
        else if(x>=165&&x<185&&y>=138&&y<159)g.setTooltipForNextFrame(Component.literal(can?"Реролл • 1 книга":"Нужна книга реролла"),mx,my);
    }
}
