package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C→S: execute a command-style message as a preview for the sending player only. */
public record PreviewMessagePayload(String resolvedCommand) implements CustomPacketPayload {

    public static final Type<PreviewMessagePayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "preview_message"));

    public static final StreamCodec<FriendlyByteBuf, PreviewMessagePayload> CODEC = StreamCodec.of(
        (buf, p) -> buf.writeUtf(p.resolvedCommand()),
        buf -> new PreviewMessagePayload(buf.readUtf())
    );

    @Override
    public Type<PreviewMessagePayload> type() { return ID; }
}
