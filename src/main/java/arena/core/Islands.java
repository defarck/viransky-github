package arena.core;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import static arena.core.Core.*;

final class Islands {
    record Piece(int x,int y,int z,BlockState block){}
    static final String[] names={"spawn","lobby","citadel","oasis","reef","grove","ice","caldera","dunes","sakura","geode","lagoon","end","marsh","forge","crimson","warped","taiga","mesa","temple","eclipse"};
    final Session s;
    final ServerLevel w;
    final int x,z;
    final UUID builder;
    final List<List<Piece>> data=new ArrayList<>();
    int island,index;
    boolean placing;
    Islands(Session session,ServerPlayer p)throws IOException{
        s=session;w=p.level();builder=p.getUUID();x=p.blockPosition().getX();z=p.blockPosition().getZ();
        if(w!=s.server.overworld()||w.getMaxY()<304)throw new IOException("Нужен обычный верхний мир");
        var palette=new HashMap<String,BlockState>();
        for(int i=0;i<names.length;i++){
            var pieces=new ArrayList<Piece>();
            try(var in=new BufferedReader(new InputStreamReader(new GZIPInputStream(Islands.class.getResourceAsStream("/islands/"+i+".gz"))))){
                for(String line;(line=in.readLine())!=null;){
                    var a=line.split(" ");
                    var state=palette.computeIfAbsent(a[3],k->BuiltInRegistries.BLOCK.getOptional(Identifier.parse("minecraft:"+k)).orElseThrow().defaultBlockState());
                    pieces.add(new Piece(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]),state));
                }
            }
            data.add(pieces);
        }
    }
    int cx(int i){return x+(i%5)*80;}
    int cz(int i){return z+(i/5)*80;}
    Point point(int i,int dx,int dz,float yaw){
        return new Point(w.dimension().identifier().toString(),cx(i)+dx+.5,285,cz(i)+dz+.5,yaw,0);
    }
    void tell(String msg){var p=s.player(builder);if(p!=null)p.sendSystemMessage(c(msg));}
    void tick(){
        try{
            var parts=data.get(island);
            int until=Math.min(parts.size(),index+(placing?900:3500));
            while(index<until){
                var b=parts.get(index++);
                var pos=new BlockPos(cx(island)+b.x,284+b.y,cz(island)+b.z);
                if(!w.getWorldBorder().isWithinBounds(pos)||!w.isEmptyBlock(pos)){
                    s.build=null;tell("Место занято или за границей мира • "+pos+". Выбери другой участок.");return;
                }
                if(placing&&!w.setBlock(pos,b.block,2|16))throw new IOException("Ошибка блока "+pos);
            }
            if(index<parts.size())return;
            index=0;
            if(placing)tell("Построено "+(island+1)+" / 21 • "+names[island]);
            if(++island<data.size())return;
            if(!placing){
                java.nio.file.Files.copy(s.file,s.file.resolveSibling("before-map-"+System.currentTimeMillis()+".properties"));
                placing=true;island=0;tell("Участок свободен. Начинаю строительство.");return;
            }
            install();s.build=null;
        }catch(Exception e){s.build=null;tell("Сбой строительства • "+e.getMessage());}
    }
    void npc(int i,int dx,int dz,int role)throws IOException{
        w.getChunk((cx(i)+dx)>>4,(cz(i)+dz)>>4);
        var v=EntityTypes.VILLAGER.create(w,EntitySpawnReason.COMMAND);
        if(v==null)throw new IOException("NPC");
        v.snapTo(cx(i)+dx+.5,285,cz(i)+dz+.5,0,0);
        v.setNoAi(true);v.setPersistenceRequired();v.setInvulnerable(true);v.setSilent(true);
        v.setCustomName(c(role<0?"Войти в игру • ПКМ":Traders.names[role]));v.setCustomNameVisible(true);
        v.addTag(role<0?"arena.guide":"arena."+Traders.ids[role]);
        if(!w.addFreshEntity(v))throw new IOException("NPC "+role);
    }
    void install()throws IOException{
        npc(0,0,-3,-1);npc(1,-9,-8,1);npc(1,0,-8,2);npc(1,9,-8,3);
        s.entry=point(0,0,5,180);s.lobby=point(1,0,4,180);
        s.arenas.clear();s.spawns.clear();var points=s.waves.fight.points;points.clear();
        for(int i=2;i<=4;i++){
            points.put((i-1)+".a",point(i,0,11,180));
            points.put((i-1)+".b",point(i,0,-11,0));
            points.put((i-1)+".center",point(i,0,0,0));
        }
        for(int i=5;i<names.length;i++){
            s.arenas.put(names[i],point(i,0,8,180));
            s.spawns.put(names[i],point(i,0,-6,0));
        }
        if(!s.save())throw new IOException("Не удалось сохранить настройки");
        s.rules();
        var p=s.player(builder);if(p!=null)s.entry.go(p,s.server);
        tell("Карта готова • ПКМ по проводнику, чтобы войти в очередь.");
    }
}
