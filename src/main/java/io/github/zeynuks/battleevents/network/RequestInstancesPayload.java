package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C→S: request the full instance list (sent on I keybind press). */
public record RequestInstancesPayload() implements CustomPacketPayload {

    public static final Type<RequestInstancesPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "request_instances"));

    public static final StreamCodec<FriendlyByteBuf, RequestInstancesPayload> CODEC =
        StreamCodec.of((buf, p) -> {}, buf -> new RequestInstancesPayload());

    @Override
    public Type<RequestInstancesPayload> type() { return ID; }
}
