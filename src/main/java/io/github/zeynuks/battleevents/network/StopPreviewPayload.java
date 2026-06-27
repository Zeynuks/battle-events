package io.github.zeynuks.battleevents.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server → client: clear the ghost preview. */
public record StopPreviewPayload() implements CustomPacketPayload {

    public static final Type<StopPreviewPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("battleevents", "stop_preview"));

    public static final StreamCodec<ByteBuf, StopPreviewPayload> CODEC =
            StreamCodec.unit(new StopPreviewPayload());

    @Override
    public Type<StopPreviewPayload> type() {
        return TYPE;
    }
}
