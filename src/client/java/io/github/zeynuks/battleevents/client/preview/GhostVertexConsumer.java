package io.github.zeynuks.battleevents.client.preview;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4fc;

/** Wraps a VertexConsumer and scales every vertex alpha by {@code ghostAlpha}. */
public class GhostVertexConsumer implements VertexConsumer {

    private final VertexConsumer wrapped;
    private final float ghostAlpha;

    public GhostVertexConsumer(VertexConsumer wrapped, float ghostAlpha) {
        this.wrapped    = wrapped;
        this.ghostAlpha = ghostAlpha;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        wrapped.addVertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        wrapped.setColor(r, g, b, (int) (a * ghostAlpha));
        return this;
    }

    @Override
    public VertexConsumer setColor(int argb) {
        return setColor((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, (argb >> 24) & 0xFF);
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        wrapped.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        wrapped.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        wrapped.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        wrapped.setNormal(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float lineWidth) {
        wrapped.setLineWidth(lineWidth);
        return this;
    }

    @Override
    public VertexConsumer addVertex(Matrix4fc matrix, float x, float y, float z) {
        wrapped.addVertex(matrix, x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setNormal(PoseStack.Pose pose, float x, float y, float z) {
        wrapped.setNormal(pose, x, y, z);
        return this;
    }
}
