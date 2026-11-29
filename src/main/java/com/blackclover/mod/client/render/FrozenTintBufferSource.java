package com.blackclover.mod.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/** Désature et refroidit la couleur des entités figées. */
public record FrozenTintBufferSource(MultiBufferSource delegate) implements MultiBufferSource {
    @Override
    public VertexConsumer getBuffer(RenderType type) {
        return new FrozenTint(delegate.getBuffer(type));
    }

    private record FrozenTint(VertexConsumer d) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) { d.vertex(x, y, z); return this; }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            float gray = 0.30f * r + 0.59f * g + 0.11f * b;
            int sr = (int) (gray * 0.75f);
            int sg = Math.min(255, (int) (gray * 0.95f + 10));
            int sb = Math.min(255, (int) (gray * 1.05f + 17));
            d.color(sr, sg, sb, a);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) { d.uv(u, v); return this; }

        @Override
        public VertexConsumer overlayCoords(int u, int v) { d.overlayCoords(u, v); return this; }

        @Override
        public VertexConsumer uv2(int u, int v) { d.uv2(u, v); return this; }

        @Override
        public VertexConsumer normal(float x, float y, float z) { d.normal(x, y, z); return this; }

        @Override
        public void endVertex() { d.endVertex(); }

        @Override
        public void defaultColor(int r, int g, int b, int a) { d.defaultColor(r, g, b, a); }

        @Override
        public void unsetDefaultColor() { d.unsetDefaultColor(); }
    }
}
