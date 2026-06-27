package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Server → client: start ghost preview.
 * Carries the block list as (relPos, blockStateId) pairs so the client
 * can render the structure without a server round-trip.
 *
 * blockStateId is obtained server-side via Block.getId(BlockState) and
 * restored client-side via Block.stateById(int). These are runtime IDs
 * that are consistent for vanilla blocks within a session.
 */
public record StartPreviewPayload(
        String defId,
        int originX, int originY, int originZ,
        String rotation,
        String mirror,
        List<BlockEntry> blocks
) implements CustomPacketPayload {

    public record BlockEntry(int rx, int ry, int rz, int stateId) {}

    public static final CustomPacketPayload.Type<StartPreviewPayload> ID =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("battleevents", "start_preview"));

    public static final StreamCodec<FriendlyByteBuf, StartPreviewPayload> CODEC = new StreamCodec<>() {
        @Override
        public StartPreviewPayload decode(FriendlyByteBuf buf) {
            String defId    = buf.readUtf();
            int ox = buf.readVarInt(), oy = buf.readVarInt(), oz = buf.readVarInt();
            String rotation = buf.readUtf();
            String mirror   = buf.readUtf();
            int count       = buf.readVarInt();
            List<BlockEntry> blocks = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                blocks.add(new BlockEntry(
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
            }
            return new StartPreviewPayload(defId, ox, oy, oz, rotation, mirror, blocks);
        }

        @Override
        public void encode(FriendlyByteBuf buf, StartPreviewPayload p) {
            buf.writeUtf(p.defId());
            buf.writeVarInt(p.originX()); buf.writeVarInt(p.originY()); buf.writeVarInt(p.originZ());
            buf.writeUtf(p.rotation());
            buf.writeUtf(p.mirror());
            buf.writeVarInt(p.blocks().size());
            for (BlockEntry e : p.blocks()) {
                buf.writeVarInt(e.rx()); buf.writeVarInt(e.ry()); buf.writeVarInt(e.rz());
                buf.writeVarInt(e.stateId());
            }
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return ID; }
}
