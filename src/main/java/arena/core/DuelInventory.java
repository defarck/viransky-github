package arena.core;

import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

record DuelInventory(int sequence,List<ItemStack> left,List<ItemStack> right) implements CustomPacketPayload {
    static final int SIZE=45;
    static final Type<DuelInventory> ID=new Type<>(Identifier.fromNamespaceAndPath("arenacore","duel_inventory"));
    static final StreamCodec<RegistryFriendlyByteBuf,DuelInventory> CODEC=new StreamCodec<>(){
        public DuelInventory decode(RegistryFriendlyByteBuf b){
            int seq=b.readVarInt();return new DuelInventory(seq,read(b),read(b));
        }
        public void encode(RegistryFriendlyByteBuf b,DuelInventory p){
            b.writeVarInt(p.sequence());write(b,p.left());write(b,p.right());
        }
        private List<ItemStack> read(RegistryFriendlyByteBuf b){
            var items=new ArrayList<ItemStack>(SIZE);
            for(int i=0;i<SIZE;i++)items.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(b));
            return items;
        }
        private void write(RegistryFriendlyByteBuf b,List<ItemStack> items){
            for(int i=0;i<SIZE;i++)ItemStack.OPTIONAL_STREAM_CODEC.encode(b,items.get(i));
        }
    };
    public Type<DuelInventory> type(){return ID;}
    static List<ItemStack> snapshot(Core.Session s,ServerPlayer p){
        var items=new ArrayList<ItemStack>(SIZE);
        for(int i=0;i<41;i++)items.add(p.getInventory().getItem(i).copy());
        for(int i=0;i<StashRules.SIZE;i++)items.add(s.shop(p.getUUID()).stash.preview(i));
        return items;
    }
}
