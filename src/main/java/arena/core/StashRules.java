package arena.core;

final class StashRules {
    static final int SIZE=4;
    record Entry(int key,int level){
        boolean book(){return key>=100;}
        int slots(){return book()||key<10||key==23&&level==2?0:1;}
        int units(){return key==19||key==23?level:1;}
        int partial(){return !book()&&ShopRules.levels[key]!=null&&level<ShopRules.levels[key].length?level:0;}
        int code(){return 10*(key+1)+level;}
    }
    static boolean unlocked(boolean active,boolean wave,boolean duel,boolean alive){
        return active&&!wave&&!duel&&alive;
    }
    static boolean transfer(ShopRules shop,Entry deposit,Entry withdraw){
        int slots=shop.used;
        if(deposit!=null){
            slots-=deposit.slots();
            if(!deposit.book()){
                int k=deposit.key();
                if(shop.count[k]<deposit.units()||deposit.partial()!=0&&deposit.partial()!=shop.stage[k]
                    ||deposit.partial()==0&&shop.stage[k]!=0&&shop.count[k]==1)return false;
            }
        }
        if(withdraw!=null){
            slots+=withdraw.slots();
            if(!withdraw.book()){
                int k=withdraw.key();
                boolean same=deposit!=null&&deposit.key()==k;
                int left=shop.count[k]-(same?deposit.units():0);
                if((k==19||k==22||k==23)&&left!=0)return false;
                if(withdraw.partial()!=0&&shop.stage[k]!=0&&!(same&&deposit.partial()!=0))return false;
            }
        }
        if(slots<0||slots>shop.cap()&&slots>=shop.used)return false;
        if(deposit!=null&&!deposit.book()){
            shop.count[deposit.key()]-=deposit.units();
            if(deposit.partial()!=0)shop.stage[deposit.key()]=0;
        }
        if(withdraw!=null&&!withdraw.book()){
            shop.count[withdraw.key()]+=withdraw.units();
            if(withdraw.partial()!=0)shop.stage[withdraw.key()]=withdraw.level();
        }
        shop.used=slots;
        return true;
    }
}
