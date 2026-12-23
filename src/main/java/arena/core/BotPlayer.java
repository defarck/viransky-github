package arena.core;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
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
        connection=new ServerGamePacketListenerImpl(controller.session.server,new SinkConnection(),this,
            CommonListenerCookie.createInitial(profile,false));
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

    private static final class SinkConnection extends Connection {
        SinkConnection(){super(PacketFlow.SERVERBOUND);}
        @Override public boolean isConnected(){return true;}
        @Override public boolean isMemoryConnection(){return true;}
        @Override public SocketAddress getRemoteAddress(){return new InetSocketAddress("127.0.0.1",0);}
        @Override public void flushChannel(){}
        @Override public void send(Packet<?> packet){}
        @Override public void send(Packet<?> packet,ChannelFutureListener listener){}
        @Override public void send(Packet<?> packet,ChannelFutureListener listener,boolean flush){}
    }
}
