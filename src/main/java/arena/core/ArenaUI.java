package arena.core;
import static net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.*;
import net.minecraft.world.item.ItemStack;
import arena.core.mixin.SlotOrigin;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.*;
import static arena.core.Draft.Hero;

public class ArenaUI implements ClientModInitializer{
    static final KeyMapping[] keys=new KeyMapping[9];
    static final int GOLD=0xffffd34f,WHITE=0xfff3f7fa,BLUE=0xff64cfff,DARK=0xe5111927,GREEN=0xff6af0af;
    static String[] state={};
    static boolean checkedKeys;

    static Minecraft mc(){return Minecraft.getInstance();}
    static int n(int i){return Integer.parseInt(state[i]);}
    static boolean draft(){return state.length>0&&(state[0].equals("BAN")||state[0].equals("PICK"));}
    static String key(int i){
        String k=keys[i].getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
        return k.length()>2?k.substring(0,2):k;
    }
    static void txt(GuiGraphicsExtractor g,String s,int x,int y,int color){g.text(mc().font,TrioInfo.paint(s),x,y,color,true);}
    static void center(GuiGraphicsExtractor g,String s,int x,int y,int c){txt(g,s,x-mc().font.width(s)/2,y,c);}
    static String fit(String s,int w){return mc().font.plainSubstrByWidth(s,w);}
    static final String[] portraits={
        "...44...../..4444..../.222222.../23333332../22322322../11122111../15211251../12333321../12211221../.122221...",
        ".....3..../....32..../...3322.../..322422../.32222222./3333333333/..151151../..133331../...3333.../....33....",
        "....22..../...3222.../..322222../.32211222./.22111112./.21511512./.22144122./..222222../..122221../.22111122.",
        "....44..../3..3443..3/33.2442.33/.33344333./..234432../..111111../..151151../..232232../..324423../...3443...",
        ".4......4./.24....42./..222222../.22333322./.23333332./.23133132./.23533532./..331133../..213312../.22111122.",
        "3...44...3/33.4444.33/.32244223./.23333332./..211112../..151151../..144441../..412214../...4444.../....44...."};
    static final int[] tones={0xff7389a4,0xff2455cc,0xff583392,0xffbb8431,0xff633cb9,0xff9d2c26};
    static void face(GuiGraphicsExtractor g,int i,int x,int y){
        int[] colors={0,0xff111320,tones[i],0xffd5e1f4,i==5?0xffff6434:GOLD,i==4?GREEN:BLUE};
        String data=portraits[i];
        for(int row=0;row<10;row++)for(int col=0;col<10;col++){
            char k=data.charAt(row*11+col);
            if(k!='.')g.fill(x+2*col,y+2*row,x+2*col+2,y+2*row+2,colors[k-'0']);
        }
    }
    static void panel(GuiGraphicsExtractor g,int x,int y,int w,int h,int edge){
        g.fill(x,y,x+w,y+h,DARK);g.fill(x,y,x+2,y+h,edge);
    }
    static void meter(GuiGraphicsExtractor g,int x,int y,int w,int h,double f,int color){
        g.fill(x,y,x+w,y+h,0xee141728);int d=(int)(w*Math.clamp(f,0,1));if(d>0)g.fill(x,y,x+d,y+h,color);
    }
    public void onInitializeClient(){
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((p,w,hand)->{
            if(w.isClientSide()&&state.length>=33&&n(11)==1&&n(29)!=2&&p.getItemInHand(hand).has(net.minecraft.core.component.DataComponents.CONSUMABLE))return net.minecraft.world.InteractionResult.FAIL;
            if(w.isClientSide()&&state.length>=33&&n(11)==1&&p.getItemInHand(hand).getItem() instanceof net.minecraft.world.item.ThrowablePotionItem){
                p.sendSystemMessage(Component.literal("Бросать зелья можно только в бою"));
                return net.minecraft.world.InteractionResult.FAIL;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        var category=KeyMapping.Category.register(Identifier.fromNamespaceAndPath("arenacore","arena"));
        int[] defaults={82,71,86,67,66,78,75,74,72};
        for(int i=0;i<9;i++)keys[i]=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.arenacore.slot"+i,defaults[i],category));
        TribuneView.key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.arenacore.tribune",85,category));
        ClientPlayNetworking.registerGlobalReceiver(DuelInventory.ID,(packet,context)->TribuneView.inventory=packet);
        ClientPlayNetworking.registerGlobalReceiver(Panel.ID,(packet,context)->{
            if(packet.data().startsWith("chaos;")){Chaos.action(Integer.parseInt(packet.data().substring(6)));return;}
            if(packet.data().startsWith("betProfit;")){TribuneView.profit(packet.data());return;}
            if(packet.data().startsWith("fans;")){TribuneView.receive(packet.data());return;}
            if(packet.data().isEmpty())TribuneView.receive("fans;0");
            if(packet.data().startsWith("reward;")){if(mc().player!=null)mc().gui.setScreen(new RewardScreen(packet.data().split(";")));return;}
            if(packet.data().equals("rewardEnd")||packet.data().isEmpty()){if(mc().gui.screen() instanceof RewardScreen)mc().gui.setScreen(null);if(!packet.data().isEmpty())return;}
            if(packet.data().startsWith("trade;")){
                String[] fields=packet.data().split(";");
                mc().gui.setScreen(new Market(Integer.parseInt(fields[1]),Integer.parseInt(fields[2])));return;
            }
            String old=state.length==0?"":state[0];
            state=packet.data().isEmpty()?new String[0]:packet.data().split(";");

            if(draft()&&(Boolean.parseBoolean(state[9])||!old.equals(state[0])))mc().gui.setScreen(new Cards());
            else if(!draft()&&mc().gui.screen() instanceof Cards)mc().gui.setScreen(null);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{state=new String[0];TribuneView.clear();});
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            if(!checkedKeys){
                checkedKeys=true;
                if(keys[7].isDefault()&&TribuneView.key.same(keys[7])){
                    TribuneView.key.setKey(TribuneView.key.getDefaultKey());KeyMapping.resetMapping();
                }
            }
            Chaos.tick();while(TribuneView.key.consumeClick())if(client.player!=null&&client.gui.screen()==null&&roster()&&TribuneView.active())client.gui.setScreen(new TribuneView());
            for(int i=0;i<9;i++)while(keys[i].consumeClick()){
                if(client.player!=null&&client.gui.screen()==null&&state.length>0&&state[0].equals("RUNNING"))
                    client.player.connection.sendCommand("csc slot "+i);
            }
        });
        ScreenEvents.AFTER_INIT.register((client,screen,w,h)->{
            if(screen instanceof InventoryScreen)net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(screen).register((sc,event)->{
                if(state.length>=33&&state[0].equals("RUNNING")&&client.player!=null)
                    for(int i=0;i<9;i++)if(keys[i].matches(event)){client.player.connection.sendCommand("csc slot "+i);return false;}
                return true;
            });
            if(screen instanceof InventoryScreen)net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register(StashView::allow);
            if(screen instanceof InventoryScreen)ScreenEvents.afterExtract(screen).register((sc,g,mx,my,dt)->{
                if(state.length<33)return;
                SlotOrigin a=(SlotOrigin)sc;
                // afterExtract draws above vanilla tooltips. Leave the tooltip clear.
                var hovered=a.arenaHoveredSlot();
                if(hovered!=null&&hovered.hasItem()&&mc().player!=null
                        &&mc().player.inventoryMenu.getCarried().isEmpty())return;
                StashView.draw(sc,g,mx,my);
                for(int i=0;i<9;i++){
                    int x=a.arenaLeft()+8+i*18,y=a.arenaTop()+73;
                    g.fill(x,y,x+16,y+10,0xf0121b26);center(g,fit(key(i),15),x+8,y+1,GOLD);
                }
            });
        });
        for(var layer:List.of(HOTBAR,ARMOR_BAR,HEALTH_BAR,FOOD_BAR,INFO_BAR,EXPERIENCE_LEVEL,HELD_ITEM_TOOLTIP,MOUNT_HEALTH))
            HudElementRegistry.replaceElement(layer,original->(g,dt)->{
                if(state.length<33||n(6)<0||draft())original.extractRenderState(g,dt);
            });
        HudElementRegistry.replaceElement(PLAYER_LIST,original->(g,dt)->{
            if(!roster())original.extractRenderState(g,dt);
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("arenacore","hud"),(g,dt)->{hud(g);TribuneView.hud(g);table(g);});
    }
    public static boolean participant(String name){
        if(!roster())return false;
        for(int i=33;i<Math.min(state.length,33+n(3));i++)if(state[i].equals(name))return true;
        return false;
    }
    public static int fx(String name){
        if(roster())for(int i=33+n(3);i<state.length;i++)if(state[i].startsWith(name+",")){
            var parts=state[i].split(",");return parts.length>4?Integer.parseInt(parts[4]):0;
        }
        return 0;
    }
    static boolean roster(){
        return state.length>=33&&(state[0].equals("RUNNING")||state[0].equals("PREPARE"));
    }
    static void table(GuiGraphicsExtractor g){
        if(!roster()||!mc().options.keyPlayerList.isDown()||mc().player==null)return;
        List<String[]> rows=new ArrayList<>();
        for(int i=33+n(3);i<state.length;i++){
            var fields=state[i].split(",");
            if(fields.length>=4)rows.add(fields);
        }
        rows.sort(Comparator.comparingLong((String[] r)->Long.parseLong(r[3])).reversed());
        float scale=Math.min(g.guiWidth()*.72f/320,Math.min(g.guiWidth()*.47f/320+0.12f,(g.guiHeight()-36f)/(17*Math.max(1,rows.size())+8)));
        scale=Math.max(.5f,scale);
        var pose=g.pose();pose.pushMatrix();pose.translate(g.guiWidth()/2f,5);pose.scale(scale,scale);pose.translate(-160,0);
        int[] colors={0x81222927,0x915b3e13,0x88635d16,0x87545559,0x852c4516,0x85392168,0x874c2c5c,0x86162123,0x86145359,0x89385935,0x83172d64};
        int y=0;
        for(int j=0;j<rows.size();j++){
            var row=rows.get(j);
            int color=colors[j%colors.length];
            g.fill(1,y,319,y+15,0x40ffffff);
            g.fill(0,y+1,320,y+14,color);
            var info=mc().player.connection.getPlayerInfo(row[0]);
            if(info!=null)net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g,info.getSkin(),2,y+1,13);
            int ink=row[0].equals(mc().player.getName().getString())?0xff68faff:WHITE;
            txt(g,row[0],20,y+4,ink);
            txt(g,"["+row[1]+"]",24+mc().font.width(row[0]),y+4,0xffff6569);
            int right=311-mc().font.width(row[3]);
            txt(g,row[3],right,y+4,GOLD);
            int lives=Integer.parseInt(row[2]);
            for(int i=0;i<lives;i++){
                int x=right-12-i*8;
                txt(g,"♥",x,y+5,0xff420812);txt(g,"♥",x,y+4,0xffff2537);
                g.fill(x+1,y+5,x+2,y+7,0xffffbbbb);
            }
            y+=17;
        }
        pose.popMatrix();
    }
    static void hud(GuiGraphicsExtractor g){
        var p=mc().player;if(p==null||state.length==0||mc().gui.screen() instanceof Cards)return;
        int width=g.guiWidth(),height=g.guiHeight();
        String phase=switch(state[0]){
            case "WAITING"->"Ожидание игроков";
            case "COUNTDOWN"->"Начало игры";
            case "BAN"->"Бан героев";
            case "PICK"->"Выбор героя";
            case "PREPARE"->"Подготовка";
            default->"Арена";
        };
        if(state.length<33)return;
        if(state[0].equals("PREPARE")||state[0].equals("RUNNING")){
            int x=width/2;
            box(g,x-110,7,220,17,0xbc060911);
            boolean duel=state[26].startsWith("Дуэль");
            boolean rage=Boolean.parseBoolean(state[31])&&n(28)==30;
            meter(g,x-109,8,218,15,(double)n(27)/Math.max(1,n(28)),rage?0xffbd243c:0xff164583);
            center(g,"Раунд "+state[25]+" • "+state[26],x,12,WHITE);
            box(g,x-98,26,196,14,0xb0070911);
            center(g,state[3]+" игр.    "+Balance.clock(n(30))+"    "+(duel?"1 на 1":state[29]+" моб."),x,29,WHITE);
        }else{
            center(g,phase+"  "+(n(2)>0?String.format("%02d:%02d",n(1)/60,n(1)%60):state[3]+"/"+state[4]),130,13,WHITE);
            meter(g,30,25,200,5,n(2)>0?(double)n(1)/n(2):(double)n(3)/n(4),0xff328ced);
        }
        if(n(6)<0||draft())return;
        if(n(6)==Hero.ITACHI.ordinal()){
            int x=width-18,y=height/2-36;
            box(g,x,y,12,74,0xda180d1c);
            if(n(15)>0)g.fill(x+2,y+73-12*n(15),x+10,y+73,0xffea2548);
            for(int k=1;k<3;k++)g.fill(x,y+1+24*k,x+12,y+2+24*k,WHITE);
            center(g,""+n(15)/2f,x+5,y-11,WHITE);
        }
        float scale=Math.min(1f,width/655f);
        var pose=g.pose();pose.pushMatrix();pose.translate(0,height);pose.scale(scale,scale);
        int x=((int)(width/scale)-323)/2,y=-57;
        box(g,x,y,54,56,0xd9162031);
        portrait(g,n(6),x+2,y+2,2.5f);
        x+=56;
        box(g,x,y,206,15,0xbb280e1a);
        meter(g,x+1,y+1,204,13,p.getHealth()/p.getMaxHealth(),0xffce1031);
        center(g,"♥  "+(int)Math.ceil(p.getHealth())+" / "+Math.round(p.getMaxHealth()),x+103,y+4,WHITE);
        int[] widths={52,98,52};int a=x;
        String[] vals={"♥ "+state[8],"◆ "+state[7],"♦ "+Balance.armorPercent(p.getArmorValue(),p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS))+"%"};
        for(int i=0;i<3;i++){
            box(g,a,y+17,widths[i],14,0xb0090c10);
            center(g,vals[i],a+widths[i]/2,y+20,i==1?GOLD:WHITE);a+=widths[i]+2;
        }
        box(g,x,y+33,206,23,0xb0090c10);
        var inv=p.getInventory();
        for(int j=0;j<9;j++){
            int xx=x+4+22*j;
            if(inv.getSelectedSlot()==j)g.fill(xx,y+53,xx+20,y+56,BLUE);
            var item=inv.getItem(j);g.item(item,xx+2,y+35);g.itemDecorations(mc().font,item,xx+2,y+35);
        }
        x+=208;box(g,x,y,57,56,0xbc090c10);
        String[] marks={"⚔","♥","✧","»"};
        int[] colors={0xffff5555,GREEN,0xffff78ce,WHITE};
        String[] values={state[23],state[24]+"/с", String.format(Locale.ROOT,"%.1f",Market.status(162)/10.0).replace(".0","")+"%",p.isSprinting()?Math.round(1000*p.getAttributeValue(Attributes.MOVEMENT_SPEED))+"%":"—"};
        for(int i=0;i<4;i++){
            txt(g,marks[i],x+4,y+4+i*13,colors[i]);txt(g,values[i],x+17,y+4+i*13,WHITE);
        }
        int right=(int)(width/scale)-37, edge=x+61,dy=0;
        for(int i=8;i>=0;i--){
            boolean ninja=TrioInfo.list(Hero.values()[n(6)])!=null||n(6)==Hero.ARTHAS.ordinal()||n(6)==Hero.BERSERKER.ordinal()||Fighters.index(Hero.values()[n(6)])>=0||n(6)==Hero.ITACHI.ordinal()||n(6)==Hero.SPIDERS.ordinal()||n(6)==Hero.SASUKE.ordinal()||n(6)==Hero.PAIN.ordinal();
            int shopKey=Shop.key(inv.getItem(9+i));if(shopKey>=10&&shopKey!=19&&!Shop.active(shopKey))continue;int skill=shopKey>=0?0:ninja?Sasuke.binding(inv.getItem(9+i)):Skills.resolve(inv.getItem(9+i),i,n(6));if(skill<0)continue;
            if(right<edge){right=(int)(width/scale)-37;dy-=49;}pose.pushMatrix();pose.translate(0,dy);
            box(g,right,-62,32,46,0xc40a0c12);
            pose.pushMatrix();pose.translate(right+4,-59);pose.scale(1.5f,1.5f);
            g.item(shopKey>=0||ninja?inv.getItem(9+i):new ItemStack(Skills.icons[skill]),0,0);pose.popMatrix();
            if(n(6)==Hero.SPIRIT.ordinal()&&skill==0&&shopKey<0)txt(g,""+inv.getItem(9+i).getHoverName().getString().replaceAll(".*• ","").replace("/50",""),right+3,-43,WHITE);
            int delay=shopKey>=0?Market.status(shopKey+4):n(17+skill);if(delay>0){
                g.fill(right,-62,right+32,-32,0xc00c1018);center(g,""+delay,right+16,-50,WHITE);
            }
            center(g,"["+key(i)+"]",right+16,-29,GOLD);right-=36;pose.popMatrix();
        }
        pose.popMatrix();
    }
    static void box(GuiGraphicsExtractor g,int x,int y,int w,int h,int color){
        g.fill(x,y,x+w,y+h,color);
        g.fill(x,y,x+w,y+1,0x557d8994);g.fill(x,y,x+1,y+h,0x557d8994);
        g.fill(x+w-1,y,x+w,y+h,0x55455266);g.fill(x,y+h-1,x+w,y+h,0x55455266);
    }
    static void portrait(GuiGraphicsExtractor g,int i,int x,int y,float scale){
        var pose=g.pose();pose.pushMatrix();pose.translate(x,y);pose.scale(scale,scale);
        if(i<18)g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,Identifier.fromNamespaceAndPath("arenacore","textures/gui/h"+i+".png"),0,0,0f,0f,20,20,144,144,144,192);
        else face(g,Hero.values()[i].skill,0,0);
        pose.popMatrix();
    }
    static class Cards extends Screen{
        int pick=-1,filter;
        static final Hero[] heroes=Hero.values();
        static final String[] filters={"Все","Бойцы","Маги","Защитники"};
        static String details(Hero h){
            if(TrioInfo.list(h)!=null)return TrioInfo.details(h);
            return switch(h){
                case PAIN->"Прутья наносят 5 маг. урона, дают слабость II и замедление II на 15 с. Случайный помощник имеет треть твоих HP. Оранжевый отталкивает и бьёт на ½ атаки. Синий выпускает две стрелы по ⅓. Тотем лечит в радиусе 3 блоков. Чёрный высасывает силу атаки каждые 0,5 с. Для ульты нужно 5 блоков сверху. Через 2,5 с враги в радиусе 4/8/12 блоков получают ×3/2/1,5 атаки магией.";
                case SASUKE->"Томоэ на 10 с даёт скорость I и 50% уворота от мечей и стрел. Рёбра на 20 с гасят 20% физ. урона спереди и 80% сзади. Аматерасу на 30 с поджигает, замедляет, ослабляет, затемняет и снимает 1 HP/с. Печать меняет форму. 8 перьев бьют по 1 магией и иссушают на 5 с. Бочка обездвиживает и защищает от физ. атак на 2 с, затем отталкивает на 15/10/5 урона. Молния добавляет ⅓ атаки к 3 ударам.";
                case ITACHI->"Иллюзия возвращает HP трёхсекундной давности и скрывает от мобов на 6,6 с. Шаринган ослепляет на 25 с только тех, кто видит глаз. Катун наносит 10 + 1,2 × макс. HP и поджигает на 10 с. Чёрный огонь бьёт до смерти цели. Нагрузка по слотам +0,5 / 1,5 / 0,5 / 2,5. На 1/2/3 баллах получаешь слепоту и слабость I/II/III по текущему уровню. Шкала плавно спадает за 8 с без умений.";
                case SPIDERS->"Паутина 3×3 под тобой и активным пауком наносит 1 маг. урона/с в течение 5 с. Твои удары и атаки паука с шансом 5% обездвиживают врага, лишая его атак и способностей на 5 с. От пауков получаешь на 15% меньше урона. Питомец живёт 45 с, получает тройные HP, двойной урон и регенерацию от книг.";
                case ARTHAS->"Два зимогора получают по 40% твоих HP и атаки. Следующие 3 удара становятся магическими. Полностью заряди все три против одной цели, чтобы заморозить её на 3,5 с. Каст 3,5 с без движения. Буря 16×24 длится 25 с. Лёд на 3 с, затем 2 с свободы в зоне. Каждую секунду бьёт на ⅓ атаки магией. Только тебе может выпасть Фростморн. Он добавляет 5% HP, атаки и регенерации.";
                case BERSERKER->"Каждый потерянный процент HP повышает урон и регенерацию на 0,35%, до +35%. Лечение снижает бонус. Четыре топора вращаются вокруг тебя. Каждый при первом попадании наносит 7% от максимального HP цели чистым уроном, оглушает на 1,5 с и ломается.";
                case BUTCHER->"Включай и выключай вонь без КД. В радиусе 3 блоков враги теряют 1 HP/с, ты теряешь 0,5. Жратва удерживает цель в 1 блоке на 5 с. Вы не можете атаковать. Каждые 0,5 с наносишь 1 чистого урона и лечишься на 75% от него. Хук наносит 13 чистого урона, притягивает и оглушает на 2,5 с.";
                case WARRIOR->"Мечи наносят на 14% больше урона. Вращение бьёт раз в секунду в радиусе 3 блоков в течение 5 с. Выпад пронзает врагов по пути на 150% атаки. Оба умения игнорируют броню.";
                case ARCHER->"Лук наносит на 15% больше урона. В невидимости на 20 с бонус становится 35%, попадания ослепляют на 5 с. Игроки не видят твоё снаряжение, но мобы продолжают преследование. Рывок направлен по взгляду.";
                default->"Урон 1 • Базовая регенерация 0. "+Skills.names[h.skill]+" — "+Skills.text[h.skill]+(h.skill==1?" в радиусе 12 блоков на 6 с":"")+". Оставь первую ячейку над хотбаром пустой и нажми "+key(0)+", чтобы применить навык.";
            };
        }
        Cards(){super(Component.literal("Герои"));}
        public boolean isPauseScreen(){return false;}
        float scale(){return Math.min(width*.84f/506,height*.86f/252);}
        boolean visible(int i){return (state[0].equals("BAN")||(n(16)&1<<i)!=0)&&(filter==0||heroes[i].kind==filter);}
        boolean banned(int i){return (n(5)&(1<<i))!=0;}
        int pos(int i){int k=0;for(int j=0;j<i;j++)if(visible(j))k++;return k;}
        int hover(double x,double y){
            for(int i=0;i<heroes.length;i++)if(visible(i)){
                int k=pos(i),a=k%9*34,b=43+k/9*54;
                if(x>=a&&x<a+31&&y>=b&&y<b+47)return i;
            }return -1;
        }
        public boolean mouseClicked(MouseButtonEvent e,boolean twice){
            if(!draft()||e.button()!=0)return false;
            double x=(e.x()-width*.5)/scale()+253,y=(e.y()-height*.5)/scale()+126;
            if(x>=6&&x<96&&y>=6&&y<25){filter=(filter+1)%4;pick=-1;return true;}
            int i=hover(x,y);
            if(i>=0)pick=i;
            else if(y>=220&&y<244&&x>=475&&x<500){
                var options=new ArrayList<Integer>();
                for(int j=0;j<heroes.length;j++)if(visible(j)&&!banned(j))options.add(j);
                if(!options.isEmpty())pick=options.get(new Random().nextInt(options.size()));
            }else if(pick>=0&&!banned(pick)&&!Boolean.parseBoolean(state[10])&&x>=324&&x<471&&y>=220&&y<244){
                mc().player.connection.sendCommand("csc choose "+pick);onClose();
            }
            return true;
        }
        public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){
            if(!draft()||state.length<33)return;
            boolean ban=state[0].equals("BAN");
            int hover=hover((mx-width*.5)/scale()+253,(my-height*.5)/scale()+126);
            g.fill(0,0,width,height,0xa0000000);
            var m=g.pose();m.pushMatrix();m.translate(width*.5f,height*.5f);m.scale(scale(),scale());m.translate(-253,-126);
            box(g,0,0,305,31,0xe3262627);box(g,6,6,90,18,0xff393939);
            txt(g,filters[filter]+"   ▾",12,11,WHITE);
            txt(g,ban?"Бан героев":"Выбор героя",104,11,WHITE);
            txt(g,!ban&&n(6)>=0&&!Boolean.parseBoolean(state[10])?"Перевыбор":n(1)+" с",192,11,GOLD);
            meter(g,104,24,120,2,n(1)/(double)Math.max(1,n(2)),BLUE);
            String[] votes=state[32].split(",");
            int col=0,first=-1;
            for(int i=0;i<heroes.length;i++){
                if(banned(i)&&col<2){portrait(g,i,280-col++*25,5,1);g.fill(280-(col-1)*25,5,300-(col-1)*25,25,0x88a81026);}
                if(!visible(i))continue;
                if(first<0)first=i;
                int k=pos(i),x=k%9*34,y=43+k/9*54;
                int color=banned(i)?0xff952337:i==pick?GOLD:i==hover?WHITE:0xff40945b;
                box(g,x,y,31,47,color);portrait(g,i,x+1,y+1,1.45f);
                g.fill(x+1,y+30,x+30,y+46,banned(i)?0xff591420:0xff115b2b);
                center(g,banned(i)?"×":new String[]{"","⚔","⚡","◆"}[heroes[i].kind],x+15,y+34,heroes[i].kind==2?GOLD:WHITE);
                if(ban&&!votes[i].equals("0")){box(g,x+17,y,14,12,0xee161616);center(g,votes[i],x+24,y+2,GOLD);}
            }
            for(int j=0;j<n(3)&&33+j<state.length;j++){
                var info=mc().player.connection.getPlayerInfo(state[33+j]);
                if(info!=null)net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g,info.getSkin(),j*19,225,16);
            }
            if(pick>=0&&!visible(pick))pick=-1;
            int i=pick>=0?pick:hover>=0?hover:first;
            if(i<0){center(g,"Нет героев этой роли",145,96,GOLD);m.popMatrix();return;}
            Hero h=heroes[i];int skill=h.skill;
            if(!ban){
                box(g,0,97,305,124,0xe0262628);
                txt(g,n(6)>=0&&!Boolean.parseBoolean(state[10])?"Жизни сохраняются • "+n(8):"На старте • "+(h==Hero.PAIN?"4 жизни":"3 жизни"),7,103,GOLD);
                int row=117;
                for(var line:mc().font.split(TrioInfo.paint(details(h)),292)){
                    g.text(mc().font,line,7,row,WHITE,true);row+=10;
                }
            }
            box(g,316,0,190,252,0xe0262628);box(g,322,6,57,57,0xff535455);portrait(g,i,323,7,2.75f);
            txt(g,h.title,385,9,GOLD);txt(g,h.role,385,26,GREEN);txt(g,"Здоровье "+h.hp,385,40,WHITE);
            txt(g,banned(i)?"Заблокирован":ban?"Голосов "+votes[i]:"Доступен",385,53,banned(i)?0xffff6060:WHITE);
            if(TrioInfo.list(h)!=null){
                txt(g,"Урон 1 • Реген "+(h==Hero.SPIRIT?5:1)+" за 5 с",324,73,GREEN);
                var items=TrioInfo.list(h);
                for(int k=0;k<items.length;k++){
                    int y=87+21*k;var item=items[k];g.item(Trio.icon(item,k),324,y);
                    txt(g,item.name(),344,y,GOLD);txt(g,item.timer(),344,y+10,WHITE);
                }
            }else if(h==Hero.ARTHAS||h==Hero.BERSERKER){
                boolean rage=h==Hero.BERSERKER;
                txt(g,"Урон 1 • Регенерация "+(rage?3:2)+" за 5 с",324,73,GREEN);
                for(int k=0;k<(rage?2:3);k++){
                    int y=92+k*31,j=(rage?4:0)+k;
                    g.item(Winter.item(j),324,y);txt(g,Winter.names[j],345,y,WHITE);
                    txt(g,Winter.cool[j]<0?"Пассивная":key(k)+" • "+Winter.cool[j]+" с",345,y+11,GOLD);
                }
            }else if(Fighters.index(h)>=0){
                txt(g,"Урон 1  •  Регенерация 1 за 5 с",324,73,GREEN);
                for(int k=0;k<3;k++){
                    int y=92+k*31,j=Fighters.index(h)+k;
                    g.item(Fighters.item(j),324,y);txt(g,Fighters.names[j],345,y,WHITE);
                    txt(g,Fighters.cdSec[j]<0?"Пассивная":key(k)+" • "+Fighters.cdSec[j]+" с",345,y+11,GOLD);
                }
            }else if(h==Hero.ITACHI||h==Hero.SPIDERS){
                int base=h==Hero.ITACHI?4:0;
                txt(g,"Урон 1  •  Регенерация "+(base==4?1:2)+" за 5 с",324,73,GREEN);
                for(int k=0;k<4;k++){
                    if(base==0&&k==2)continue;int y=92+(base==0&&k==3?2:k)*26,j=base+k;
                    g.item(Duo.item(j),324,y);
                    txt(g,Duo.name[j],345,y,WHITE);
                    txt(g,Duo.cool[j]==0?"Пассивная":key(k)+" • "+Duo.cool[j]+" с",345,y+10,GOLD);
                }
            }else if(h==Hero.PAIN){
                txt(g,"Урон 1  •  Регенерация 2 за 5 с",324,73,GREEN);
                for(int k=0;k<3;k++){
                    int y=94+31*k;
                    g.item(Pain.item(k),324,y);
                    txt(g,Pain.names[k],346,y,WHITE);
                    txt(g,key(k)+"  •  "+Pain.cooldown[k]+" с",346,y+11,GOLD);
                }
            }else if(h==Hero.SASUKE){
                txt(g,"Урон 1  •  Регенерация 2 за 5 с",324,73,GREEN);
                for(int k=0;k<8;k++){
                    int x=324+(k/4)*89,y=91+(k%4)*24;
                    g.item(Sasuke.icon(k),x,y);
                    txt(g,fit(Sasuke.titles[k],69),x+18,y,WHITE);
                    txt(g,HeroRules.cooldown[k]+" с",x+18,y+10,GOLD);
                }
            }else{
            box(g,324,75,26,26,0xff18412e);g.item(new ItemStack(Skills.icons[skill]),329,80);
            txt(g,Skills.names[skill],358,84,GOLD);
            txt(g,Skills.text[skill],324,113,WHITE);txt(g,"Перезарядка "+Skills.cd[skill]+" с",324,130,GREEN);
            txt(g,"Бинд • "+Skills.items[skill],324,147,BLUE);
            }
            txt(g,pick<0?"Нажми на карточку":heroes[pick].title,324,199,WHITE);
            box(g,324,220,147,24,pick<0||banned(i)?0xff414348:0xff1865ac);
            center(g,ban?"Заблокировать":"Выбрать героя",397,228,WHITE);
            box(g,475,220,25,24,0xff24508c);center(g,"?",487,228,WHITE);m.popMatrix();
        }
    }
}
