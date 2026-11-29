package com.blackclover.mod.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** Particules de la Magie du Temps : éclats cyan, traînées et poussière de vieillissement. */
public class TimeParticle extends TextureSheetParticle {
    public enum Style { SPARK, STREAK, DUST, CHRONO_STREAK, CHRONO_FRAGMENT }

    private final Style style;
    private final float baseSize;
    private final float phase;

    protected TimeParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites, Style style) {
        super(level, x, y, z, 0, 0, 0);
        this.style = style;
        this.pickSprite(sprites);
        this.phase = random.nextFloat() * Mth.TWO_PI;
        switch (style) {
            case SPARK -> {
                // Eclat immobile : « arrete dans le temps »
                this.xd = vx * 0.05; this.yd = vy * 0.05; this.zd = vz * 0.05;
                this.gravity = 0;
                this.friction = 0.6f;
                this.lifetime = 30 + random.nextInt(25);
                this.baseSize = 0.06f + random.nextFloat() * 0.06f;
                if (random.nextFloat() < 0.35f) setColor(1f, 1f, 1f);
                else setColor(0.42f, 0.77f + random.nextFloat() * 0.17f, 1f);
            }
            case STREAK -> {
                this.xd = vx; this.yd = vy; this.zd = vz;
                this.gravity = 0;
                this.friction = 0.82f;
                this.lifetime = 8 + random.nextInt(6);
                this.baseSize = 0.14f;
                setColor(0.42f, 0.84f, 1f);
            }
            case CHRONO_STREAK, CHRONO_FRAGMENT -> {
                boolean fragment = style == Style.CHRONO_FRAGMENT;
                this.xd = vx; this.yd = vy; this.zd = vz;
                this.gravity = fragment ? 0.075f : 0;
                this.friction = fragment ? 0.90f : 0.77f;
                this.lifetime = fragment ? 14 + random.nextInt(14) : 7 + random.nextInt(7);
                this.baseSize = fragment ? 0.09f + random.nextFloat() * 0.12f : 0.20f;
                if (random.nextFloat() < 0.25f) setColor(0.9f, 0.98f, 1f);
                else setColor(0.22f, 0.55f + random.nextFloat() * 0.42f, 1f);
                this.roll = this.oRoll = phase;
            }
            default -> {
                this.xd = vx + (random.nextFloat() - 0.5) * 0.02;
                this.yd = vy + 0.01;
                this.zd = vz + (random.nextFloat() - 0.5) * 0.02;
                this.gravity = 0.03f;
                this.friction = 0.92f;
                this.lifetime = 25 + random.nextInt(20);
                this.baseSize = 0.08f + random.nextFloat() * 0.06f;
                float g = 0.45f + random.nextFloat() * 0.2f;
                setColor(g * 0.86f, g, g * 1.20f);
            }
        }
        this.hasPhysics = style == Style.DUST;
        this.quadSize = baseSize;
    }

    @Override
    public void tick() {
        super.tick();
        float life = age / (float) lifetime;
        switch (style) {
            case SPARK -> {
                // Scintille sur place
                alpha = (0.55f + 0.45f * Mth.sin(age * 0.5f + phase)) * (life > 0.75f ? (1 - life) * 4 : 1);
                quadSize = baseSize * (0.8f + 0.2f * Mth.sin(age * 0.3f + phase));
            }
            case STREAK, CHRONO_STREAK, CHRONO_FRAGMENT -> {
                alpha = 1 - life;
                quadSize = baseSize * (1 - life * 0.7f);
                if (style == Style.CHRONO_FRAGMENT) {
                    oRoll = roll;
                    roll += 0.16f;
                }
            }
            default -> alpha = 0.9f * (1 - life);
        }
    }

    @Override
    public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }

    @Override
    protected int getLightColor(float partialTick) {
        return style == Style.DUST ? super.getLightColor(partialTick) : 0xF000F0;
    }

    public record Provider(SpriteSet sprites, Style style) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new TimeParticle(level, x, y, z, vx, vy, vz, sprites, style);
        }
    }
}
