package arena.core;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.lang.reflect.Proxy;
import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.damagesource.DamageSource;

final class BotPlayer extends ServerPlayer {
    final Bots controller;
    int nextSkill,nextShop,nextConsumable;

    BotPlayer(Bots controller,ServerLevel level,GameProfile profile){
        super(controller.session.server,level,profile,ClientInformation.createDefault());
        this.controller=controller;
        connection=new SinkListener(controller,this,profile);
    }

    @Override public void tick(){
        super.tick();
        if(isRemoved())return;
        doTick(); // no client network tick exists for this player.
        if(level().getServer().getTickCount()%10==0){
            connection.resetPosition();
            level().getChunkSource().move(this);
        }
    }
    @Override public void kill(ServerLevel level){controller.defeated(this);}
    @Override public void die(DamageSource source){controller.defeated(this);}
    @Override public String getIpAddress(){return "127.0.0.1";}

    private static Connection noSocket(){
        // Loom and the runtime expose different Connection shapes; no transport is needed.
        if(Connection.class.isInterface()){
            return Connection.class.cast(Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},(proxy,method,args)->{
                    String name=method.getName();
                    if(name.equals("isMemoryConnection")||name.equals("isConnected"))return true;
                    if(name.equals("getRemoteAddress"))return new InetSocketAddress("127.0.0.1",0);
                    if(name.equals("getReceiving"))return PacketFlow.SERVERBOUND;
                    if(name.equals("getSending"))return PacketFlow.CLIENTBOUND;
                    Class<?> type=method.getReturnType();
                    if(type==boolean.class)return false;
                    if(type==int.class)return 0;
                    if(type==long.class)return 0L;
                    if(type==float.class)return 0f;
                    if(type==double.class)return 0d;
                    return null;
                }));
        }
        try{return Connection.class.getConstructor(PacketFlow.class).newInstance(PacketFlow.SERVERBOUND);}
        catch(ReflectiveOperationException e){throw new IllegalStateException("Cannot create local bot connection",e);}
    }
    private static final class SinkListener extends ServerGamePacketListenerImpl {
        SinkListener(Bots controller,BotPlayer p,GameProfile profile){
            super(controller.session.server,noSocket(),p,CommonListenerCookie.createInitial(profile,false));
        }
        @Override public boolean isAcceptingMessages(){return true;}
        @Override public SocketAddress getRemoteAddress(){return new InetSocketAddress("127.0.0.1",0);}
        @Override public void send(Packet<?> packet){}
        @Override public void send(Packet<?> packet,ChannelFutureListener listener){}
    }
}
