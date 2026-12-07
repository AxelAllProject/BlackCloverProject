package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.render.DarkEffectRenderer;
import com.blackclover.mod.client.render.DarkShapes;
import com.blackclover.mod.client.render.DarkShapes.Pass;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Effets client de la magie des tenebres. Chaque instant ({@link DarkCue}) est decide par le serveur :
 * rien ici ne calcule une cible, un degat ou une reussite.
 *
 * <p>Deux couches. Les formes ({@link DarkShapes}) portent toute la lecture et restent affichees avec
 * les particules au minimum ; les particules ne font que l'habiller, sous un budget par tick.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class DarkFx {
    /** Position de la pointe de la lame, quand le rendu du lanceur la connait. Peut rendre null. */
    @FunctionalInterface
    public interface BladeLocator {
        Vec3 tip(LivingEntity caster, float partialTick);

        /** Garde de la lame, la ou elle sort de la poignee ; null si ce rendu ne la connait pas. */
        default Vec3 base(LivingEntity caster, float partialTick) { return null; }

        /** Epaule du bras qui tient le sabre ; null si ce rendu ne la connait pas. */
        default Vec3 shoulder(LivingEntity caster, float partialTick) { return null; }
    }

    private static final int MAX_EFFECTS = 96;
    private static final int PARTICLES_PER_TICK = 160;
    private static final int MAX_SENSED = 32;
    private static final int SENSE_TICKS = 14;
    private static final double VIEW = 128;
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);

    private static final List<Fx> EFFECTS = new ArrayList<>();
    private static final Map<Integer, Integer> SENSED = new HashMap<>();
    private static BladeLocator blade = (caster, partialTick) -> null;
    private static ClientLevel level;
    private static int budget;
    private static double density;

    private DarkFx() {}

    /** A brancher par le rendu du lanceur ; sans lui, la pointe est estimee d'apres le regard. */
    public static void setBladeLocator(BladeLocator locator) { blade = locator; }

    // ---------------------------------------------------------------- entrees

    public static void play(DarkCue cue, int ownerId, Vec3 start, Vec3 end, int ticks, float value) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        enter(mc.level);
        Vec3 delta = end.subtract(start);
        Vec3 heading = delta.lengthSqr() < 1e-6 ? Z : delta.normalize();
        switch (cue) {
            case SLASH_WINDUP -> {
                add(new Gather(ownerId, Group.WINDUP, ticks, .55f, .10f, 0, Focus.TIP));
                sound(at(ownerId), SoundEvents.ARMOR_EQUIP_NETHERITE, .6f, .6f);
            }
            case SLASH_WAVE -> {
                drop(ownerId, Group.WINDUP);
                add(new Wave(start, heading, delta.length()));
                Vec3 side = level(heading);
                add(new Swing(start.subtract(heading.scale(.9)), heading, side, -1.5f, 1.35f, 2.3f, .9f, 6));
                sound(start, SoundEvents.TRIDENT_RIPTIDE_1, .9f, .55f);
                sound(start, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, .5f);
                screen(start, 14, .9f, 5, 0, 0);
            }
            case HIT -> hit(start, heading, value);
            case WALL -> {
                add(new Gash(start, heading, value));
                burst(start, heading.scale(-.25), count(8 * value), .22);
                sound(start, SoundEvents.DEEPSLATE_BREAK, .9f, .55f);
                screen(start, 16, .7f * value, 6, 0, 0);
            }
            case THRUST_WINDUP -> {
                add(new Gather(ownerId, Group.WINDUP, ticks, .5f, .16f, .13f, Focus.ARM));
                sound(at(ownerId), SoundEvents.BEACON_DEACTIVATE, .7f, 1.7f);
            }
            case THRUST -> {
                drop(ownerId, Group.WINDUP);
                boolean landed = value > 0;
                // L'estoc tire la decharge de la pointe de la lame ; a la premiere personne, de l'oeil. La ruee peut
                // avoir porte le lanceur plus loin a l'ecran que sur le serveur : la pointe reste valable tant
                // qu'elle est proche et en deca de l'arrivee.
                Vec3 muzzle = firstPerson(entity(ownerId)) ? start : tip(ownerId, 1);
                if (muzzle.distanceToSqr(start) > 36 || end.subtract(muzzle).dot(heading) < 1) muzzle = start;
                add(new Column(ownerId, muzzle, end, landed ? 1.2f : .35f, landed ? 10 : 5));
                sound(start, SoundEvents.TRIDENT_THROW, 1f, .5f);
                if (landed) {
                    burst(end, heading.scale(.3), count(10), .3);
                    sound(start, SoundEvents.GENERIC_EXPLODE, 1.1f, .6f);
                    sound(start, SoundEvents.ANVIL_LAND, .5f, .5f);
                    screen(start, 26, 2.8f, 10, 0, 4);
                } else screen(start, 10, .6f, 4, 0, 0);
            }
            case KI_STANCE -> {
                add(new Stance(ownerId, ticks, Math.round(value)));
                sound(at(ownerId), SoundEvents.SOUL_ESCAPE, 1f, .6f);
            }
            case KI_DODGE -> {
                Entity owner = entity(ownerId);
                if (owner != null) add(new Ghost(start, owner instanceof LivingEntity living ? living.yBodyRot : owner.getYRot(), owner.getBbHeight()));
                wisps(start.add(0, 1, 0), count(8), .5);
                boolean over = value < .5f;
                for (Fx fx : EFFECTS) if (fx instanceof Stance stance && fx.owner == ownerId) stance.charges = Math.round(value);
                if (over) drop(ownerId, Group.KI);
                sound(start, SoundEvents.ENDERMAN_TELEPORT, .35f, 1.7f);
            }
            case KI_RIPOSTE -> {
                Vec3 side = level(heading);
                add(new Swing(start.subtract(heading.scale(.5)), heading, side.add(0, -.8, 0).normalize(), -1.1f, 1.1f, 1.9f, .5f, 5));
                hit(end, heading, .6f);
                sound(start, SoundEvents.PLAYER_ATTACK_SWEEP, .9f, .8f);
            }
            case KI_END -> drop(ownerId, Group.KI);
            case HOLE_OPEN -> {
                add(new Hole(ownerId, start, ticks));
                sound(start, SoundEvents.BEACON_ACTIVATE, 1.2f, .5f);
            }
            case HOLE_IMPLODE -> {
                drop(ownerId, Group.HOLE);
                add(new Shock(start, value, 9, true));
                burst(start, Vec3.ZERO, count(26), .45);
                wisps(start, count(16), value * .4);
                sound(start, SoundEvents.GENERIC_EXPLODE, 1.6f, .5f);
                sound(start, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 1.2f, .6f);
                screen(start, 30, 2.4f, 12, 0, 3);
            }
            case MOON_WINDUP -> {
                add(new Gather(ownerId, Group.MOON, ticks, 2.4f, .5f, .9f, Focus.MOON));
                sound(at(ownerId), SoundEvents.WARDEN_HEARTBEAT, 1.4f, .6f);
            }
            case MOON_RISE -> {
                drop(ownerId, Group.MOON);
                Vec3 feet = at(ownerId);
                add(new Shock(feet.add(0, .1, 0), 12, 14, false));
                add(new Shock(feet.add(0, DarkEffectRenderer.MOON_HEIGHT, 0), 4, 10, true));
                sound(feet, SoundEvents.WARDEN_SONIC_BOOM, .7f, .5f);
                screen(feet, 30, 1.6f, 14, 0, 2);
            }
            case MOON_ABSORB -> {
                add(new Filament(ownerId, start));
                burst(start, Vec3.ZERO, count(3), .1);
                sound(start, SoundEvents.SOUL_ESCAPE, .8f, 1.3f);
            }
            case MOON_FAIL -> {
                drop(ownerId, Group.MOON);
                wisps(at(ownerId).add(0, 2.5, 0), count(10), .6);
            }
            case DIM_CHARGE -> {
                add(new Veil(ownerId, ticks, value));
                sound(at(ownerId), SoundEvents.RESPAWN_ANCHOR_CHARGE, .9f, .5f);
            }
            case DIM_RELEASE -> {
                drop(ownerId, Group.CHARGE);
                add(new Thread(ownerId, heading, (float) delta.length(), ticks));
                sound(start, SoundEvents.BEACON_DEACTIVATE, 1f, .5f);
            }
            case DIM_CUT -> {
                drop(ownerId, Group.CHARGE);
                add(new Rift(start, end, ticks));
                Vec3 rise = level(heading).cross(heading).normalize();
                add(new Swing(start, heading, rise, 1.9f, -1.1f, 2.8f, 1.3f, 7));
                scatter(start, end, rise, count(34));
                sound(start, SoundEvents.TRIDENT_THUNDER, 1.5f, .55f);
                sound(start, SoundEvents.WARDEN_SONIC_BOOM, 1.1f, .7f);
                screen(nearest(start, end), 40, 3.4f, 12, .28f, 5);
            }
            case DIM_CLOSE -> {
                EFFECTS.removeIf(fx -> fx instanceof Rift rift && rift.from.distanceToSqr(start) < 1);
                add(new Snap(start, end));
                scatter(start, end, Y, count(20));
                Vec3 near = nearest(start, end);
                sound(near, SoundEvents.ANVIL_LAND, .9f, .5f);
                sound(near, SoundEvents.GENERIC_EXPLODE, 1.5f, .75f);
                screen(near, 40, 4.2f, 14, .40f, 4);
            }
            case DIM_CANCEL -> {
                drop(ownerId, Group.CHARGE);
                wisps(at(ownerId).add(0, 1.8, 0), count(8), .5);
            }
            case CLEAR -> {
                EFFECTS.removeIf(fx -> fx.owner == ownerId && fx.group != Group.NONE);
                if (mc.player.getId() == ownerId) SENSED.clear();
            }
        }
    }

    /** Etres percus par le ki, choisis par le serveur et envoyes au seul lanceur toutes les 10 ticks. */
    public static void sense(int[] ids) {
        if (Minecraft.getInstance().level == null) return;
        enter(Minecraft.getInstance().level);
        for (int i = 0; i < Math.min(ids.length, MAX_SENSED); i++) SENSED.put(ids[i], SENSE_TICKS);
    }

    /** Appele a chaque image par le rendu de la Lune : l'ombre vit et meurt avec l'entite. */
    public static void keepMoon(int moonId, int ownerId, Vec3 center) {
        if (Minecraft.getInstance().level == null) return;
        enter(Minecraft.getInstance().level);
        for (Fx fx : EFFECTS) {
            if (fx instanceof Moon moon && moon.moonId == moonId) {
                moon.center = center;
                moon.keep = 3;
                return;
            }
        }
        add(new Moon(moonId, ownerId, center));
    }

    public static boolean visible() {
        return Minecraft.getInstance().level == level && (!EFFECTS.isEmpty() || !SENSED.isEmpty());
    }

    public static void draw(DarkShapes shapes, float partialTick) {
        for (Fx fx : EFFECTS) {
            if (fx.where(partialTick).distanceToSqr(shapes.camera()) < VIEW * VIEW) fx.draw(shapes, fx.age + partialTick, partialTick);
        }
        for (Map.Entry<Integer, Integer> sensed : SENSED.entrySet()) aura(shapes, sensed.getKey(), sensed.getValue(), partialTick);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            clear();
            return;
        }
        enter(mc.level);
        budget = PARTICLES_PER_TICK;
        density = BCConfig.PARTICLE_INTENSITY.get() * switch (mc.options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> .5;
            case MINIMAL -> 0;
        };
        SENSED.replaceAll((id, left) -> left - 1);
        SENSED.values().removeIf(left -> left <= 0);
        EFFECTS.removeIf(fx -> {
            fx.age++;
            return fx.age >= fx.life || fx.group != Group.NONE && !fx.ownerPresent() || !fx.tick();
        });
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    private static void enter(ClientLevel current) {
        if (level == current) return;
        clear();
        level = current;
    }

    private static void clear() {
        EFFECTS.clear();
        SENSED.clear();
        level = null;
    }

    // ---------------------------------------------------------------- outils

    private static void add(Fx fx) {
        if (fx.group != Group.NONE) drop(fx.owner, fx.group);
        if (EFFECTS.size() >= MAX_EFFECTS) EFFECTS.remove(0);
        EFFECTS.add(fx);
    }

    private static void drop(int owner, Group group) {
        EFFECTS.removeIf(fx -> fx.owner == owner && fx.group == group);
    }

    /** Fin de la charge de l'ultime : sa cinematique ({@code client.dimension}) prend le relais. */
    public static void endCharge(int owner) { drop(owner, Group.CHARGE); }

    /** Pointe de la lame d'un lanceur, pour les effets de l'ultime. Zero si l'entite est inconnue. */
    public static Vec3 bladeTip(int owner, float partialTick) {
        return level == null ? Vec3.ZERO : tip(owner, partialTick);
    }

    /**
     * Garde de la lame d'un lanceur, pour l'aura de l'ultime : celle du modele de Yami s'il est dessine, sinon un
     * point a mi-chemin entre la main et la pointe estimee. Zero si l'entite est inconnue.
     */
    public static Vec3 bladeBase(int owner, float partialTick) {
        if (level == null || !(entity(owner) instanceof LivingEntity living)) return Vec3.ZERO;
        if (!firstPerson(living)) {
            Vec3 known = blade.base(living, partialTick);
            if (known != null) return known;
        }
        Vec3 tip = tip(owner, partialTick);
        return tip.lerp(living.getPosition(partialTick).add(0, living.getBbHeight() * .62, 0), .7);
    }

    private static Entity entity(int id) { return level == null || id < 0 ? null : level.getEntity(id); }

    private static Vec3 at(int id) {
        Entity owner = entity(id);
        return owner == null ? Vec3.ZERO : owner.position();
    }

    /** Horizontale perpendiculaire a une direction ; stable si elle est verticale. */
    private static Vec3 level(Vec3 heading) {
        Vec3 side = heading.cross(Y);
        return side.lengthSqr() < 1e-4 ? X : side.normalize();
    }

    private static Vec3 nearest(Vec3 from, Vec3 to) {
        Vec3 eye = Minecraft.getInstance().player.getEyePosition();
        Vec3 delta = to.subtract(from);
        double t = delta.lengthSqr() < 1e-6 ? 0 : Mth.clamp(eye.subtract(from).dot(delta) / delta.lengthSqr(), 0, 1);
        return from.add(delta.scale(t));
    }

    private static boolean firstPerson(Entity owner) {
        Minecraft mc = Minecraft.getInstance();
        return owner == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }

    /** Pointe de la lame. A la premiere personne elle reste en bas sur le cote : le viseur est libre. */
    private static Vec3 tip(int ownerId, float partialTick) {
        if (!(entity(ownerId) instanceof LivingEntity owner)) return Vec3.ZERO;
        boolean first = firstPerson(owner);
        if (!first) {
            Vec3 known = blade.tip(owner, partialTick);
            if (known != null) return known;
        }
        Vec3 look = owner.getViewVector(partialTick);
        Vec3 side = level(look).scale(owner.getMainArm() == HumanoidArm.RIGHT ? 1 : -1);
        return owner.getEyePosition(partialTick).add(look.scale(first ? 1.1 : .9))
                .add(side.scale(first ? .62 : .42)).add(0, first ? -.40 : -.18, 0);
    }

    private static void sound(Vec3 at, SoundEvent event, float volume, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, event, SoundSource.PLAYERS, volume, pitch, false);
    }

    /** Meme attenuation que SpellUtil.screenFx, jouee au meme instant que l'effet. */
    private static void screen(Vec3 center, double radius, float shake, int ticks, float flash, int hitstop) {
        double distance = Minecraft.getInstance().player.position().distanceTo(center);
        if (distance > radius) return;
        float k = (float) (1 - distance / radius);
        ScreenFx.trigger(shake * k, ticks, flash * k, k > .5f ? hitstop : 0, DarkShapes.PALE);
    }

    private static int count(double amount) { return (int) Math.round(amount * density); }

    private static void emit(ParticleOptions type, Vec3 at, Vec3 velocity) {
        if (budget <= 0) return;
        budget--;
        level.addParticle(type, at.x, at.y, at.z, velocity.x, velocity.y, velocity.z);
    }

    private static Vec3 scatter(double radius) {
        RandomSource random = level.random;
        return new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).scale(radius * .5);
    }

    private static void burst(Vec3 at, Vec3 drift, int count, double speed) {
        for (int i = 0; i < count; i++) {
            Vec3 out = scatter(1);
            emit((i & 3) == 0 ? ModParticles.DARK_STREAK.get() : ModParticles.DARK_SHARD.get(),
                    at.add(out.scale(.15)), drift.add(out.scale(speed)));
        }
    }

    private static void wisps(Vec3 at, int count, double radius) {
        for (int i = 0; i < count; i++) emit(ModParticles.DARK_WISP.get(), at.add(scatter(radius)), scatter(.06));
    }

    private static void scatter(Vec3 from, Vec3 to, Vec3 rise, int count) {
        for (int i = 0; i < count; i++) {
            Vec3 at = from.lerp(to, level.random.nextDouble()).add(rise.scale(level.random.nextGaussian() * 1.1));
            emit((i & 3) == 0 ? ModParticles.DARK_WISP.get() : ModParticles.DARK_SHARD.get(), at, scatter(.35));
        }
    }

    private static void hit(Vec3 at, Vec3 heading, float size) {
        add(new Impact(at, heading, size));
        burst(at, heading.scale(.22), count(9 * size), .25);
        sound(at, SoundEvents.PLAYER_ATTACK_CRIT, .8f, .55f);
        screen(at, 12, .8f * size, 5, 0, 1);
    }

    /** Silhouette de ki : une flamme a la taille de l'etre percu, visible a travers les murs. */
    private static void aura(DarkShapes s, int id, int left, float partialTick) {
        Entity target = entity(id);
        if (target == null || !target.isAlive()) return;
        float alpha = Mth.clamp((left - partialTick) / 5f, 0, 1);
        Vec3 feet = target.getPosition(partialTick);
        float width = target.getBbWidth() * .85f, height = target.getBbHeight() * .62f;
        float pulse = 1 + .07f * Mth.sin((target.tickCount + partialTick) * .35f);
        Vec3 center = feet.add(0, target.getBbHeight() * .5, 0);
        Vec3 u = s.right.scale(width * pulse), v = s.up.scale(height * pulse);
        s.disc(Pass.SENSE, center, u, v, 1, DarkShapes.VIOLET, .10f * alpha, .42f * alpha);
        s.ring(Pass.SENSE, center, u, v, 1, .22f, DarkShapes.PALE, .65f * alpha);
        s.disc(Pass.SENSE, center, s.right, s.up, .16f * pulse, DarkShapes.PALE, .9f * alpha, 0);
    }

    // ---------------------------------------------------------------- effets

    /** NONE : effet residuel, qui expire seul. Les autres sont des etats, un par lanceur, retires par CLEAR. */
    private enum Group { NONE, WINDUP, KI, HOLE, MOON, CHARGE }

    private abstract static class Fx {
        final int owner;
        final Group group;
        final int life;
        final int seed = level.random.nextInt();
        int age;

        Fx(int owner, Group group, int life) {
            this.owner = owner;
            this.group = group;
            this.life = Math.max(1, life);
        }

        boolean ownerPresent() {
            Entity entity = entity(owner);
            return entity != null && entity.isAlive();
        }

        /** Faux : l'effet s'arrete. */
        boolean tick() { return true; }

        Vec3 where(float partialTick) { return at(owner); }

        abstract void draw(DarkShapes s, float time, float partialTick);

        float fade(float time) { return Mth.clamp(1 - time / life, 0, 1); }
    }

    /** Ou l'anticipation se concentre : la pointe de la lame, la lune au-dessus du lanceur, ou le bras arme. */
    private enum Focus { TIP, MOON, ARM }

    /**
     * Anticipation : la lumiere est aspiree vers un point, l'anneau se resserre jusqu'au contact. En mode bras, les
     * tenebres s'enroulent serrees autour de l'avant-bras, et la boule se condense juste devant la pointe de la lame.
     */
    private static final class Gather extends Fx {
        private final float wide, tight, core;
        private final boolean moon;
        private final Focus focus;

        Gather(int owner, Group group, int life, float wide, float tight, float core, Focus focus) {
            // Un tick de marge : le contact, recu du serveur, remplace l'effet. Sans lui, il s'eteint.
            super(owner, group, life + 2);
            this.wide = wide;
            this.tight = tight;
            this.core = core;
            this.moon = focus == Focus.MOON;
            this.focus = focus;
        }

        /** Mode bras, sauf a la premiere personne : le bras n'y est pas dessine, la pointe estimee prend le relais. */
        private boolean onArm() { return focus == Focus.ARM && !firstPerson(entity(owner)); }

        @Override
        Vec3 where(float partialTick) {
            Entity entity = entity(owner);
            if (moon && entity != null) return entity.getPosition(partialTick).add(0, DarkEffectRenderer.MOON_HEIGHT, 0);
            return onArm() ? bladeBase(owner, partialTick) : tip(owner, partialTick);
        }

        /**
         * Coude : au tiers de l'epaule du modele vers la main, pour que les tenebres suivent le vrai bras. Sans
         * epaule connue, des deux tiers de la main vers la poitrine.
         */
        private Vec3 elbow(Vec3 hand, float partialTick) {
            Entity entity = entity(owner);
            if (entity == null) return hand;
            Vec3 shoulder = entity instanceof LivingEntity living ? blade.shoulder(living, partialTick) : null;
            if (shoulder != null && shoulder.distanceToSqr(hand) < 4) return shoulder.lerp(hand, .3);
            return hand.lerp(entity.getPosition(partialTick).add(0, entity.getBbHeight() * .72, 0), .62);
        }

        @Override
        boolean tick() {
            Vec3 center = where(1);
            if (onArm()) {
                Vec3 back = elbow(center, 1);
                for (int i = count(2); i > 0; i--) {
                    Vec3 on = back.lerp(center, level.random.nextDouble());
                    Vec3 out = scatter(1).normalize().scale(wide * 1.6);
                    emit(ModParticles.DARK_STREAK.get(), on.add(out), out.scale(-.2));
                }
                Vec3 ball = ahead(center, wide, 1);
                for (int i = count(3); i > 0; i--) {
                    Vec3 out = scatter(1).normalize().scale(wide * 1.5);
                    emit(ModParticles.DARK_STREAK.get(), ball.add(out), out.scale(-.16));
                }
                return true;
            }
            for (int i = count(moon ? 4 : 3); i > 0; i--) {
                Vec3 out = scatter(1).normalize().scale(wide * 1.5);
                emit(ModParticles.DARK_STREAK.get(), center.add(out), out.scale(-.16));
            }
            if (moon) {
                Vec3 hand = tip(owner, 1);
                for (int i = count(2); i > 0; i--) emit(ModParticles.DARK_WISP.get(), hand.add(scatter(.3)), new Vec3(0, .55, 0));
            }
            return true;
        }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            float t = Mth.clamp(time / (life - 2), 0, 1);
            Vec3 center = where(partialTick);
            float radius = Mth.lerp(t * t, wide, tight);
            if (onArm()) {
                coil(s, center, elbow(center, partialTick), radius * .55f, t, time);
                orb(s, ahead(center, radius, partialTick), radius, t, time);
                return;
            }
            orb(s, center, radius, t, time);
            if (moon) {
                Vec3 hand = tip(owner, partialTick);
                s.strip(Pass.VOID, new Vec3[]{hand, hand.lerp(center, .5), hand.lerp(center, t)}, .35f, DarkShapes.BLACK, .7f);
                s.strip(Pass.GLOW, new Vec3[]{hand, hand.lerp(center, t)}, .12f, DarkShapes.VIOLET, .5f);
            }
        }

        /** Juste devant la pointe, dans l'axe de la lame, sans toucher la pointe. */
        private Vec3 ahead(Vec3 base, float radius, float partialTick) {
            Vec3 point = tip(owner, partialTick);
            Vec3 along = point.subtract(base);
            return along.lengthSqr() < 1e-4 ? point : point.add(along.normalize().scale(radius + .08));
        }

        /** La boule : anneau sombre, halo violet et noyau, vers lesquels des traits sont aspires. */
        private void orb(DarkShapes s, Vec3 center, float radius, float t, float time) {
            s.ring(Pass.VOID, center, s.right, s.up, radius, radius * .5f, DarkShapes.BLACK, .75f);
            s.ring(Pass.GLOW, center, s.right, s.up, radius * 1.15f, radius * .22f, DarkShapes.VIOLET, .3f + .6f * t);
            if (core > 0) {
                s.disc(Pass.VOID, center, s.right, s.up, core * t, DarkShapes.BLACK, 1, 1);
                s.ring(Pass.GLOW, center, s.right, s.up, core * t, core * .35f, DarkShapes.PALE, t);
            }
            for (int i = 0; i < 5; i++) {
                float angle = Mth.TWO_PI * (i + DarkShapes.noise(seed, i)) / 5 + time * .05f;
                float pull = (time * .16f + DarkShapes.noise(seed, i + 9)) % 1f;
                Vec3 ray = DarkShapes.direction(s.right, s.up, angle);
                s.strip(Pass.GLOW, new Vec3[]{center.add(ray.scale(wide * (2.1 - 1.7 * pull))), center.add(ray.scale(wide * (1.6 - 1.5 * pull)))},
                        wide * .14f, DarkShapes.VIOLET, .7f * pull);
            }
        }

        /** Deux spirales serrees et un manchon sombre du coude a la main, qui se resserrent ; la boule est ailleurs. */
        private void coil(DarkShapes s, Vec3 hand, Vec3 back, float radius, float t, float time) {
            Vec3 axis = hand.subtract(back);
            if (axis.lengthSqr() < 1e-4) axis = Y;
            Vec3 forward = axis.normalize();
            Vec3 u = forward.cross(Y);
            u = u.lengthSqr() < 1e-4 ? X : u.normalize();
            Vec3 v = u.cross(forward).normalize();
            // La garde est un peu devant le poing : la spirale s'arrete avant elle.
            Vec3 end = hand.subtract(forward.scale(.08));
            s.strip(Pass.VOID, new Vec3[]{back, back.lerp(end, .5), end}, radius * 1.7f, DarkShapes.BLACK, .3f + .5f * t);
            int points = 16;
            for (int strand = 0; strand < 2; strand++) {
                Vec3[] line = new Vec3[points];
                for (int i = 0; i < points; i++) {
                    float k = i / (points - 1f);
                    float angle = Mth.TWO_PI * (2.5f * k + .5f * strand) + time * .55f;
                    float r = radius * (.75f + .35f * Mth.sin(k * Mth.PI));
                    line[i] = back.lerp(end, k).add(DarkShapes.direction(u, v, angle).scale(r));
                }
                s.strip(Pass.VOID, line, radius * .42f, DarkShapes.BLACK, .85f);
                s.strip(Pass.GLOW, line, radius * .14f, DarkShapes.VIOLET, .3f + .6f * t);
            }
        }
    }

    /** Croissant laisse par la lame. */
    private static final class Swing extends Fx {
        private final Vec3 center, u, v;
        private final float from, to, radius, width;

        Swing(Vec3 center, Vec3 u, Vec3 v, float from, float to, float radius, float width, int life) {
            super(-1, Group.NONE, life);
            this.center = center;
            this.u = u;
            this.v = v;
            this.from = from;
            this.to = to;
            this.radius = radius;
            this.width = width;
        }

        @Override
        Vec3 where(float partialTick) { return center; }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            float sweep = Mth.clamp((time + .6f) / 1.6f, 0, 1);
            s.arc(center, u, v, from, Mth.lerp(sweep, from, to), radius, width * (.5f + .5f * fade(time)), fade(time));
        }
    }

    /** Sillage de la taillade a distance : le modele dark_trail est a la tete, 2,8 blocs par tick. */
    private static final class Wave extends Fx {
        private static final float SPEED = 2.8f;
        private static final int LINGER = 6;
        private final Vec3 from, heading, side;
        private final double length;

        Wave(Vec3 from, Vec3 heading, double length) {
            super(-1, Group.NONE, Mth.ceil(length / SPEED) + LINGER);
            this.from = from;
            this.heading = heading;
            this.side = level(heading);
            this.length = length;
        }

        private double head(float time) { return Math.min(length, time * SPEED); }

        @Override
        Vec3 where(float partialTick) { return from.add(heading.scale(head(age + partialTick))); }

        @Override
        boolean tick() {
            if ((age - 1) * SPEED > length) return true;
            for (int i = count(7); i > 0; i--) {
                Vec3 at = from.add(heading.scale(head(age) - level.random.nextDouble() * SPEED))
                        .add(side.scale((level.random.nextDouble() * 2 - 1) * 1.6));
                emit((i & 1) == 0 ? ModParticles.DARK_WISP.get() : ModParticles.DARK_SHARD.get(), at, heading.scale(.12).add(scatter(.08)));
            }
            return true;
        }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            double head = head(time), tail = Mth.clamp((time - LINGER) * SPEED, 0, length);
            if (head - tail < .1) return;
            Vec3 a = from.add(heading.scale(tail)), b = from.add(heading.scale(head));
            float ease = Math.min(1, fade(time) * 2);
            s.tear(a, b, side, 1.35f * ease, .12f, seed, .85f * ease);
            for (int i = -1; i <= 1; i++) {
                Vec3 lane = side.scale(i * 1.25);
                s.strip(Pass.GLOW, new Vec3[]{a.add(lane), a.lerp(b, .6).add(lane), b.add(lane)}, i == 0 ? .5f : .3f, DarkShapes.VIOLET, .55f * ease);
            }
        }
    }

    /** Impact sur une cible : etoile noire courte, dans l'axe du coup. */
    private static final class Impact extends Fx {
        private final Vec3 at, heading;
        private final float size;

        Impact(Vec3 at, Vec3 heading, float size) {
            super(-1, Group.NONE, 7);
            this.at = at;
            this.heading = heading;
            this.size = size;
        }

        @Override
        Vec3 where(float partialTick) { return at; }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            float open = Mth.clamp((time + .7f) / 2, 0, 1), alpha = fade(time);
            for (int i = 0; i < 6; i++) {
                float angle = Mth.TWO_PI * (i + .6f * DarkShapes.noise(seed, i)) / 6;
                float reach = size * open * (.7f + .8f * DarkShapes.noise(seed, i + 7));
                Vec3 ray = DarkShapes.direction(s.right, s.up, angle).add(heading.scale(.35)).normalize().scale(reach);
                s.strip(Pass.VOID, new Vec3[]{at.subtract(ray.scale(.15)), at.add(ray.scale(.4)), at.add(ray)}, .34f * size, DarkShapes.BLACK, alpha);
                s.strip(Pass.GLOW, new Vec3[]{at, at.add(ray.scale(1.15))}, .10f * size, DarkShapes.PALE, alpha * alpha);
            }
            Vec3 u = level(heading), v = u.cross(heading).normalize();
            s.ring(Pass.GLOW, at, u, v, size * (.3f + 1.1f * time / life), .16f * size, DarkShapes.VIOLET, .8f * alpha);
        }
    }

    /** Entaille au mur, courte : le cratere du serveur la remplace. */
    private static final class Gash extends Fx {
        private final Vec3 at, heading;
        private final float size;

        Gash(Vec3 at, Vec3 heading, float size) {
            super(-1, Group.NONE, 12);
            this.at = at.subtract(heading.scale(.12));
            this.heading = heading;
            this.size = size;
        }

        @Override
        Vec3 where(float partialTick) { return at; }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            float open = Mth.clamp((time + .5f) / 2, 0, 1) * Math.min(1, fade(time) * 1.8f);
            Vec3 side = level(heading), rise = side.cross(heading).normalize();
            s.tear(at.subtract(side.scale(1.8 * size)), at.add(side.scale(1.8 * size)), rise, .5f * size * open, .05f, seed, open);
        }
    }

    /** Excedent de Death Thrust : le coup de canon qui sort derriere la cible. */
    private static final class Column extends Fx {
        private final Vec3 from, to, heading, u, v;
        private final float radius;

        Column(int owner, Vec3 from, Vec3 to, float radius, int life) {
            super(owner, Group.NONE, life);
            this.from = from;
            this.to = to;
            this.heading = to.subtract(from).normalize();
            this.u = level(heading);
            this.v = u.cross(heading).normalize();
            this.radius = radius;
        }

        @Override
        Vec3 where(float partialTick) { return from; }

        @Override
        boolean tick() {
            if (age > 4) return true;
            for (int i = count(radius > 1 ? 9 : 3); i > 0; i--) {
                Vec3 at = from.lerp(to, level.random.nextDouble()).add(scatter(radius * .6));
                emit((i & 1) == 0 ? ModParticles.DARK_STREAK.get() : ModParticles.DARK_WISP.get(), at, heading.scale(.45));
            }
            return true;
        }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            float reach = Mth.clamp((time + 1) / 2, 0, 1), alpha = fade(time);
            // Dans l'axe du regard, le lanceur ne voit que la moitie lointaine, amincie : son viseur reste libre.
            boolean first = firstPerson(entity(owner));
            float body = radius * (.35f + .65f * Math.min(1, time / 3)) * (.4f + .6f * alpha) * (first ? .45f : 1);
            Vec3 tip = from.lerp(to, reach), tail = from.lerp(to, (first ? .4 : 0) + .55 * Mth.clamp(time / life, 0, 1));
            Vec3[] axis = {tail, tail.lerp(tip, .3), tail.lerp(tip, .65), tip};
            s.strip(Pass.VOID, axis, body * 2, DarkShapes.BLACK, .95f * alpha);
            s.strip(Pass.VOID, axis, body, DarkShapes.BLACK, alpha);
            s.strip(Pass.GLOW, axis, body * .3f, DarkShapes.PALE, .7f * alpha * alpha);
            for (int i = 0; i < 4; i++) {
                float t = (i + .5f) / 4;
                if (t > reach) break;
                float wave = body * (.75f + .5f * Math.min(1, Math.max(0, time - i) / 4));
                s.ring(Pass.VOID, from.lerp(to, t), u, v, wave, wave * .35f, DarkShapes.BLACK, .7f * alpha);
                s.ring(Pass.GLOW, from.lerp(to, t), u, v, wave * 1.12f, wave * .18f, DarkShapes.VIOLET, .85f * alpha);
            }
        }
    }

    /** Posture de ki : anneau resserre au sol et une braise par esquive restante. */
    private static final class Stance extends Fx {
        int charges;

        Stance(int owner, int life, int charges) {
            super(owner, Group.KI, life);
            this.charges = charges;
        }

        @Override
        boolean tick() {
            if (age % 4 == 0 && !firstPerson(entity(owner))) wisps(at(owner).add(0, .15, 0), count(1), 1);
            return true;
        }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            Entity entity = entity(owner);
            if (entity == null) return;
            Vec3 feet = entity.getPosition(partialTick).add(0, .04, 0);
            float alpha = Mth.clamp((life - time) / 10, 0, 1);
            float close = 1 - Mth.clamp(time / 12, 0, 1);
            float radius = 1.15f + 2.2f * close * close;
            s.ring(Pass.VOID, feet, X, Z, radius, .42f, DarkShapes.BLACK, .85f * alpha);
            s.ring(Pass.GLOW, feet, X, Z, radius + .2f, .14f, DarkShapes.VIOLET, .75f * alpha);
            for (int i = 0; i < charges; i++) {
                Vec3 ember = feet.add(DarkShapes.direction(X, Z, time * .12f + i * Mth.PI).scale(.95)).add(0, .75 + .06 * Mth.sin(time * .2f + i), 0);
                s.disc(Pass.GLOW, ember, s.right, s.up, .26f, DarkShapes.VIOLET, .9f * alpha, 0);
                s.disc(Pass.GLOW, ember, s.right, s.up, .09f, DarkShapes.PALE, alpha, .4f * alpha);
            }
        }
    }

    /** Image noire laissee par l'esquive. Le lanceur peut etre rendu par GeckoLib : DashAfterimages l'ignorerait. */
    private static final class Ghost extends Fx {
        private final Vec3 feet, forward, side;
        private final double scale;

        Ghost(Vec3 feet, float yaw, float height) {
            super(-1, Group.NONE, 9);
            this.feet = feet;
            this.forward = Vec3.directionFromRotation(0, yaw);
            this.side = level(forward);
            this.scale = height / 1.8;
        }

        @Override
        Vec3 where(float partialTick) { return feet; }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            float alpha = .8f * fade(time);
            part(s, 0, 1.6, .23, .23, .23, alpha);
            part(s, 0, 1.05, .25, .35, .13, alpha);
            part(s, -.37, 1.05, .11, .35, .11, alpha);
            part(s, .37, 1.05, .11, .35, .11, alpha);
            part(s, -.13, .36, .11, .34, .11, alpha);
            part(s, .13, .36, .11, .34, .11, alpha);
            Vec3 middle = feet.add(0, .95 * scale, 0);
            s.ring(Pass.GLOW, middle, s.right.scale(.6 * scale), s.up.scale(1.05 * scale), 1, .16f, DarkShapes.VIOLET, .6f * fade(time));
        }

        private void part(DarkShapes s, double x, double y, double halfX, double halfY, double halfZ, float alpha) {
            s.box(feet.add(side.scale(x * scale)).add(0, y * scale, 0), side.scale(halfX * scale),
                    Y.scale(halfY * scale), forward.scale(halfZ * scale), DarkShapes.BLACK, alpha);
        }
    }

    /** Trou noir : filaments aspires de l'ouverture (tick 8) au silence (2 derniers ticks). */
    private static final class Hole extends Fx {
        private static final int OPEN = 8;
        private static final float RADIUS = 6;
        private final Vec3 center;

        Hole(int owner, Vec3 center, int life) {
            super(owner, Group.HOLE, life + 2);
            this.center = center;
        }

        @Override
        Vec3 where(float partialTick) { return center; }

        private boolean silent(float time) { return time >= life - 4; }

        @Override
        boolean tick() {
            if (silent(age)) return true;
            for (int i = count(age < OPEN ? 2 : 5); i > 0; i--) {
                Vec3 out = scatter(1).normalize().scale(1.5 + level.random.nextDouble() * (RADIUS - 1.5));
                emit((i & 1) == 0 ? ModParticles.DARK_STREAK.get() : ModParticles.DARK_WISP.get(), center.add(out), out.scale(-.15));
            }
            if (age < OPEN) return true;
            // Le sol s'etire : debris du bloc reellement present sous le point tire.
            for (int i = count(3); i > 0; i--) {
                Vec3 out = new Vec3(level.random.nextGaussian(), 0, level.random.nextGaussian()).scale(2.2);
                if (out.lengthSqr() > RADIUS * RADIUS) continue;
                BlockPos.MutableBlockPos pos = BlockPos.containing(center.add(out)).mutable();
                for (int depth = 0; depth < 5; depth++, pos.move(0, -1, 0)) {
                    var state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    Vec3 at = new Vec3(center.x + out.x, pos.getY() + 1.05, center.z + out.z);
                    emit(new BlockParticleOption(ParticleTypes.BLOCK, state), at, center.subtract(at).scale(.55).add(0, 1.2, 0));
                    break;
                }
            }
            return true;
        }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            if (silent(time)) return;
            float open = Mth.clamp(time / OPEN, 0, 1);
            if (time < OPEN) {
                s.ring(Pass.VOID, center, s.right, s.up, 2.2f * (1 - open) + .2f, .5f, DarkShapes.BLACK, .8f);
                s.ring(Pass.GLOW, center, s.right, s.up, 2.4f * (1 - open) + .2f, .2f, DarkShapes.VIOLET, open);
                s.strip(Pass.VOID, new Vec3[]{center.subtract(0, 1.8 * open, 0), center, center.add(0, 1.8 * open, 0)}, .3f, DarkShapes.BLACK, 1);
                return;
            }
            float build = Mth.clamp((time - OPEN) / 4, 0, 1);
            s.disc(Pass.VOID, center, s.right, s.up, 1.9f * build, DarkShapes.BLACK, .9f, 0);
            s.ring(Pass.GLOW, center, s.right, s.up, 1.5f * build, .5f, DarkShapes.VIOLET, .5f);
            for (int i = 0; i < 2; i++) {
                Vec3 tilt = new Vec3(Mth.sin(time * .05f + i * 2), 3.2, Mth.cos(time * .05f + i * 2)).normalize();
                Vec3 u = level(tilt), v = u.cross(tilt).normalize();
                s.ring(Pass.VOID, center, u, v, (2.3f + i * .7f) * build, .8f, DarkShapes.BLACK, .7f);
                s.ring(Pass.GLOW, center, u, v, (2.3f + i * .7f) * build, .14f, i == 0 ? DarkShapes.PALE : DarkShapes.VIOLET, .7f);
            }
            for (int i = 0; i < 12; i++) {
                float run = (time * .055f + DarkShapes.noise(seed, i)) % 1f;
                float angle = Mth.TWO_PI * i / 12 + run * 2.4f;
                float lift = (DarkShapes.noise(seed, i + 20) - .5f) * 3;
                Vec3[] points = new Vec3[5];
                for (int k = 0; k < points.length; k++) {
                    float r = RADIUS * (1 - run) * (1 - .17f * k);
                    points[k] = center.add(DarkShapes.direction(X, Z, angle + k * .22f).scale(r)).add(0, lift * r / RADIUS, 0);
                }
                float alpha = Mth.sin(run * Mth.PI) * build;
                s.strip(Pass.VOID, points, .26f, DarkShapes.BLACK, .85f * alpha);
                s.strip(Pass.GLOW, points, .08f, DarkShapes.VIOLET, .8f * alpha);
            }
            // Limite de l'attraction, discrete mais constante.
            s.ring(Pass.VOID, center, X, Z, RADIUS, .25f, DarkShapes.BLACK, .5f * build);
            s.ring(Pass.GLOW, center, X, Z, RADIUS, .10f, DarkShapes.VIOLET, (.35f + .15f * Mth.sin(time * .5f)) * build);
        }
    }

    /** Onde de choc : anneau horizontal, et voile face camera pour une implosion. */
    private static final class Shock extends Fx {
        private final Vec3 center;
        private final float radius;
        private final boolean shell;

        Shock(Vec3 center, float radius, int life, boolean shell) {
            super(-1, Group.NONE, life);
            this.center = center;
            this.radius = radius;
            this.shell = shell;
        }

        @Override
        Vec3 where(float partialTick) { return center; }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            float spread = 1 - fade(time) * fade(time), alpha = fade(time);
            float r = radius * spread;
            s.ring(Pass.VOID, center, X, Z, r, radius * .24f, DarkShapes.BLACK, .85f * alpha);
            s.ring(Pass.GLOW, center, X, Z, r * 1.04f, radius * .09f, DarkShapes.VIOLET, alpha);
            if (!shell) return;
            s.disc(Pass.VOID, center, s.right, s.up, r, DarkShapes.BLACK, .25f * alpha, .9f * alpha);
            s.ring(Pass.GLOW, center, s.right, s.up, r, radius * .12f, DarkShapes.PALE, alpha * alpha);
            for (int i = 0; i < 9; i++) {
                Vec3 ray = DarkShapes.direction(s.right, s.up, Mth.TWO_PI * (i + DarkShapes.noise(seed, i)) / 9);
                s.strip(Pass.VOID, new Vec3[]{center.add(ray.scale(r * .6)), center.add(ray.scale(r * 1.25))}, radius * .13f, DarkShapes.BLACK, alpha);
                s.strip(Pass.GLOW, new Vec3[]{center.add(ray.scale(r * .9)), center.add(ray.scale(r * 1.3))}, radius * .05f, DarkShapes.VIOLET, alpha);
            }
        }
    }

    /** Eclipse et ombre au sol de la Lune noire. Le domaine suit son porteur ; l'ombre epouse le terrain. */
    private static final class Moon extends Fx {
        private static final float DOMAIN = 12;
        private static final int SPOKES = 32;
        private static final float[] RINGS = {.06f, .36f, .68f, 1};
        private final int moonId;
        private final float[][] heights = new float[RINGS.length][SPOKES];
        private Vec3 center;
        private int keep = 3;

        Moon(int moonId, int owner, Vec3 center) {
            super(owner, Group.NONE, Integer.MAX_VALUE);
            this.moonId = moonId;
            this.center = center;
            Entity entity = entity(owner);
            if (entity != null) sample(entity, 1);
        }

        @Override
        Vec3 where(float partialTick) { return center; }

        @Override
        boolean tick() {
            Entity entity = entity(owner);
            if (--keep < 0 || entity == null) return false;
            if (age % 4 == 0) sample(entity, .6f);
            for (int i = count(2); i > 0; i--) {
                Vec3 out = DarkShapes.direction(X, Z, level.random.nextFloat() * Mth.TWO_PI).scale(DOMAIN * Math.sqrt(level.random.nextDouble()));
                emit(ModParticles.DARK_STREAK.get(), entity.position().add(out).add(0, .2, 0), new Vec3(0, .25, 0));
            }
            return true;
        }

        /** 128 sondages toutes les 4 ticks, lisses : l'ombre ne saute pas d'une marche a l'autre. */
        private void sample(Entity entity, float blend) {
            for (int ring = 0; ring < RINGS.length; ring++) {
                for (int spoke = 0; spoke < SPOKES; spoke++) {
                    Vec3 at = entity.position().add(spoke(spoke).scale(RINGS[ring] * DOMAIN));
                    HitResult ground = level.clip(new ClipContext(at.add(0, 3, 0), at.add(0, -6, 0),
                            ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, entity));
                    float target = ground.getType() == HitResult.Type.MISS ? 0 : (float) (ground.getLocation().y - at.y);
                    heights[ring][spoke] = Mth.lerp(blend, heights[ring][spoke], target);
                }
            }
        }

        private static Vec3 spoke(int index) { return DarkShapes.direction(X, Z, Mth.TWO_PI * index / SPOKES); }

        private Vec3 ground(Vec3 feet, int ring, int spoke) {
            int i = spoke % SPOKES;
            return feet.add(spoke(i).scale(RINGS[ring] * DOMAIN)).add(0, heights[ring][i] + .06, 0);
        }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            float in = Mth.clamp(time / 10, 0, 1) * Mth.clamp((keep + 1) / 3f, 0, 1);
            // Eclipse : couronne face camera autour du noyau noir de l'entite.
            s.disc(Pass.VOID, center, s.right, s.up, 3.4f * in, DarkShapes.BLACK, .75f, 0);
            s.ring(Pass.GLOW, center, s.right, s.up, 2.2f * in, 1.1f, DarkShapes.VIOLET, .75f * in);
            s.ring(Pass.GLOW, center, s.right, s.up, 1.8f * in, .2f, DarkShapes.PALE, .9f * in);
            for (int i = 0; i < 8; i++) {
                float angle = Mth.TWO_PI * (i + DarkShapes.noise(seed, i)) / 8 + time * .012f;
                Vec3 ray = DarkShapes.direction(s.right, s.up, angle);
                float reach = 3 + 1.6f * DarkShapes.noise(seed, i + 8) + .3f * Mth.sin(time * .1f + i);
                s.strip(Pass.GLOW, new Vec3[]{center.add(ray.scale(1.7 * in)), center.add(ray.scale(reach * in))}, .34f, DarkShapes.VIOLET, .5f * in);
            }
            Entity entity = entity(owner);
            if (entity == null) return;
            Vec3 feet = entity.getPosition(partialTick);
            float pulse = .8f + .2f * Mth.sin(time * .15f);
            for (int spoke = 0; spoke < SPOKES; spoke++) {
                for (int ring = 0; ring + 1 < RINGS.length; ring++) {
                    s.quad(Pass.VOID, ground(feet, ring, spoke), ground(feet, ring + 1, spoke), ground(feet, ring + 1, spoke + 1),
                            ground(feet, ring, spoke + 1), DarkShapes.BLACK, .22f * in, .38f * in, .38f * in, .22f * in);
                }
                Vec3 a = ground(feet, RINGS.length - 1, spoke), b = ground(feet, RINGS.length - 1, spoke + 1);
                s.quad(Pass.GLOW, a, a.add(0, .55, 0), b.add(0, .55, 0), b, DarkShapes.VIOLET, .6f * in * pulse, 0, 0, .6f * in * pulse);
            }
        }
    }

    /** Projectile absorbe : il file vers la Lune. */
    private static final class Filament extends Fx {
        private final Vec3 from;

        Filament(int owner, Vec3 from) {
            super(owner, Group.NONE, 10);
            this.from = from;
        }

        @Override
        Vec3 where(float partialTick) { return from; }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            Entity entity = entity(owner);
            if (entity == null) return;
            Vec3 moon = entity.getPosition(partialTick).add(0, DarkEffectRenderer.MOON_HEIGHT, 0);
            Vec3[] points = new Vec3[6];
            float head = Mth.clamp((time + 1) / 6, 0, 1), tail = Mth.clamp((time - 3) / 6, 0, 1);
            for (int i = 0; i < points.length; i++) {
                float t = Mth.lerp(i / 5f, tail, head);
                points[i] = from.lerp(moon, t).add(X.scale(Mth.sin(t * 9) * .3)).add(Z.scale(Mth.cos(t * 9) * .3));
            }
            s.strip(Pass.VOID, points, .4f, DarkShapes.BLACK, fade(time));
            s.strip(Pass.GLOW, points, .14f, DarkShapes.PALE, fade(time));
        }
    }

    /** Charge de l'ultime : la lame se voile et grandit. Un anneau bref marque le seuil minimal. */
    private static final class Veil extends Fx {
        private final int full;
        private final float threshold;

        Veil(int owner, int full, float threshold) {
            // La touche peut rester enfoncee apres la charge pleine ; le serveur envoie toujours la fin.
            super(owner, Group.CHARGE, full + 1200);
            this.full = Math.max(1, full);
            this.threshold = threshold;
        }

        @Override
        boolean tick() {
            Vec3 blade = tip(owner, 1);
            float charge = Math.min(1, age / (float) full);
            for (int i = count(1 + 4 * charge); i > 0; i--) {
                Vec3 out = scatter(1).normalize().scale(2.6);
                emit((i & 1) == 0 ? ModParticles.DARK_STREAK.get() : ModParticles.DARK_WISP.get(), blade.add(out), out.scale(-.15));
            }
            if (age == Math.round(threshold) || age == full) sound(blade, SoundEvents.RESPAWN_ANCHOR_CHARGE, .7f, age == full ? 1.1f : .75f);
            return true;
        }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            if (!(entity(owner) instanceof LivingEntity living)) return;
            boolean first = firstPerson(living);
            float charge = Math.min(1, time / full);
            Vec3 base = tip(owner, partialTick);
            Vec3 axis = first ? s.up.add(living.getViewVector(partialTick).scale(.6)).normalize() : Y;
            float length = (first ? .35f : .8f) + (first ? .45f : 2.2f) * charge;
            Vec3[] points = new Vec3[6];
            for (int i = 0; i < points.length; i++) {
                float t = i / 5f;
                double sway = Math.sin(time * .9 + i * 1.7) * .05 * charge * (1 + t);
                points[i] = base.add(axis.scale(length * (t - .15))).add(s.right.scale(sway));
            }
            float width = first ? .16f : .30f + .45f * charge;
            s.strip(Pass.VOID, points, width, DarkShapes.BLACK, .9f);
            s.strip(Pass.GLOW, points, width * .28f, DarkShapes.VIOLET, .4f + .5f * charge);
            float sinceMark = time - threshold;
            if (sinceMark >= 0 && sinceMark < 6) mark(s, base, sinceMark / 6, first);
            if (time >= full && time < full + 6) mark(s, base, (time - full) / 6, first);
        }

        private static void mark(DarkShapes s, Vec3 at, float t, boolean first) {
            s.ring(Pass.GLOW, at, s.right, s.up, (first ? .25f : 1.2f) * (1 - t) + .05f, first ? .05f : .2f, DarkShapes.PALE, 1 - t);
        }
    }

    /** Filet noir annonce sur la ligne de coupe, du tick 6 au contact. */
    private static final class Thread extends Fx {
        private static final float FIRST_TICK = 6;
        private final Vec3 heading;
        private final float length;

        Thread(int owner, Vec3 heading, float length, int life) {
            super(owner, Group.CHARGE, life + 2);
            this.heading = heading;
            this.length = length;
        }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            Entity entity = entity(owner);
            if (entity == null || time < FIRST_TICK) return;
            float t = Mth.clamp((time - FIRST_TICK) / Math.max(1, life - 2 - FIRST_TICK), 0, 1);
            Vec3 from = entity.getEyePosition(partialTick).subtract(0, .25, 0).add(heading.scale(.8));
            Vec3 to = from.add(heading.scale(length * (.25f + .75f * t)));
            s.strip(Pass.VOID, new Vec3[]{from, from.lerp(to, .35), from.lerp(to, .7), to}, .10f + .14f * t, DarkShapes.BLACK, 1);
            s.strip(Pass.GLOW, new Vec3[]{from, to}, .05f, DarkShapes.VIOLET, .8f);
        }
    }

    /** La fente de l'ultime, ouverte a sa hauteur reelle (2,5 de part et d'autre) jusqu'a la fermeture. */
    private static final class Rift extends Fx {
        private static final float HALF = 2.5f;
        private final Vec3 from, to, heading, rise;

        Rift(Vec3 from, Vec3 to, int life) {
            super(-1, Group.NONE, life + 2);
            this.from = from;
            this.to = to;
            Vec3 delta = to.subtract(from);
            this.heading = delta.lengthSqr() < 1e-6 ? Z : delta.normalize();
            this.rise = level(heading).cross(heading).normalize();
        }

        @Override
        Vec3 where(float partialTick) { return nearest(from, to); }

        @Override
        boolean tick() {
            if (age < life - 4) scatter(from, to, rise, count(6));
            return true;
        }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            float open = Mth.clamp((time + .8f) / 1.6f, 0, 1);
            float hold = 1 - .25f * Mth.clamp(time / (life - 2), 0, 1);
            // Depart devant les yeux : sinon la camera du lanceur se trouve entre les deux feuilles.
            s.tear(from.add(heading.scale(Math.min(1.6, from.distanceTo(to) * .5))), to, rise, HALF * open * hold, .7f * open * hold, seed, 1);
            // Eclats d'espace : fissures qui partent de la fente, hors de son plan.
            Vec3 side = level(heading);
            for (int i = 0; i < 14; i++) {
                Vec3 at = from.lerp(to, (i + DarkShapes.noise(seed, i)) / 14).add(rise.scale((DarkShapes.noise(seed, i + 30) - .5) * HALF));
                Vec3 out = side.scale((i & 1) == 0 ? 1 : -1).add(rise.scale(DarkShapes.noise(seed, i + 60) - .5)).scale(open * (1 + DarkShapes.noise(seed, i + 90)));
                Vec3 knee = at.add(out.scale(.5)).add(heading.scale(.3));
                s.strip(Pass.VOID, new Vec3[]{at, knee, at.add(out)}, .22f, DarkShapes.BLACK, .9f * fade(time));
                s.strip(Pass.GLOW, new Vec3[]{at, knee, at.add(out)}, .07f, DarkShapes.PALE, .8f * fade(time));
            }
        }
    }

    /** Claquement de fermeture : la fente s'ecrase en un trait, puis s'eteint. */
    private static final class Snap extends Fx {
        private final Vec3 from, to, rise;

        Snap(Vec3 from, Vec3 to) {
            super(-1, Group.NONE, 8);
            this.from = from;
            this.to = to;
            Vec3 delta = to.subtract(from);
            Vec3 heading = delta.lengthSqr() < 1e-6 ? Z : delta.normalize();
            this.rise = level(heading).cross(heading).normalize();
        }

        @Override
        Vec3 where(float partialTick) { return nearest(from, to); }

        @Override
        void draw(DarkShapes s, float time, float partialTick) {
            float shut = Mth.clamp(1 - (time + .5f) / 2.5f, 0, 1), alpha = fade(time);
            s.tear(from.lerp(to, .04), to, rise, .06f + 1.8f * shut, .05f + .4f * shut, seed, 1);
            Vec3[] line = {from, from.lerp(to, .35), from.lerp(to, .7), to};
            s.strip(Pass.GLOW, line, .25f + 1.1f * alpha, DarkShapes.VIOLET, .8f * alpha);
            s.strip(Pass.GLOW, line, .10f + .3f * alpha, DarkShapes.PALE, alpha);
        }
    }
}
