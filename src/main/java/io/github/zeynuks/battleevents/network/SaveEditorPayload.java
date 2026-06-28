package io.github.zeynuks.battleevents.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Client → server: save editor results. */
public record SaveEditorPayload(
        String defId,
        String defName,
        String startMessage,
        String countdownMessage,
        String defDefaultMessage,
        String completionMessage,
        List<String> containerMessages,
        List<Boolean> ignoredContainers,
        boolean allowBlockEdit,
        boolean allowExplosions,
        boolean allowPvp,
        int deathDropPercent,
        boolean returnToList
) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SaveEditorPayload> ID =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("battleevents", "save_editor"));

    public static final StreamCodec<FriendlyByteBuf, SaveEditorPayload> CODEC = new StreamCodec<>() {
        @Override
        public SaveEditorPayload decode(FriendlyByteBuf buf) {
            String defId            = buf.readUtf();
            String defName          = buf.readUtf();
            String startMsg         = buf.readUtf();
            String countdownMsg     = buf.readUtf();
            String defaultMsg       = buf.readUtf();
            String completionMsg    = buf.readUtf();
            int count               = buf.readVarInt();
            List<String> msgs       = new ArrayList<>(count);
            for (int i = 0; i < count; i++) msgs.add(buf.readUtf());
            List<Boolean> ignored   = new ArrayList<>(count);
            for (int i = 0; i < count; i++) ignored.add(buf.readBoolean());
            boolean allowBlockEdit  = buf.readBoolean();
            boolean allowExplosions = buf.readBoolean();
            boolean allowPvp        = buf.readBoolean();
            int deathDropPercent    = buf.readVarInt();
            boolean returnToList    = buf.readBoolean();
            return new SaveEditorPayload(defId, defName, startMsg, countdownMsg, defaultMsg, completionMsg,
                msgs, ignored, allowBlockEdit, allowExplosions, allowPvp, deathDropPercent, returnToList);
        }

        @Override
        public void encode(FriendlyByteBuf buf, SaveEditorPayload p) {
            buf.writeUtf(p.defId());
            buf.writeUtf(p.defName()              != null ? p.defName()              : "");
            buf.writeUtf(p.startMessage()         != null ? p.startMessage()         : "");
            buf.writeUtf(p.countdownMessage()     != null ? p.countdownMessage()     : "");
            buf.writeUtf(p.defDefaultMessage()    != null ? p.defDefaultMessage()    : "");
            buf.writeUtf(p.completionMessage()    != null ? p.completionMessage()    : "");
            buf.writeVarInt(p.containerMessages().size());
            for (String m : p.containerMessages()) buf.writeUtf(m != null ? m : "");
            List<Boolean> ignored = p.ignoredContainers();
            for (int i = 0; i < p.containerMessages().size(); i++) {
                buf.writeBoolean(i < ignored.size() && Boolean.TRUE.equals(ignored.get(i)));
            }
            buf.writeBoolean(p.allowBlockEdit());
            buf.writeBoolean(p.allowExplosions());
            buf.writeBoolean(p.allowPvp());
            buf.writeVarInt(p.deathDropPercent());
            buf.writeBoolean(p.returnToList());
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return ID; }
}
