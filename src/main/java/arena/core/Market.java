package arena.core;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.ItemTags;
import static arena.core.ArenaUI.*;

final class Market extends Screen{
    final int npc,kind;
    int tab=0;
    boolean info,selling;
    int refund(int i){
        var a=new ShopRules();
        a.count[i]=status(81+i);
        a.stage[i]=i==52?status(158):i==53?status(159):i==55?status(160):i==64?status(161):0;
        return a.resale(i);
    }
    int sales(GuiGraphicsExtractor g,int x,int y){
        int n=0,selected=-1;
        if(g!=null){
            box(g,40,44,318,204,0xf00d1827);
            center(g,"Продажа • 50% стоимости",199,51,GOLD);
        }
        for(int i=0;i<77;i++){
            if(status(81+i)==0||refund(i)==0)continue;
            int step=i==52?status(158):i==53?status(159):i==55?status(160):i==64?status(161):0;
            String label=Shop.levels[i]==null?Shop.names[i]:Shop.title(i,step==0?Shop.levels[i].length-1:step-1);
            if(i==19||i==23)label+=status(81+i)==2?" II":" I";
            if(!label.toLowerCase(java.util.Locale.ROOT).contains(search.toLowerCase(java.util.Locale.ROOT)))continue;
            int a=45+155*(n%2),b=66+34*(n/2);n++;
            boolean hot=inside(x,y,a,b,151,31);
            if(hot)selected=i;
            if(g==null)continue;
            box(g,a,b,151,31,hot?0xff833c36:0xff22334b);
            icon(g,Shop.icon(i),a+4,b+4,1.4f);
            txt(g,fit(label,116),a+31,b+5,WHITE);
            int qty=(i==19||i==23||step>0)?1:status(81+i);
            txt(g,"+"+refund(i)+" зол."+(qty>1?"  ×"+qty:""),a+31,b+17,GOLD);
        }
        if(g!=null)center(g,n==0?"Нет подходящих предметов":"ЛКМ • продать одну вещь",199,n==0?120:235,WHITE);
        return selected;
    }
    int indexInGroup(int i){
        int n=0;
        for(int j=i<10?0:i<42?10:42;j<i;j++)if((i<10||group(j)==group(i))&&listed(j))n++;
        return n;
    }
    String search="";
    boolean typing;
    static final String[] labels={"Книга урона","Шард","Книга здоровья","Книга регенерации"};
    static final String[] desc={"+1 к атаке","Пока недоступен","+5 к максимуму HP","+1 HP каждую секунду"};
    static final String[] groups={"Урон","Магия","Живучесть","Поддержка"};
    static final int[] slots={28,-1,30,29};
    static final int[] hues={0xffad2142,0xff1975d1,0xff17945d,0xffca871d};
    static final Item[] icons={Items.IRON_SWORD,Items.NETHER_STAR,Items.GOLDEN_APPLE,Items.ENCHANTED_BOOK};
    Market(int npc,int kind){super(Component.literal(kind==1?"Прокачка":"Магазин предметов"));this.npc=npc;this.kind=kind;}
    public boolean isPauseScreen(){return false;}
    float zoom(){if(kind==2)return Math.min(width*.69f/320,height*.77f/244);return Math.min(2f,Math.min((width-12)/400f,(height-45)/258f));}
    boolean inside(int x,int y,int a,int b,int w,int h){return x>=a&&x<a+w&&y>=b&&y<b+h;}
    int slotX(int i){
        int n=0;
        for(int j=0;j<10;j++)if(listed(j))n++;
        for(int j=0;j<i;j++)if(show(j))n++;
        return 46+34*n;
    }
    int slotY(int i){return 74;}
    boolean show(int i){
        return (!selling&&tab==0&&i!=1)&&
            (labels[i]+" "+groups[i]).toLowerCase(java.util.Locale.ROOT).contains(search.toLowerCase(java.util.Locale.ROOT));
    }
    static String cachedStatus="";
    static String[] fields={};
    static int status(int i){
        if(state.length<34)return 0;
        if(cachedStatus!=state[state.length-1]){cachedStatus=state[state.length-1];fields=cachedStatus.split(":");}
        return fields.length>=162&&i<fields.length?Integer.parseInt(fields[i]):0;
    }
    int group(int i){return i>=69?3:i>=58?2:i>=53?1:i>=42?0:i>=36?3:i>=26?2:(i-10)/8;}
    int sx(int i){int j=indexInGroup(i);return i<10?46+34*j:46+80*group(i)+33*(j%2);}
    int sy(int i){return i<10?74:(i>=42?84:85)+(i>=42?27:33)*(indexInGroup(i)/2);}
    boolean listed(int i){
        return tab==(i>=42?2:i<10?0:1)&&!Shop.names[i].isEmpty()&&(Shop.names[i]+" "+(i<10?"":groups[group(i)])).toLowerCase(java.util.Locale.ROOT).contains(search.toLowerCase(java.util.Locale.ROOT));
    }
    void tooltip(GuiGraphicsExtractor g,int i,int x,int y){
        boolean upgrade=i==19||i==23;
        int level=upgrade?status(i==19?2:3):0;
        int cost=level==0?Shop.prices[i]:i==19?1350:2000;
        var owned=new ShopRules();
        int step=i==52?status(158):i==53?status(159):i==55?status(160):i==64?status(161):0;
        owned.stage[i]=step;
        if(i>=42){
            for(int part:Shop.parts[i-42])if(part>=0)owned.count[part]=part==64?status(161):status(81+part);
            owned.stage[64]=status(161);cost=owned.cost(i);
        }
        String title=Shop.title(i,step)+(upgrade?(level>0?" II":" I"):"");
        String effect=Shop.description(i,step);
        if(i>=42&&step==0){
            var items=new java.util.ArrayList<String>();
            for(int part:Shop.parts[i-42])items.add(Shop.title(part,0));
            effect=String.join(" + ",items)+". "+effect;
        }
        if(i==19)effect="Убивает моба за 220 золота раз в 2 волны. Кроме боссов и свинозомби."+(level>0?" +120 золота в минуту.":"");
        if(i==23)effect=level>0?"Освобождает слот Шарда I.":"Пока без усиления. Занимает 1 слот.";
        var lines=mc().font.split(TrioInfo.paint(effect),177);
        int h=62+10*lines.size(),a=x<199?x+8:x-198,b=Math.clamp(y-12,2,256-h);
        box(g,a,b,192,h,0xff30323a);
        txt(g,fit(title,180),a+6,b+5,0xffff8581);
        txt(g,level==2?"Уже улучшено":"● "+cost+(i>=42?" ("+owned.total(i)+")":level>0?" (всего "+(cost+Shop.prices[i])+")":""),a+6,b+17,GOLD);
        if(step>0)txt(g,"Улучшение",a+123,b+17,GREEN);
        else if(i>=42){
            int u=a+122;
            for(int part:Shop.parts[i-42]){
                box(g,u,b+14,14,14,part>=0&&owned.count[part]-->0?0xff368952:0xff171923);
                if(part<0)txt(g,"?",u+4,b+17,GOLD);else icon(g,Shop.icon(part),u+1,b+15,.75f);
                if(u<122+a+23*(Shop.parts[i-42].length-1))txt(g,"+",u+16,b+17,WHITE);u+=23;
            }
        }
        box(g,a+4,b+29,184,h-47,0xff175628);
        int cd=Shop.cds[i],left=status(i+4);
        txt(g,(Shop.active(i)||i==0||i==19?"Активная":i<10?"При покупке":"Пассивная")+(cd>0?" • КД "+cd+" с":"")+(left>0?" • "+left+(i==19||i==8||i==9?" волн":" с"):""),a+8,b+32,GREEN);
        int j=b+43;for(var line:lines){g.text(mc().font,line,a+8,j,WHITE,true);j+=10;}
        String rule=i<10?(i==0?"Одноразовая • ПКМ":"При покупке"):upgrade?"Два уровня":i==60||i==65?"Общая перезарядка":i==59||i==66||i==69||i==72||i==75||i==29||i==33||i==34||i==37?"Каждый следующий бонус ÷ 2":i==39?"Радиус не суммируется":i>=26&&cd>0?"Общая перезарядка":i==22||i==11||i==24?"Эффект не суммируется":cd>0?"Бонусы суммируются • общий КД":"Суммируются только параметры";
        txt(g,rule,a+6,b+h-13,0xffd0cfda);
    }
    public void tick(){
        var p=mc().player;
        if(p==null||state.length<33){onClose();return;}
        var e=p.level().getEntity(npc);
        if(e==null||!e.isAlive()||p.distanceToSqr(e)>36)onClose();
    }
    public boolean charTyped(CharacterEvent event){
        if(typing&&search.length()<28&&event.isAllowedChatCharacter()){search+=event.codepointAsString();return true;}
        return false;
    }
    public boolean keyPressed(KeyEvent e){
        if(typing&&e.key()==259){if(!search.isEmpty())search=search.substring(0,search.offsetByCodePoints(search.length(),-1));return true;}
        return super.keyPressed(e);
    }
    int inventory(int x,int y){
        if(inside(x,y,115,32,170,34))return 40-(x-115)/34;
        if(!inside(x,y,47,66,306,136))return -1;
        int row=(y-66)/34;
        return (row==3?0:9*(row+1))+(x-47)/34;
    }
    boolean can(ItemStack t){return t.is(Items.SHIELD)||t.is(Items.BOW)||t.is(ItemTags.SWORDS)||t.is(ItemTags.HEAD_ARMOR)||t.is(ItemTags.CHEST_ARMOR)||t.is(ItemTags.LEG_ARMOR)||t.is(ItemTags.FOOT_ARMOR);}
    public boolean mouseClicked(MouseButtonEvent e,boolean twice){
        if(e.button()!=0)return false;
        int x=(int)((e.x()-width/2f)/zoom()+200),y=(int)((e.y()-height/2f)/zoom()+129);
        int k=-1;
        if(kind==1){
            k=inventory(x,y);
            if(k>=0&&!can(mc().player.getInventory().getItem(k)))return true;
        }else{
            typing=inside(x,y,40,22,184,18);
            if(inside(x,y,226,22,72,18)){selling=!selling;search="";return true;}
            if(inside(x,y,300,22,18,18))info=!info;
            if(inside(x,y,321,22,18,18))search="";
            if(inside(x,y,342,22,18,18)){onClose();return true;}
            if(selling){
                int sale=sales(null,x,y);
                if(sale>=0)mc().player.connection.sendCommand("csc trade "+npc+" "+(100+sale));
                return true;
            }
            if(inside(x,y,40,44,318,17))tab=(x-40)/106;
            for(int i=0;i<77;i++)if(listed(i)&&inside(x,y,sx(i),sy(i),29,i>=42?25:29))k=i>=26?i+20:i;
            for(int i=0;i<4;i++)if(show(i)&&inside(x,y,slotX(i),slotY(i),29,29))k=slots[i];
        }
        if(k>=0)mc().player.connection.sendCommand("csc trade "+npc+" "+k);
        return true;
    }
    static void icon(GuiGraphicsExtractor g,ItemStack t,int x,int y,float z){
        var m=g.pose();m.pushMatrix();m.translate(x,y);m.scale(z,z);g.item(t,0,0);m.popMatrix();
    }
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){
        if(state.length<33)return;
        float z=zoom();
        int x=(int)((mx-width/2f)/z+200),y=(int)((my-height/2f)/z+129);
        g.fill(0,0,width,height,0x99030710);
        var m=g.pose();m.pushMatrix();m.translate(width/2f,height/2f);m.scale(z,z);m.translate(-200,-129);
        if(kind==1){
            center(g,"Прокачка",200,14,WHITE);txt(g,"Баланс "+state[7],306,14,GOLD);
            var p=mc().player;
            String hint="Выбери меч, лук, щит или броню";
            for(int j=0;j<41;j++){
                int a=j<5?115+j*34:47+(j-5)%9*34,b=j<5?32:66+(j-5)/9*34;
                var t=p.getInventory().getItem(inventory(a,b));
                boolean hot=inside(x,y,a,b,34,34);
                g.fill(a,b,a+34,b+34,0xd03470b3);g.fill(a+1,b+1,a+33,b+33,hot?0xff295d90:0xeb0a2342);
                if(t.isEmpty())continue;
                icon(g,t,a+5,b+5,1.5f);
                if(t.is(Items.SHIELD)){
                    txt(g,"+",a+2,b+2,GREEN);txt(g,""+t.getMaxDamage(),a+19,b+23,WHITE);
                    if(hot)hint="Щит • +1 блок • "+(Books.ticket(p).isEmpty()?HeroRules.cost(t.getMaxDamage()-3)+" зол.":"за книгу");
                }else if(can(t)){
                    boolean bow=t.is(Items.BOW),weapon=bow||t.is(ItemTags.SWORDS);
                    int level=EnchantmentHelper.getItemEnchantmentLevel(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(bow?Enchantments.POWER:weapon?Enchantments.SHARPNESS:Enchantments.PROTECTION),t);
                    if(weapon)level+=Traders.overflow(t);
                    txt(g,!weapon&&level>=5?"✓":"+",a+2,b+2,GREEN);
                    txt(g,""+level,a+31-mc().font.width(""+level),b+23,WHITE);
                    if(hot)hint=t.getHoverName().getString()+"  •  "+(!weapon&&level>=5?"Защита V • максимум":(bow?"Мощь":weapon?"Острота":"Защита")+" +1   "+HeroRules.cost(level)+" зол.");
                    if(hot&&(weapon||level<5)&&!Books.ticket(p).isEmpty())hint=t.getHoverName().getString()+" • +1 за книгу улучшения";
                }else if(hot)hint=t.getHoverName().getString();
            }
            center(g,fit(hint,340),200,214,GOLD);
        }else{
            txt(g,"Магазин предметов",40,9,WHITE);
            txt(g,"● "+state[7],359-mc().font.width("● "+state[7]),9,GOLD);
            box(g,40,22,184,18,typing?0xff293c58:0xd0272727);
            box(g,226,22,72,18,selling?0xffae3c30:0xff176651);
            center(g,selling?"К покупкам":"Продать",262,27,WHITE);
            txt(g,search.isEmpty()&&!typing?(selling?"Продажа • 50%":"Поиск"):fit(search+(typing?"_":""),170),46,27,0xffdedede);
            String hint=info?"ЛКМ — купить • ПКМ или клавиша слота — применить":"";
            for(int j=0;j<3;j++){
                int bx=300+j*21;
                boolean hover=inside(x,y,bx,22,18,18);
                box(g,bx,22,18,18,hover?0xff4191df:j==0?0xff00bfc2:0xff17579e);
                center(g,new String[]{"i","↺","×"}[j],bx+9,27,WHITE);
                if(hover)hint=new String[]{"Подсказка","Очистить поиск","Закрыть"}[j];
                if(selling)continue;
                box(g,40+j*106,44,106,17,tab==j?0xff2074cf:0xcc102b50);
                center(g,new String[]{"Легкие","Тяжелые","Рецепты"}[j],93+j*106,49,WHITE);
            }
            txt(g,"Тяжёлые "+status(0)+"/"+status(1),200,9,BLUE);
            if(selling){sales(g,x,y);m.popMatrix();return;}
            if(tab==0)box(g,40,67,318,166,0xf2252527);
            for(int i=0;i<4;i++){
                if(tab!=0){
                int a=40+i*80;
                icon(g,new ItemStack(icons[i]),a,66,.625f);
                txt(g,groups[i],a+12,68,WHITE);
                box(g,a,79,74,172,new int[]{0xe6550615,0xe60a3b6c,0xe600501e,0xe6674900}[i]);
                }
                if(!show(i))continue;
                int u=slotX(i),v=slotY(i);
                boolean hot=inside(x,y,u,v,29,29);
                box(g,u,v,29,29,hot?hues[i]:(hues[i]&0xffffff)|0x99000000);
                icon(g,i==1?new ItemStack(Items.AMETHYST_SHARD):Books.create(slots[i]),u+4,v+4,1.3125f);
                if(hot)hint=labels[i]+" • "+desc[i]+(i==1?"":" • "+state[12+slots[i]-28]+" зол. • ПКМ");
            }
            int focus=-1;
            for(int i=0;i<77;i++)if(listed(i)){
                int u=sx(i),v=sy(i),size=i>=42?25:29;
                boolean hot=inside(x,y,u,v,size,size);
                int hue=i<10?0xff585858:hues[group(i)];
                box(g,u,v,size,size,hot?hue:0x88000000|(hue&0xffffff));
                icon(g,Shop.icon(i),u+3,v+3,i>=42?1.1875f:1.4375f);
                if(!selling&&Shop.levels[i]!=null)txt(g,new String[]{"I","II","III","IV"}[i==52?status(158):i==53?status(159):i==64?status(161):status(160)],u+13,v+15,GOLD);
                if(i==19||i==23)txt(g,status(i==19?2:3)>0?"II":"I",u+19,v+19,GOLD);
                if(hot)focus=i;
            }
            if(focus>=0)tooltip(g,focus,x,y);
            else if(!hint.isEmpty()){
                int w=mc().font.width(hint)+12;
                box(g,200-w/2,229,w,17,0xf5090d18);
                center(g,hint,200,234,GOLD);
            }
        }
        m.popMatrix();
    }
}
