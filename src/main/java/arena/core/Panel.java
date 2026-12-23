package arena.core;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.network.codec.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
record Panel(String data) implements CustomPacketPayload {
    static final Type<Panel> ID=new Type<>(Identifier.fromNamespaceAndPath("arenacore","panel"));
    static final StreamCodec<RegistryFriendlyByteBuf,Panel> CODEC=StreamCodec.composite(ByteBufCodecs.STRING_UTF8,Panel::data,Panel::new);
    public Type<Panel> type(){return ID;}
}
