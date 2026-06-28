package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C→S: request opening the instance editor for a given instanceId. */
public record RequestInstanceEditorPayload(String instanceId) implements CustomPacketPayload {

    public static final Type<RequestInstanceEditorPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "request_inst_editor"));

    public static final StreamCodec<FriendlyByteBuf, RequestInstanceEditorPayload> CODEC = StreamCodec.of(
        (buf, p) -> buf.writeUtf(p.instanceId()),
        buf -> new RequestInstanceEditorPayload(buf.readUtf())
    );

    @Override
    public Type<RequestInstanceEditorPayload> type() { return ID; }
}
