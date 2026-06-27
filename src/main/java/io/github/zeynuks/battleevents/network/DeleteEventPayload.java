package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C→S: delete an event definition (and all its instances + structure). */
public record DeleteEventPayload(String defId) implements CustomPacketPayload {

    public static final Type<DeleteEventPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "delete_event"));

    public static final StreamCodec<FriendlyByteBuf, DeleteEventPayload> CODEC = StreamCodec.of(
        (buf, p) -> buf.writeUtf(p.defId()),
        buf -> new DeleteEventPayload(buf.readUtf())
    );

    @Override
    public Type<DeleteEventPayload> type() { return ID; }
}
