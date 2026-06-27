package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** S→C: open the event-list GUI. */
public record EventListPayload(List<DefEntry> defs) implements CustomPacketPayload {

    public record InstEntry(String instanceId, String status) {}

    public record DefEntry(String id, String name, int containerCount, List<InstEntry> instances) {}

    public static final Type<EventListPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "event_list"));

    public static final StreamCodec<FriendlyByteBuf, EventListPayload> CODEC = StreamCodec.of(
        (buf, p) -> {
            buf.writeVarInt(p.defs().size());
            for (DefEntry d : p.defs()) {
                buf.writeUtf(d.id());
                buf.writeUtf(d.name());
                buf.writeVarInt(d.containerCount());
                buf.writeVarInt(d.instances().size());
                for (InstEntry i : d.instances()) {
                    buf.writeUtf(i.instanceId());
                    buf.writeUtf(i.status());
                }
            }
        },
        buf -> {
            int defCount = buf.readVarInt();
            List<DefEntry> defs = new ArrayList<>(defCount);
            for (int di = 0; di < defCount; di++) {
                String id   = buf.readUtf();
                String name = buf.readUtf();
                int containers = buf.readVarInt();
                int instCount  = buf.readVarInt();
                List<InstEntry> insts = new ArrayList<>(instCount);
                for (int ii = 0; ii < instCount; ii++) {
                    insts.add(new InstEntry(buf.readUtf(), buf.readUtf()));
                }
                defs.add(new DefEntry(id, name, containers, insts));
            }
            return new EventListPayload(defs);
        }
    );

    @Override
    public Type<EventListPayload> type() { return ID; }
}
