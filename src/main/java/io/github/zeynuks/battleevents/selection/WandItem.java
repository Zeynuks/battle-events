package io.github.zeynuks.battleevents.selection;

import io.github.zeynuks.battleevents.preview.ServerPreviewManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

public class WandItem extends Item {

    public WandItem(Item.Properties properties) {
        super(properties);
    }

    /**
     * RMB in air (no block target):
     *  - When in place mode: start preview at look-vector position.
     *  - When preview is already shown: reposition it to look-vector position.
     *  - Otherwise: WandCursorMixin handles selection pos2 via C→S payload.
     */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;

        BlockPos airPos = lookVectorPos(sp);

        Optional<String> defId = SelectionManager.getAndClearPendingPlace(sp);
        if (defId.isPresent()) {
            ServerPreviewManager.startPreview(sp, defId.get(), airPos);
            return InteractionResult.SUCCESS;
        }

        if (ServerPreviewManager.has(sp)) {
            ServerPreviewManager.get(sp).ifPresent(prev ->
                ServerPreviewManager.startPreview(sp, prev.defId(), airPos));
            return InteractionResult.SUCCESS;
        }

        return InteractionResult.PASS;
    }

    private static BlockPos lookVectorPos(ServerPlayer player) {
        Vec3 eye  = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 tgt  = eye.add(look.scale(10.0));
        return BlockPos.containing(tgt.x, tgt.y, tgt.z);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.PASS;

        // Place mode (initial): first RMB sets origin and starts ghost preview; wand stays.
        Optional<String> defId = SelectionManager.getAndClearPendingPlace(player);
        if (defId.isPresent()) {
            ServerPreviewManager.startPreview(player, defId.get(), context.getClickedPos());
            return InteractionResult.SUCCESS;
        }

        // Preview-reposition mode: subsequent RMB clicks move the ghost origin.
        if (ServerPreviewManager.has(player)) {
            ServerPreviewManager.PreviewData preview = ServerPreviewManager.get(player).orElse(null);
            if (preview != null) {
                BlockPos newOrigin = context.getClickedPos();
                ServerPreviewManager.startPreview(player, preview.defId(), newOrigin);
                return InteractionResult.SUCCESS;
            }
        }

        // Selection mode: RMB sets pos2.
        SelectionManager.setPos2(player, context.getClickedPos());
        return InteractionResult.SUCCESS;
    }
}
