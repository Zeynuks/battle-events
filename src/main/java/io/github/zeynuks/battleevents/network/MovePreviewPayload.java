package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C→S: move the active placement preview by (dx,dy,dz) and/or rotate it 90° CW. */
public record MovePreviewPayload(int dx, int dy, int dz, boolean rotate)
        implements CustomPacketPayload {

    public static final Type<MovePreviewPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "move_preview"));

    public static final StreamCodec<FriendlyByteBuf, MovePreviewPayload> CODEC = StreamCodec.of(
        (buf, p) -> {
            buf.writeInt(p.dx()); buf.writeInt(p.dy()); buf.writeInt(p.dz());
            buf.writeBoolean(p.rotate());
        },
        buf -> new MovePreviewPayload(buf.readInt(), buf.readInt(), buf.readInt(), buf.readBoolean())
    );

    @Override public Type<MovePreviewPayload> type() { return ID; }
}
