package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C→S: cancel pending countdown and start the instance immediately. */
public record ForceStartPayload(String instanceId) implements CustomPacketPayload {

    public static final Type<ForceStartPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "force_start"));

    public static final StreamCodec<FriendlyByteBuf, ForceStartPayload> CODEC = StreamCodec.of(
        (buf, p) -> buf.writeUtf(p.instanceId()),
        buf -> new ForceStartPayload(buf.readUtf())
    );

    @Override
    public Type<ForceStartPayload> type() { return ID; }
}
