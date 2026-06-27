package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C→S: wand click in air — sets pos1 (isPos1=true) or pos2 (isPos1=false) at client cursor position. */
public record WandCursorPayload(boolean isPos1, int x, int y, int z)
        implements CustomPacketPayload {

    public static final Type<WandCursorPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "wand_cursor"));

    public static final StreamCodec<FriendlyByteBuf, WandCursorPayload> CODEC = StreamCodec.of(
        (buf, p) -> {
            buf.writeBoolean(p.isPos1());
            buf.writeInt(p.x());
            buf.writeInt(p.y());
            buf.writeInt(p.z());
        },
        buf -> new WandCursorPayload(buf.readBoolean(), buf.readInt(), buf.readInt(), buf.readInt())
    );

    @Override
    public Type<WandCursorPayload> type() { return ID; }
}
