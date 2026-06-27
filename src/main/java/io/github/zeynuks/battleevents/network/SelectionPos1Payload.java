package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S→C: pos1 was set (active=true, coords=pos1) or selection was cleared (active=false). */
public record SelectionPos1Payload(int x, int y, int z, boolean active)
        implements CustomPacketPayload {

    public static final Type<SelectionPos1Payload> ID =
            new Type<>(Identifier.fromNamespaceAndPath("battleevents", "selection_pos1"));

    public static final StreamCodec<FriendlyByteBuf, SelectionPos1Payload> CODEC =
            new StreamCodec<>() {
        @Override
        public SelectionPos1Payload decode(FriendlyByteBuf buf) {
            return new SelectionPos1Payload(
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
        }

        @Override
        public void encode(FriendlyByteBuf buf, SelectionPos1Payload p) {
            buf.writeVarInt(p.x()); buf.writeVarInt(p.y()); buf.writeVarInt(p.z());
            buf.writeBoolean(p.active());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() { return ID; }
}
