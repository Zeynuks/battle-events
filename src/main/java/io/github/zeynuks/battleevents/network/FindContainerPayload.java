package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client → server: request particle highlight at a container's world position. */
public record FindContainerPayload(int x, int y, int z) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<FindContainerPayload> ID =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("battleevents", "find_container"));

    public static final StreamCodec<FriendlyByteBuf, FindContainerPayload> CODEC = new StreamCodec<>() {
        @Override
        public FindContainerPayload decode(FriendlyByteBuf buf) {
            return new FindContainerPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        }

        @Override
        public void encode(FriendlyByteBuf buf, FindContainerPayload p) {
            buf.writeVarInt(p.x()); buf.writeVarInt(p.y()); buf.writeVarInt(p.z());
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return ID; }
}
