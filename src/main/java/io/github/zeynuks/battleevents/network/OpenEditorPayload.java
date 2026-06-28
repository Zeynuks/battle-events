package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Server → client: open the event editor GUI. */
public record OpenEditorPayload(
        String defId,
        String defName,
        String defStartMessage,
        String defCountdownMessage,
        String defDefaultMessage,
        String defCompletionMessage,
        int originX, int originY, int originZ,
        String dimensionId,
        List<ContainerInfo> containers,
        boolean defAllowBlockEdit,
        boolean defAllowExplosions,
        boolean defAllowPvp,
        int defDeathDropPercent
) implements CustomPacketPayload {

    public record ContainerInfo(int rx, int ry, int rz, String blockType, String message, boolean ignored) {}

    public static final CustomPacketPayload.Type<OpenEditorPayload> ID =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("battleevents", "open_editor"));

    public static final StreamCodec<FriendlyByteBuf, OpenEditorPayload> CODEC = new StreamCodec<>() {
        @Override
        public OpenEditorPayload decode(FriendlyByteBuf buf) {
            String defId          = buf.readUtf();
            String defName        = buf.readUtf();
            String startMsg       = buf.readUtf();
            String countdownMsg   = buf.readUtf();
            String defaultMsg     = buf.readUtf();
            String completionMsg  = buf.readUtf();
            int ox = buf.readVarInt(), oy = buf.readVarInt(), oz = buf.readVarInt();
            String dimId          = buf.readUtf();
            int count             = buf.readVarInt();
            List<ContainerInfo> list = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int rx = buf.readVarInt(), ry = buf.readVarInt(), rz = buf.readVarInt();
                String blockType = buf.readUtf();
                String message   = buf.readUtf();
                boolean ignored  = buf.readBoolean();
                list.add(new ContainerInfo(rx, ry, rz, blockType, message, ignored));
            }
            boolean allowBlockEdit  = buf.readBoolean();
            boolean allowExplosions = buf.readBoolean();
            boolean allowPvp        = buf.readBoolean();
            int deathDropPercent    = buf.readVarInt();
            return new OpenEditorPayload(defId, defName, startMsg, countdownMsg, defaultMsg, completionMsg,
                ox, oy, oz, dimId, list,
                allowBlockEdit, allowExplosions, allowPvp, deathDropPercent);
        }

        @Override
        public void encode(FriendlyByteBuf buf, OpenEditorPayload p) {
            buf.writeUtf(p.defId());
            buf.writeUtf(p.defName());
            buf.writeUtf(p.defStartMessage()      != null ? p.defStartMessage()      : "");
            buf.writeUtf(p.defCountdownMessage()  != null ? p.defCountdownMessage()  : "");
            buf.writeUtf(p.defDefaultMessage()    != null ? p.defDefaultMessage()    : "");
            buf.writeUtf(p.defCompletionMessage() != null ? p.defCompletionMessage() : "");
            buf.writeVarInt(p.originX()); buf.writeVarInt(p.originY()); buf.writeVarInt(p.originZ());
            buf.writeUtf(p.dimensionId());
            buf.writeVarInt(p.containers().size());
            for (ContainerInfo ci : p.containers()) {
                buf.writeVarInt(ci.rx()); buf.writeVarInt(ci.ry()); buf.writeVarInt(ci.rz());
                buf.writeUtf(ci.blockType());
                buf.writeUtf(ci.message() != null ? ci.message() : "");
                buf.writeBoolean(ci.ignored());
            }
            buf.writeBoolean(p.defAllowBlockEdit());
            buf.writeBoolean(p.defAllowExplosions());
            buf.writeBoolean(p.defAllowPvp());
            buf.writeVarInt(p.defDeathDropPercent());
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return ID; }
}
