package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** S→C: open the instance-list GUI. */
public record InstanceListPayload(List<InstEntry> instances) implements CustomPacketPayload {

    public record InstEntry(
        String instanceId, String defId, String defName,
        String status, String dim,
        int ox, int oy, int oz,
        int containerCount, int lootedCount,
        int pendingTicks  // -1 if not scheduled; >= 0 = ticks remaining until auto-start
    ) {}

    public static final Type<InstanceListPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "instance_list"));

    public static final StreamCodec<FriendlyByteBuf, InstanceListPayload> CODEC = StreamCodec.of(
        (buf, p) -> {
            buf.writeVarInt(p.instances().size());
            for (InstEntry e : p.instances()) {
                buf.writeUtf(e.instanceId());
                buf.writeUtf(e.defId());
                buf.writeUtf(e.defName());
                buf.writeUtf(e.status());
                buf.writeUtf(e.dim());
                buf.writeVarInt(e.ox()); buf.writeVarInt(e.oy()); buf.writeVarInt(e.oz());
                buf.writeVarInt(e.containerCount());
                buf.writeVarInt(e.lootedCount());
                buf.writeVarInt(e.pendingTicks());
            }
        },
        buf -> {
            int count = buf.readVarInt();
            List<InstEntry> list = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                list.add(new InstEntry(
                    buf.readUtf(), buf.readUtf(), buf.readUtf(),
                    buf.readUtf(), buf.readUtf(),
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt()
                ));
            }
            return new InstanceListPayload(list);
        }
    );

    @Override
    public Type<InstanceListPayload> type() { return ID; }
}
