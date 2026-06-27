package io.github.zeynuks.battleevents.client.preview;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.zeynuks.battleevents.Battleevents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class GhostRenderer {

    private GhostRenderer() {}

    private static final int FULL_BRIGHT = 0xF000F0;

    public static void register() {
        WorldRenderEvents.END_MAIN.register(context -> {
            PreviewSession session = PreviewSession.CURRENT;
            if (session == null || session.isEmpty()) return;

            PoseStack poseStack = context.matrices();
            MultiBufferSource consumers = context.consumers();

            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;

            Vec3 cam = mc.gameRenderer.getMainCamera().position();
            BlockRenderDispatcher blockRenderer = mc.getBlockRenderer();
            BlockPos origin = session.origin;

            // Use translucent moving-block render type — same terrain atlas, alpha blending enabled.
            RenderType ghostRenderType = ItemBlockRenderTypes.getMovingBlockRenderType(
                    Blocks.GLASS.defaultBlockState());
            float alpha = Battleevents.CONFIG != null ? Battleevents.CONFIG.ghostAlpha : 0.45f;
            VertexConsumer ghostBuffer = new GhostVertexConsumer(
                    consumers.getBuffer(ghostRenderType), alpha);

            for (PreviewSession.GhostBlock ghost : session.blocks) {
                BlockPos worldPos = ghost.worldPos(origin);
                BlockState state  = ghost.state();
                if (state.isAir()) continue;

                poseStack.pushPose();
                poseStack.translate(
                        worldPos.getX() - cam.x,
                        worldPos.getY() - cam.y,
                        worldPos.getZ() - cam.z
                );

                // Route all blocks to ghostBuffer regardless of their native render type.
                blockRenderer.renderSingleBlock(state, poseStack,
                        rt -> ghostBuffer, FULL_BRIGHT, OverlayTexture.NO_OVERLAY);

                poseStack.popPose();
            }

            if (consumers instanceof MultiBufferSource.BufferSource bs) {
                bs.endBatch(ghostRenderType);
            }
        });
    }
}
