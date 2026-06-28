package io.github.zeynuks.battleevents.client.highlight;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Draws a persistent yellow wireframe outline around a single block, visible through walls.
 * Uses a custom RenderType with DepthTestFunction.NO_DEPTH_TEST so the lines are always on top.
 */
public final class ContainerHighlight {

    private ContainerHighlight() {}

    /** World-space block position to outline, or null when inactive. */
    public static BlockPos highlighted = null;

    // Slightly expanded unit cube so the outline doesn't z-fight with the block surface.
    private static final VoxelShape BOX =
            Shapes.create(-0.002, -0.002, -0.002, 1.002, 1.002, 1.002);

    private static final int   ARGB_YELLOW     = 0xFFFFFF00;
    private static final int   ARGB_YELLOW_DIM = 0x55FFFF00; // semi-transparent for the "through wall" tint
    private static final float LINE_WIDTH       = 2.5f;

    /** Custom pipeline: same shader as vanilla LINES but depth test always passes. */
    private static final RenderPipeline PIPELINE_NO_DEPTH = RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("battleevents", "lines_no_depth"))
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withBlend(BlendFunction.TRANSLUCENT)
            .build();

    private static final RenderType LINES_NO_DEPTH = RenderType.create(
            "battleevents_lines_no_depth",
            RenderSetup.builder(PIPELINE_NO_DEPTH).createRenderSetup());

    public static void register() {
        WorldRenderEvents.END_MAIN.register(ctx -> {
            if (highlighted == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;

            MultiBufferSource consumers = ctx.consumers();
            if (consumers == null) return;

            Vec3 cam = mc.gameRenderer.getMainCamera().position();
            BlockPos pos = highlighted;
            double dx = pos.getX() - cam.x;
            double dy = pos.getY() - cam.y;
            double dz = pos.getZ() - cam.z;

            // Pass 1: normal depth test — solid yellow where visible
            ShapeRenderer.renderShape(ctx.matrices(), consumers.getBuffer(RenderTypes.LINES),
                    BOX, dx, dy, dz, ARGB_YELLOW, LINE_WIDTH);
            if (consumers instanceof MultiBufferSource.BufferSource bs) bs.endBatch(RenderTypes.LINES);

            // Pass 2: no depth test — dim yellow through walls
            ShapeRenderer.renderShape(ctx.matrices(), consumers.getBuffer(LINES_NO_DEPTH),
                    BOX, dx, dy, dz, ARGB_YELLOW_DIM, LINE_WIDTH);
            if (consumers instanceof MultiBufferSource.BufferSource bs) bs.endBatch(LINES_NO_DEPTH);
        });
    }
}
