package com.blackclover.mod.magic.element;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * Elements des mages sans nom (docs/gameplay/PROGRESSION.md, section 7). Un element est une ligne de reglages : couleur,
 * vitesse du projectile, force, delai de la zone. Les deux sorts de {@link ElementMagic} sont les memes pour tous.
 * L'identifiant est enregistre dans les sauvegardes : ne pas le renommer.
 */
public enum Element {
    /** Brule un court instant. */
    FIRE(0xFF6A1E, 0xFFE27A, .95, 0, .85f, 18),
    /** Repousse et eteint. */
    WATER(0x2F7BE0, 0xBFE6FF, .85, .012, 1, 20),
    /** Rapide et faible, souleve la cible. */
    WIND(0x7FDCA4, 0xF0FFF4, 1.15, 0, .85f, 16),
    /** Lourd et lent, entrave les pas. */
    EARTH(0x9A7448, 0xE2C796, .75, .02, 1.2f, 22),
    /** Ralentit nettement. */
    ICE(0x63BDF0, 0xEAFBFF, .9, 0, .9f, 20),
    /** Le plus rapide, fige un instant. */
    LIGHTNING(0xFFD93B, 0xFFFBE0, 1.5, 0, 1, 14);

    private final int color, pale, fieldDelay;
    private final double speed, gravity;
    private final float force;

    Element(int color, int pale, double speed, double gravity, float force, int fieldDelay) {
        this.color = color;
        this.pale = pale;
        this.speed = speed;
        this.gravity = gravity;
        this.force = force;
        this.fieldDelay = fieldDelay;
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    /** Attribut magique de l'element, distinct des magies de personnage ({@code blackclover:element_fire}). */
    public ResourceLocation magicId() { return ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "element_" + id()); }
    public int color() { return color; }
    /** Teinte claire des coeurs et des liseres. */
    public int pale() { return pale; }
    /** Vitesse du projectile, en blocs par tick. */
    public double speed() { return speed; }
    /** Chute du projectile a chaque tick. */
    public double gravity() { return gravity; }
    /** Multiplicateur de degats. */
    public float force() { return force; }
    /** Ticks entre l'anneau d'annonce au sol et la frappe de la zone : le temps d'en sortir. */
    public int fieldDelay() { return fieldDelay; }

    public static Element fromId(String id) {
        for (Element element : values()) if (element.id().equals(id)) return element;
        return null;
    }

    public ParticleOptions trail() {
        return switch (this) {
            case FIRE -> ParticleTypes.FLAME;
            case WATER -> ParticleTypes.SPLASH;
            case WIND -> ParticleTypes.CLOUD;
            case EARTH -> new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState());
            case ICE -> ParticleTypes.SNOWFLAKE;
            case LIGHTNING -> ParticleTypes.ELECTRIC_SPARK;
        };
    }

    public SoundEvent castSound() {
        return switch (this) {
            case FIRE -> SoundEvents.BLAZE_SHOOT;
            case WATER -> SoundEvents.PLAYER_SPLASH;
            case WIND -> SoundEvents.PHANTOM_FLAP;
            case EARTH -> SoundEvents.ROOTED_DIRT_BREAK;
            case ICE -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case LIGHTNING -> SoundEvents.TRIDENT_THROW;
        };
    }

    public SoundEvent hitSound() {
        return switch (this) {
            case FIRE -> SoundEvents.FIRECHARGE_USE;
            case WATER -> SoundEvents.PLAYER_SPLASH_HIGH_SPEED;
            case WIND -> SoundEvents.PLAYER_ATTACK_SWEEP;
            case EARTH -> SoundEvents.DEEPSLATE_BREAK;
            case ICE -> SoundEvents.GLASS_BREAK;
            case LIGHTNING -> SoundEvents.TRIDENT_THUNDER;
        };
    }

    /**
     * Ce que l'element laisse sur une cible touchee. {@code field} : version longue de la zone. Les entraves suivent
     * l'ecart de rang, comme tous les controles ({@link RpgStats#controlTicks}).
     */
    public void mark(Entity caster, LivingEntity target, Vec3 from, boolean field) {
        switch (this) {
            case FIRE -> target.setSecondsOnFire(field ? 3 : 1);
            case WATER -> {
                target.clearFire();
                push(target, from, field ? .55 : .35, field ? .35 : .1);
            }
            case WIND -> push(target, from, field ? .25 : .5, field ? .62 : .16);
            case EARTH -> {
                if (field) push(target, from, 0, .3);
                slow(caster, target, field ? 2 : 0, field ? 45 : 20);
            }
            case ICE -> {
                slow(caster, target, field ? 3 : 1, field ? 40 : 25);
                // Givre a l'ecran, sous le seuil ou le jeu blesse une cible gelee.
                target.setTicksFrozen(Math.max(target.getTicksFrozen(), Math.min(field ? 110 : 60, target.getTicksRequiredToFreeze() - 10)));
            }
            case LIGHTNING -> slow(caster, target, 5, field ? 14 : 6);
        }
    }

    private static void slow(Entity caster, LivingEntity target, int amplifier, int ticks) {
        int real = caster instanceof LivingEntity living ? RpgStats.controlTicks(living, target, ticks) : ticks;
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, real, amplifier, false, false, true));
    }

    private static void push(LivingEntity target, Vec3 from, double strength, double lift) {
        Vec3 away = target.position().subtract(from).multiply(1, 0, 1);
        away = away.lengthSqr() < 1e-4 ? Vec3.ZERO : away.normalize().scale(strength);
        double held = 1 - target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
        if (held <= 0) return;
        target.setDeltaMovement(target.getDeltaMovement().add(away.x * held, lift * held, away.z * held));
        target.hurtMarked = true;
    }
}
