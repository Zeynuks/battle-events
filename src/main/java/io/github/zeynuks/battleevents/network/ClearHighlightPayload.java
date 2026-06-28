package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S→C: clear the yellow container highlight on all clients (sent when an instance starts). */
public record ClearHighlightPayload() implements CustomPacketPayload {

    public static final Type<ClearHighlightPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "clear_highlight"));

    public static final StreamCodec<FriendlyByteBuf, ClearHighlightPayload> CODEC =
        StreamCodec.of((buf, p) -> {}, buf -> new ClearHighlightPayload());

    @Override
    public Type<ClearHighlightPayload> type() { return ID; }
}
