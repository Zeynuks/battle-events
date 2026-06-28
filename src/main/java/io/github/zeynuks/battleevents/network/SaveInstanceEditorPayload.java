package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C→S: save per-instance flag overrides from the instance editor. */
public record SaveInstanceEditorPayload(
    String instanceId,
    boolean allowBlockEdit, boolean allowExplosions, boolean allowPvp, int deathDropPercent
) implements CustomPacketPayload {

    public static final Type<SaveInstanceEditorPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "save_inst_editor"));

    public static final StreamCodec<FriendlyByteBuf, SaveInstanceEditorPayload> CODEC = StreamCodec.of(
        (buf, p) -> {
            buf.writeUtf(p.instanceId());
            buf.writeBoolean(p.allowBlockEdit());
            buf.writeBoolean(p.allowExplosions());
            buf.writeBoolean(p.allowPvp());
            buf.writeVarInt(p.deathDropPercent());
        },
        buf -> new SaveInstanceEditorPayload(
            buf.readUtf(),
            buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
            buf.readVarInt()
        )
    );

    @Override
    public Type<SaveInstanceEditorPayload> type() { return ID; }
}
