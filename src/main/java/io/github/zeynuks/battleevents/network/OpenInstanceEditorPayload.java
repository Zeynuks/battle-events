package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** S→C: open the instance editor GUI with world-space container positions. */
public record OpenInstanceEditorPayload(
    String instanceId, String defId, String defName, String status,
    int originX, int originY, int originZ, String dimensionId,
    List<ContainerInfo> containers,
    boolean allowBlockEdit, boolean allowExplosions, boolean allowPvp, int deathDropPercent
) implements CustomPacketPayload {

    /** World-space position of a tracked container, plus loot/ignore state. */
    public record ContainerInfo(int wx, int wy, int wz, String blockType, boolean looted, boolean ignored) {}

    public static final Type<OpenInstanceEditorPayload> ID =
        new Type<>(Identifier.fromNamespaceAndPath("battleevents", "open_inst_editor"));

    public static final StreamCodec<FriendlyByteBuf, OpenInstanceEditorPayload> CODEC = StreamCodec.of(
        (buf, p) -> {
            buf.writeUtf(p.instanceId());
            buf.writeUtf(p.defId());
            buf.writeUtf(p.defName());
            buf.writeUtf(p.status());
            buf.writeVarInt(p.originX()); buf.writeVarInt(p.originY()); buf.writeVarInt(p.originZ());
            buf.writeUtf(p.dimensionId());
            buf.writeVarInt(p.containers().size());
            for (ContainerInfo c : p.containers()) {
                buf.writeVarInt(c.wx()); buf.writeVarInt(c.wy()); buf.writeVarInt(c.wz());
                buf.writeUtf(c.blockType());
                buf.writeBoolean(c.looted());
                buf.writeBoolean(c.ignored());
            }
            buf.writeBoolean(p.allowBlockEdit());
            buf.writeBoolean(p.allowExplosions());
            buf.writeBoolean(p.allowPvp());
            buf.writeVarInt(p.deathDropPercent());
        },
        buf -> {
            String instanceId   = buf.readUtf();
            String defId        = buf.readUtf();
            String defName      = buf.readUtf();
            String status       = buf.readUtf();
            int ox = buf.readVarInt(), oy = buf.readVarInt(), oz = buf.readVarInt();
            String dimId        = buf.readUtf();
            int count           = buf.readVarInt();
            List<ContainerInfo> list = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                list.add(new ContainerInfo(
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readUtf(), buf.readBoolean(), buf.readBoolean()
                ));
            }
            boolean abe = buf.readBoolean();
            boolean aex = buf.readBoolean();
            boolean apv = buf.readBoolean();
            int ddp     = buf.readVarInt();
            return new OpenInstanceEditorPayload(
                instanceId, defId, defName, status,
                ox, oy, oz, dimId, list,
                abe, aex, apv, ddp
            );
        }
    );

    @Override
    public Type<OpenInstanceEditorPayload> type() { return ID; }
}
