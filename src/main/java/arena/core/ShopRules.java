package arena.core;
class ShopRules {
    final int[] count=new int[77];
    int used;
    static final int[] prices={100,0,0,0,0,1700,3000,4000,500,750,850,1300,1500,2400,2600,2600,3200,3200,1000,1300,1400,1400,1500,2300,2500,4600,500,500,800,900,1400,1550,1600,1600,2200,2900,700,800,900,900,1000,1750,3800,4600,0,5200,5600,6050,6200,6250,6800,8300,42250,6400,3600,7900,5000,5100,1500,1900,3000,3150,3600,3700,7700,3800,3900,6000,6100,3000,2200,2300,3100,3300,3350,3500,4550};
    static final int[] cds={0,0,0,0,0,0,0,0,0,0,0,0,0,0,1,0,0,42,0,0,40,0,0,0,30,320,38,0,0,0,0,38,0,0,0,55,0,0,34,0,35,50,0,48,0,0,0,0,0,0,0,1,0,29,0,50,55,0,0,54,240,43,58,0,0,26,30,45,100,0,35,38,0,0,60,54,50};
    static final int[][] parts={{29,15},{11,18},{},{30,13,27},{15,15},{15,12,10},{12,10,10},{12,12,16},{16,12,12},{15,15},{47,48},{18,18},{18,29},{30,20,21},{18,18,30},{32,32},{28,27},{29,27},{27,27,32},{26,12,27},{29,30},{33,29,27},{30,30},{58,32},{34,26},{17,15},{64,32},{37,58},{40,38},{31,26},{33,10,27},{22,32},{36,34},{59,30},{10,27,41}};
    final int[] stage=new int[77];
    static final int[][] levels=new int[77][];
    static {
        levels[64]=new int[]{3700,7700};levels[52]=new int[]{22250,32250,42250};
        levels[53]=new int[]{3100,4200,5300,6400};
        levels[55]=new int[]{4900,7900};
    }
    static double scale(int k,int level){
        return k==64?.5*level:k==52?.4+.2*level:k==53?.2+.2*level:k==55?.3+.35*level:1;
    }
    double units(int k){return count[k]+(stage[k]==0?0:scale(k,stage[k])-1);}
    double best(int k){return count[k]==0?0:count[k]>1||stage[k]==0?1:scale(k,stage[k]);}
    int total(int k){return levels[k]==null?prices[k]:levels[k][stage[k]];}
    int trade(int k,boolean consume,boolean coins){
        if(stage[k]>0)return coins?levels[k][stage[k]-1]:1;
        int value=0;
        if(k>=42){
            int[] stock=consume?count:count.clone();
            for(int part:parts[k-42])if(part>=0&&(part==64?stage[64]==1:stock[part]>0)){
                stock[part]--;
                value+=coins?(part==64?3700:prices[part]):1;
            }
        }
        return value;
    }
    double power(){return 2.5*count[42]+2*(count[45]+count[48])+4*(count[46]+count[47]+count[50])+4.5*count[49]+12*count[51]+10*units(52)+3*units(55)+count[58]+count[61]+count[65]+3*count[67]+count[69]+.5*count[72]+1.5*count[76];}
    double magicBonus(){return .06*count[18]+.08*count[25]+.04*count[37]+.06*count[43]+.18*units(53)+.08*count[54]+.12*count[56]+.04*count[69];}
    float magicDamage(float base){return (float)(base*(1+magicBonus()));}
    float drainMagic(){float n=0;for(int i=1;i<=count[54];i++)n+=.4f/i;return n;}

    static float diminishing(float base,int copies){return base*2*(1-Math.scalb(1f,-copies));}
    float resistance(){return Math.min(1,diminishing(.20f,count[33])+diminishing(.20f,count[72])+(count[63]>0?.35f:0));}
    float dodge(){return diminishing(.15f,count[34])+diminishing(.23f,count[66]);}
    float magicGuard(){return Math.min(1,diminishing(.18f,count[29])+(count[42]>0?.20f:0)+diminishing(.22f,count[59])+(count[63]>0?.20f:0)+diminishing(.25f,count[75]));}
    float potionScale(){return 1+diminishing(.25f,count[37])+diminishing(.5f,count[69]);}
    float extraRegen(){return .8f*count[28]+1.4f*count[32]+.5f*count[38]+count[36]+4*count[57]+.8f*(count[58]+count[70])+1.4f*(count[60]+count[73])+2.5f*count[65]+count[69];}
    int extraHealth(){return 4*count[27]+10*count[30]+2*count[40]+2*count[43]+4*(count[54])+14*(count[45]+count[56])+(int)Math.round(10*units(53)+24*units(55)+72*units(64))+4*(count[58]+count[61]+count[65]+count[69])+8*(count[59]+count[63])+10*(count[60]+count[62])+6*count[67]+32*count[68]+2*(count[70]+count[76])+5*count[72]+18*count[75];}
    int resale(int k){
        if(k<0||k>=count.length||count[k]==0||(k<10&&k!=0))return 0;
        if(k==19&&count[k]==2)return 1325;
        if(k==23&&count[k]==2)return 2150;
        return (stage[k]>0?levels[k][stage[k]-1]:prices[k])/2;
    }
    int sellOne(int k){
        int refund=resale(k);if(refund<=0)return 0;
        if(k>=10&&!(k==23&&count[k]==2))used--;
        if(k==19||k==23)count[k]=0;else count[k]--;
        stage[k]=0;
        return refund;
    }
    float cleaveRate(){return count[52]>0?(float)(.28*best(52)):count[48]>0?.05f:0;}
    static boolean inStorm(double x,double z){return Math.abs(x)<=8&&z>=0&&z<=24;}
    int cap(){return 5+count[5];}
    int cost(int k){return k==19&&count[k]>0?1350:k==23&&count[k]>0?2000:total(k)-trade(k,false,true);}
    int slots(int k){
        if(k<10)return 0;
        if(count[k]>0&&k==23)return -1;
        if(count[k]>0&&k==19)return 0;
        return 1-trade(k,false,false);
    }
    boolean allowed(int k){
        if(k<0||k>=prices.length||prices[k]<=0)return false;
        if((k==5||k==22)&&count[k]>0)return false;
        if((k==19||k==23)&&count[k]>=2)return false;
        return used+slots(k)<=cap();
    }
    void recordPurchase(int k){
        if(!allowed(k))throw new IllegalArgumentException();
        used+=slots(k);trade(k,true,false);if(k==68)stage[64]=0;
        if(stage[k]==0)count[k]++;
        if(levels[k]!=null)stage[k]=(stage[k]+1)%levels[k].length;
    }
}
