package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C→S: request the current event list (sent on keybind press). */
public record RequestListPayload() implements CustomPacketPayload {

    public static final Type<RequestListPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "request_list"));

    public static final StreamCodec<FriendlyByteBuf, RequestListPayload> CODEC = StreamCodec.of(
        (buf, p) -> {}, buf -> new RequestListPayload()
    );

    @Override
    public Type<RequestListPayload> type() { return ID; }
}
