package io.github.zeynuks.battleevents.client.highlight;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Draws a persistent yellow wireframe outline around a single block.
 * Uses ShapeRenderer + RenderTypes.LINES in WorldRenderEvents.END_MAIN,
 * which is the same render stage used by GhostRenderer and is compatible
 * with Iris shaders (lines are handled by Iris's forward-pass line program).
 */
public final class ContainerHighlight {

    private ContainerHighlight() {}

    /** World-space block position to outline, or null when inactive. */
    public static BlockPos highlighted = null;

    // Slightly expanded unit cube so the outline doesn't z-fight with the block surface.
    private static final VoxelShape BOX =
            Shapes.create(-0.002, -0.002, -0.002, 1.002, 1.002, 1.002);

    // Opaque yellow in ARGB: A=0xFF, R=0xFF, G=0xFF, B=0x00
    private static final int ARGB_YELLOW = 0xFFFFFF00;
    private static final float LINE_WIDTH = 2.5f;

    public static void register() {
        WorldRenderEvents.END_MAIN.register(ctx -> {
            if (highlighted == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;

            MultiBufferSource consumers = ctx.consumers();
            if (consumers == null) return;

            Vec3 cam = mc.gameRenderer.getMainCamera().position();
            BlockPos pos = highlighted;

            ShapeRenderer.renderShape(
                    ctx.matrices(),
                    consumers.getBuffer(RenderTypes.LINES),
                    BOX,
                    pos.getX() - cam.x,
                    pos.getY() - cam.y,
                    pos.getZ() - cam.z,
                    ARGB_YELLOW,
                    LINE_WIDTH);

            if (consumers instanceof MultiBufferSource.BufferSource bs) {
                bs.endBatch(RenderTypes.LINES);
            }
        });
    }
}
