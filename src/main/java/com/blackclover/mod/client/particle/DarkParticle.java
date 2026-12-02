package com.blackclover.mod.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** Particules de la magie des tenebres : eclats d'espace, voiles de fumee noire et filaments violets. */
public class DarkParticle extends TextureSheetParticle {
    public enum Style { SHARD, WISP, STREAK }

    private final Style style;
    private final float baseSize;
    private final float spin;

    protected DarkParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz,
                           SpriteSet sprites, Style style) {
        super(level, x, y, z, 0, 0, 0);
        this.style = style;
        this.pickSprite(sprites);
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.hasPhysics = false;
        this.roll = this.oRoll = random.nextFloat() * Mth.TWO_PI;
        this.spin = (random.nextFloat() - .5f) * .5f;
        switch (style) {
            case SHARD -> {
                this.gravity = .05f;
                this.friction = .90f;
                this.lifetime = 10 + random.nextInt(12);
                this.baseSize = .09f + random.nextFloat() * .15f;
            }
            case WISP -> {
                this.gravity = -.01f;
                this.friction = .86f;
                this.lifetime = 14 + random.nextInt(12);
                this.baseSize = .20f + random.nextFloat() * .22f;
                this.alpha = .7f;
            }
            default -> {
                this.gravity = 0;
                this.friction = .84f;
                this.lifetime = 6 + random.nextInt(6);
                this.baseSize = .13f;
            }
        }
        this.quadSize = baseSize;
    }

    @Override
    public void tick() {
        super.tick();
        float life = age / (float) lifetime;
        oRoll = roll;
        roll += style == Style.STREAK ? 0 : spin;
        switch (style) {
            case SHARD -> {
                alpha = life < .6f ? 1 : (1 - life) / .4f;
                quadSize = baseSize * (1 - .5f * life);
            }
            case WISP -> {
                alpha = .7f * (1 - life);
                quadSize = baseSize * (1 + .9f * life);
            }
            default -> {
                alpha = 1 - life;
                quadSize = baseSize * (1 - .6f * life);
            }
        }
    }

    @Override
    public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }

    /** Les bords violets doivent rester lisibles la nuit ; le noir ne depend pas de la lumiere. */
    @Override
    protected int getLightColor(float partialTick) { return 0xF000F0; }

    public record Provider(SpriteSet sprites, Style style) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new DarkParticle(level, x, y, z, vx, vy, vz, sprites, style);
        }
    }
}
