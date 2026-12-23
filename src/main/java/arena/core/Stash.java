package arena.core;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import static arena.core.StashRules.*;

final class Stash {
    private final ItemStack[] items=new ItemStack[SIZE];
    private final Entry[] entries=new Entry[SIZE];
    private int revision;
    ItemStack preview(int slot){return items[slot]==null?ItemStack.EMPTY:items[slot].copy();}
    boolean open(Core.Session s,ServerPlayer p){
        return unlocked(Traders.allowed(s,p)&&!s.shop(p.getUUID()).cookie,
            s.waves.mobs.containsKey(p.getUUID())||s.waves.returns.containsKey(p.getUUID()),
            s.waves.duel(p),p.isAlive()&&!p.isSpectator());
    }
    String state(Core.Session s,ServerPlayer p){
        var b=new StringBuilder(open(s,p)?":1":":0");
        b.append(':').append(revision);
        for(var entry:entries)b.append(':').append(entry==null?0:entry.code());
        return b.toString();
    }
    static Entry identify(ItemStack t,Shop a){
        if(t.getCount()!=1)return null;
        if(t.is(Items.ENCHANTED_BOOK)&&Prizes.has(t,"arena_bought_book")){
            for(int i=28;i<=30;i++)if(ItemStack.isSameItem(t,Books.create(i))&&
                java.util.Objects.equals(t.get(net.minecraft.core.component.DataComponents.ITEM_MODEL),Books.create(i).get(net.minecraft.core.component.DataComponents.ITEM_MODEL)))return new Entry(100+i,1);
        }
        int k=Shop.key(t);
        if(k<0||a.count[k]==0||k>0&&k<10)return null;
        if(k==19||k==23)return new Entry(k,a.count[k]);
        if(ShopRules.levels[k]!=null){
            for(int i=0;i<ShopRules.levels[k].length;i++)if(t.getHoverName().getString().equals(Shop.title(k,i)))return new Entry(k,i+1);
            return null;
        }
        return new Entry(k,1);
    }
    static int click(Core.Session s,ServerPlayer p,int i,int rev){
        if(!Traders.allowed(s,p)||p.containerMenu!=p.inventoryMenu||i<0||i>=SIZE)return 0;
        var a=s.shop(p.getUUID());var st=a.stash;
        try{
            if(!st.open(s,p)||rev!=st.revision)return 0;
            var cursor=p.inventoryMenu.getCarried();
            var in=cursor.isEmpty()?null:identify(cursor,a);var out=st.entries[i];
            if(!cursor.isEmpty()&&in==null){Shop.note(p,"Стэш принимает только покупки из магазина");return 0;}
            if(in==null&&out==null)return 0;
            int free=in==null?p.getInventory().getFreeSlot():-1;
            if(in==null&&free<0){Shop.note(p,"Освободи ячейку или возьми предмет для обмена");return 0;}
            if(!transfer(a,in,out)){Shop.note(p,"Проверь лимит тяжёлых слотов и уровень дубликата");return 0;}
            if(in==null)p.getInventory().setItem(free,st.items[i]);
            else p.inventoryMenu.setCarried(out==null?ItemStack.EMPTY:st.items[i]);
            st.items[i]=cursor;st.entries[i]=in;st.revision++;
            if(a.count[14]==0)a.glove=false;
            if(a.count[51]==0)a.relic.convert=false;
            float hp=p.getHealth(),max=p.getMaxHealth();
            a.apply(p);p.setHealth(Math.min(p.getMaxHealth(),hp*p.getMaxHealth()/max));
            p.getInventory().setChanged();
            return 1;
        }finally{p.inventoryMenu.broadcastFullState();s.sync(p,false);}
    }
}
