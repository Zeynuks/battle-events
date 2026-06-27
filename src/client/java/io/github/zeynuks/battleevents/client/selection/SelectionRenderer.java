package io.github.zeynuks.battleevents.client.selection;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class SelectionRenderer {

    private SelectionRenderer() {}

    private static final float LINE_WIDTH = 2.0f;

    public static void register() {
        WorldRenderEvents.END_MAIN.register(context -> {
            BlockPos pos1 = SelectionSession.pos1;
            if (pos1 == null) return;

            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) return;

            MultiBufferSource consumers = context.consumers();
            if (consumers == null) return;

            BlockPos cursor = getCursorPos(mc);
            Vec3 cam = mc.gameRenderer.getMainCamera().position();
            PoseStack poseStack = context.matrices();

            // ── Main selection box (yellow) ───────────────────────────────
            float x0 = (float)(Math.min(pos1.getX(), cursor.getX()) - cam.x);
            float y0 = (float)(Math.min(pos1.getY(), cursor.getY()) - cam.y);
            float z0 = (float)(Math.min(pos1.getZ(), cursor.getZ()) - cam.z);
            float x1 = (float)(Math.max(pos1.getX(), cursor.getX()) + 1 - cam.x);
            float y1 = (float)(Math.max(pos1.getY(), cursor.getY()) + 1 - cam.y);
            float z1 = (float)(Math.max(pos1.getZ(), cursor.getZ()) + 1 - cam.z);

            poseStack.pushPose();
            VertexConsumer lines = consumers.getBuffer(RenderTypes.LINES);
            drawBox(lines, poseStack, x0, y0, z0, x1, y1, z1, 1f, 1f, 0f, 1f);

            // ── Pos1 marker (orange) ───────────────────────────────────────
            float p1x = (float)(pos1.getX() - cam.x);
            float p1y = (float)(pos1.getY() - cam.y);
            float p1z = (float)(pos1.getZ() - cam.z);
            drawBox(lines, poseStack,
                    p1x + 0.1f, p1y + 0.1f, p1z + 0.1f,
                    p1x + 0.9f, p1y + 0.9f, p1z + 0.9f,
                    1f, 0.5f, 0f, 1f);

            // ── Cursor / pos2 marker (cyan) ────────────────────────────────
            float cx = (float)(cursor.getX() - cam.x);
            float cy = (float)(cursor.getY() - cam.y);
            float cz = (float)(cursor.getZ() - cam.z);
            drawBox(lines, poseStack,
                    cx + 0.05f, cy + 0.05f, cz + 0.05f,
                    cx + 0.95f, cy + 0.95f, cz + 0.95f,
                    0f, 1f, 0.8f, 1f);

            poseStack.popPose();

            if (consumers instanceof MultiBufferSource.BufferSource bs) {
                bs.endBatch(RenderTypes.LINES);
            }
        });
    }

    /** Returns the block the crosshair is pointing at, or the block at airDepth along the look vector. */
    public static BlockPos getCursorPos(Minecraft mc) {
        HitResult hit = mc.hitResult;
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            return blockHit.getBlockPos();
        }
        Vec3 eye  = mc.player.getEyePosition();
        Vec3 look = mc.player.getLookAngle();
        Vec3 tgt  = eye.add(look.scale(SelectionSession.airDepth));
        return BlockPos.containing(tgt.x, tgt.y, tgt.z);
    }

    // ── Rendering helpers ─────────────────────────────────────────────────

    private static void drawBox(VertexConsumer buf, PoseStack ps,
                                 float x0, float y0, float z0,
                                 float x1, float y1, float z1,
                                 float r, float g, float b, float a) {
        PoseStack.Pose pose = ps.last();
        line(buf, pose, x0, y0, z0, x1, y0, z0, r, g, b, a, 1, 0, 0);
        line(buf, pose, x0, y1, z0, x1, y1, z0, r, g, b, a, 1, 0, 0);
        line(buf, pose, x0, y0, z1, x1, y0, z1, r, g, b, a, 1, 0, 0);
        line(buf, pose, x0, y1, z1, x1, y1, z1, r, g, b, a, 1, 0, 0);
        line(buf, pose, x0, y0, z0, x0, y1, z0, r, g, b, a, 0, 1, 0);
        line(buf, pose, x1, y0, z0, x1, y1, z0, r, g, b, a, 0, 1, 0);
        line(buf, pose, x0, y0, z1, x0, y1, z1, r, g, b, a, 0, 1, 0);
        line(buf, pose, x1, y0, z1, x1, y1, z1, r, g, b, a, 0, 1, 0);
        line(buf, pose, x0, y0, z0, x0, y0, z1, r, g, b, a, 0, 0, 1);
        line(buf, pose, x1, y0, z0, x1, y0, z1, r, g, b, a, 0, 0, 1);
        line(buf, pose, x0, y1, z0, x0, y1, z1, r, g, b, a, 0, 0, 1);
        line(buf, pose, x1, y1, z0, x1, y1, z1, r, g, b, a, 0, 0, 1);
    }

    private static void line(VertexConsumer buf, PoseStack.Pose pose,
                              float ax, float ay, float az,
                              float bx, float by, float bz,
                              float r, float g, float b, float a,
                              float nx, float ny, float nz) {
        buf.addVertex(pose, ax, ay, az).setColor(r, g, b, a).setNormal(pose, nx, ny, nz).setLineWidth(LINE_WIDTH);
        buf.addVertex(pose, bx, by, bz).setColor(r, g, b, a).setNormal(pose, nx, ny, nz).setLineWidth(LINE_WIDTH);
    }
}
