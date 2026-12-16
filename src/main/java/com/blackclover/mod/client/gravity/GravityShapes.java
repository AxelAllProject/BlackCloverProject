package com.blackclover.mod.client.gravity;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.ClientAppearance;
import com.blackclover.mod.client.render.DarkShapes;
import com.blackclover.mod.client.render.DarkShapes.Pass;
import com.blackclover.mod.entity.LuciferoEntity;
import com.blackclover.mod.magic.gravity.GravityCombat;
import com.blackclover.mod.network.GravityFxPacket;
import com.blackclover.mod.network.GravityFxPacket.Shape;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Formes de gravite de Lucifero cote client, composees a partir des {@link GravityFxPacket} : geometrie additive
 * (passes VOID et GLOW de {@link DarkShapes}), vrais blocs arraches par le Renversement, particules, et l'aura
 * permanente autour de chaque Lucifero visible (voile sombre, pierres en orbite, fissures au sol).
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class GravityShapes {
    /** Violet de la gravite et son lisere clair. */
    private static final int VIOLET = 0x7A35D6, PALE = 0xCFB6FF, BLACK = DarkShapes.BLACK;
    /** Fondu de sortie commun, en ticks. */
    private static final int FADE = 8;
    /** Distance a laquelle formes et auras sont dessinees. */
    private static final double VIEW = 160, AURA_VIEW = 64;
    private static final Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1);
    private static final List<Active> ACTIVE = new ArrayList<>();
    private static final List<LivingEntity> DEVILS = new ArrayList<>();

    private GravityShapes() {}

    /** Une forme vue par ce client. */
    private static final class Active {
        final GravityFxPacket packet;
        final int seed;
        int age;
        /** Singularite : arretee par son implosion ({@code IMPLODE} du meme lanceur et du meme indice). */
        int stopped = -1;
        /** Renversement : blocs a faire flotter, decodes une fois. */
        Debris[] debris;

        Active(GravityFxPacket packet) {
            this.packet = packet;
            this.seed = packet.owner() * 31 + (int) (packet.start().x * 7 + packet.start().z * 13);
        }

        float life() { return packet.ticks() + FADE; }

        float fade(float time) { return Mth.clamp((life() - time) / FADE, 0, 1); }
    }

    private record Debris(BlockState state, Vec3 base, double rise, float spin, Vec3 axis) {}

    public static void add(GravityFxPacket packet) {
        Active active = new Active(packet);
        if (packet.shape() == Shape.IMPLODE && packet.extra().length > 0) {
            for (Active other : ACTIVE) {
                if (other.packet.shape() == Shape.SINGULARITY && other.packet.owner() == packet.owner()
                        && other.packet.extra().length > 0 && other.packet.extra()[0] == packet.extra()[0]
                        && other.stopped < 0) other.stopped = other.age;
            }
        }
        if (packet.shape() == Shape.REVERSAL) active.debris = debris(packet);
        ACTIVE.add(active);
        burst(active);
    }

    public static boolean visible() {
        return !ACTIVE.isEmpty() || !DEVILS.isEmpty();
    }

    // ---------------------------------------------------------------------------------------------- tick

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            DEVILS.clear();
            return;
        }
        if (mc.isPaused()) return;
        for (Active active : ACTIVE) {
            active.age++;
            particles(mc.level, active);
        }
        ACTIVE.removeIf(active -> active.age > active.life());
        DEVILS.clear();
        if (mc.player != null) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity instanceof LivingEntity living && living.isAlive() && devil(living)
                        && living.distanceToSqr(mc.player) < AURA_VIEW * AURA_VIEW) {
                    DEVILS.add(living);
                    auraParticles(mc.level, living);
                }
            }
        }
    }

    private static boolean devil(LivingEntity living) {
        return living instanceof LuciferoEntity
                || living instanceof Player player && ClientAppearance.isLucifero(player.getId()) && !player.isSpectator();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE.clear();
        DEVILS.clear();
    }

    // ---------------------------------------------------------------------------------------------- dessin

    public static void draw(DarkShapes shapes, float partialTick) {
        for (Active active : ACTIVE) {
            if (active.packet.start().distanceToSqr(shapes.camera()) > VIEW * VIEW
                    && active.packet.end().distanceToSqr(shapes.camera()) > VIEW * VIEW) continue;
            float time = active.age + partialTick;
            switch (active.packet.shape()) {
                case FINGER -> finger(shapes, active, time);
                case IMPACT -> impact(shapes, active.packet.start(), active.packet.size(), time, active.life());
                case CRUSH -> crush(shapes, active, time);
                case SINGULARITY -> singularity(shapes, active, time);
                case IMPLODE -> implode(shapes, active, time);
                case REVERSAL -> reversal(shapes, active, time);
                case SLAM -> slam(shapes, active, time);
                case RING -> ring(shapes, active, time, partialTick);
                case PULL -> pull(shapes, active, time, partialTick);
                case FIST -> fist(shapes, active, time);
                case CHARGE -> charge(shapes, active, time);
                case ENTRANCE -> entrance(shapes, active, time);
                case PRESSURE -> pressure(shapes, active, time);
                case POSE -> { }
            }
        }
        for (LivingEntity devil : DEVILS) aura(shapes, devil, partialTick);
    }

    /** Index du Roi : une colonne de pression tombe du ciel sur le point touche, la ligne de visee vibre. */
    private static void finger(DarkShapes s, Active a, float time) {
        Vec3 end = a.packet.end();
        float alpha = a.fade(time);
        float fall = Mth.clamp(time / 3, 0, 1);
        Vec3 top = end.add(0, 14 - 12 * fall, 0);
        s.strip(Pass.VOID, new Vec3[]{top.add(0, 6, 0), top, end}, 2.6f, BLACK, .55f * alpha);
        s.strip(Pass.GLOW, new Vec3[]{top.add(0, 6, 0), top, end}, 1.1f, VIOLET, .9f * alpha);
        s.strip(Pass.GLOW, new Vec3[]{a.packet.start(), a.packet.start().lerp(end, .5), end}, .18f, PALE, .7f * alpha);
        groundRings(s, end, 1.2f + time * .45f, 3, alpha);
    }

    private static void impact(DarkShapes s, Vec3 at, float radius, float time, float life) {
        float t = Mth.clamp(time / life, 0, 1);
        float alpha = 1 - t;
        float r = radius * (.4f + 1.6f * (1 - (1 - t) * (1 - t)));
        s.disc(Pass.VOID, at.add(0, .05, 0), X, Z, r * .8f, BLACK, .7f * alpha, 0);
        s.ring(Pass.GLOW, at.add(0, .08, 0), X, Z, r, .35f + radius * .12f, VIOLET, alpha);
        s.ring(Pass.GLOW, at.add(0, .1, 0), X, Z, r * .6f, .2f, PALE, .8f * alpha);
        s.disc(Pass.VOID, at.add(0, radius * .5, 0), s.right, s.up, radius * .7f * (1 - t), BLACK, .6f * alpha, 0);
    }

    /** Pression du Roi demon : la zone s'assombrit, des anneaux descendent sans cesse et des traits tombent. */
    private static void crush(DarkShapes s, Active a, float time) {
        Vec3 center = a.packet.start();
        float radius = a.packet.size();
        float alpha = Math.min(1, time / 4) * a.fade(time);
        s.disc(Pass.VOID, center.add(0, .06, 0), X, Z, radius, BLACK, .5f * alpha, .12f * alpha);
        s.ring(Pass.GLOW, center.add(0, .08, 0), X, Z, radius, .6f, VIOLET, .8f * alpha);
        for (int i = 0; i < 4; i++) {
            float phase = (time * .08f + i / 4f) % 1;
            float height = 9 * (1 - phase);
            s.ring(Pass.GLOW, center.add(0, height, 0), X, Z, radius * (.55f + .45f * phase), .3f, VIOLET,
                    .5f * alpha * Mth.sin(phase * Mth.PI));
        }
        for (int i = 0; i < 28; i++) {
            float angle = DarkShapes.noise(a.seed, i) * Mth.TWO_PI;
            float distance = Mth.sqrt(DarkShapes.noise(a.seed, i + 100)) * radius;
            float phase = (time * .16f + DarkShapes.noise(a.seed, i + 200)) % 1;
            Vec3 foot = center.add(Mth.cos(angle) * distance, 0, Mth.sin(angle) * distance);
            Vec3 head = foot.add(0, 7 * (1 - phase) + 1.5, 0);
            s.strip(Pass.GLOW, new Vec3[]{head, head.add(0, -1.6, 0)}, .12f, PALE, .6f * alpha);
        }
        cracks(s, center, radius * .9f, 10, a.seed, alpha);
    }

    /** Singularite : une sphere noire cernee de violet, avec son disque d'accretion, file en ligne droite. */
    private static void singularity(DarkShapes s, Active a, float time) {
        Vec3 start = a.packet.start(), end = a.packet.end();
        Vec3 direction = end.subtract(start).normalize();
        float flight = a.stopped >= 0 ? a.stopped : time;
        double distance = Math.min(start.distanceTo(end), flight * GravityCombat.SINGULARITY_SPEED);
        Vec3 at = start.add(direction.scale(distance));
        float alpha = a.stopped >= 0 ? Mth.clamp(1 - (time - a.stopped) / 2, 0, 1) : a.fade(time);
        float radius = a.packet.size() * Math.min(1, time / 3);
        sphere(s, at, radius, alpha);
        Vec3 side = direction.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-4) side = X;
        side = side.normalize();
        Vec3 tilt = direction.cross(side).normalize();
        s.ring(Pass.GLOW, at, side, tilt.scale(.35).add(direction.scale(.65)).normalize(), radius * 1.8f, .35f, VIOLET, .7f * alpha);
        // Le sillage : le tunnel fore laisse une trainee qui se dissipe.
        Vec3 tail = start.add(direction.scale(Math.max(0, distance - 10)));
        s.strip(Pass.VOID, new Vec3[]{tail, tail.lerp(at, .5), at}, radius * 1.4f, BLACK, .35f * alpha);
    }

    private static void sphere(DarkShapes s, Vec3 at, float radius, float alpha) {
        s.disc(Pass.VOID, at, s.right, s.up, radius, BLACK, alpha, .95f * alpha);
        s.ring(Pass.GLOW, at, s.right, s.up, radius * 1.05f, radius * .35f, VIOLET, alpha);
        s.ring(Pass.GLOW, at, s.right, s.up, radius * 1.02f, radius * .1f, PALE, .8f * alpha);
    }

    /** Implosion : la sphere se contracte, puis une onde violette repart et le sol se marque. */
    private static void implode(DarkShapes s, Active a, float time) {
        Vec3 at = a.packet.start();
        float radius = a.packet.size();
        if (time < 5) {
            sphere(s, at, radius * (1 - time / 5) + .3f, 1);
            for (int i = 0; i < 8; i++) {
                float angle = i * Mth.TWO_PI / 8 + time * .4f;
                Vec3 from = at.add(DarkShapes.direction(s.right, s.up, angle).scale(radius * 2.4f * (1 - time / 5)));
                s.strip(Pass.GLOW, new Vec3[]{from, from.lerp(at, .5), at}, .14f, PALE, .8f);
            }
        } else {
            float t = (time - 5) / Math.max(1, a.life() - 5);
            s.ring(Pass.GLOW, at, s.right, s.up, radius * (1 + 3 * t), .5f, VIOLET, 1 - t);
            impact(s, at, radius, time - 5, a.life() - 5);
        }
    }

    /** Renversement : un anneau au sol, et l'aura des blocs qui flottent (les blocs eux-memes : {@link #onRenderLevel}). */
    private static void reversal(DarkShapes s, Active a, float time) {
        Vec3 center = a.packet.start();
        float alpha = a.fade(time);
        s.ring(Pass.GLOW, center.add(0, .1, 0), X, Z, a.packet.size(), .5f, VIOLET, .8f * alpha);
        float lift = Mth.clamp(time / 8, 0, 1);
        s.ring(Pass.GLOW, center.add(0, (a.packet.end().y - center.y) * lift, 0), X, Z, a.packet.size() * .8f, .25f,
                PALE, .5f * alpha);
        s.disc(Pass.VOID, center.add(0, .05, 0), X, Z, a.packet.size(), BLACK, .35f * alpha, 0);
    }

    private static void slam(DarkShapes s, Active a, float time) {
        Vec3 ground = a.packet.end();
        impact(s, ground, a.packet.size(), time, a.life());
        float alpha = 1 - Mth.clamp(time / a.life(), 0, 1);
        for (int i = 0; i < 16; i++) {
            float angle = i * Mth.TWO_PI / 16;
            Vec3 foot = ground.add(Mth.cos(angle) * a.packet.size() * .6, 0, Mth.sin(angle) * a.packet.size() * .6);
            s.strip(Pass.GLOW, new Vec3[]{foot.add(0, 8, 0), foot.add(0, 4, 0), foot}, .3f, VIOLET, .7f * alpha);
        }
    }

    /** Anneau de gravite : deux anneaux inclines tournent autour de Lucifero ; un projectile renvoye jette un eclair. */
    private static void ring(DarkShapes s, Active a, float time, float partialTick) {
        float alpha = Math.min(1, time / 3) * a.fade(time);
        if (!a.packet.start().equals(a.packet.end())) {
            s.strip(Pass.GLOW, new Vec3[]{a.packet.start(), a.packet.start().lerp(a.packet.end(), .5), a.packet.end()},
                    .3f, PALE, alpha);
            return;
        }
        Entity owner = owner(a);
        Vec3 center = owner == null ? a.packet.start().add(0, 1, 0)
                : owner.getPosition(partialTick).add(0, owner.getBbHeight() * .5, 0);
        // Distorsion de l'espace (ch. 318, 325) : une sphere d'espace tordu l'enveloppe. Son bord, toujours face a la
        // camera, s'assombrit comme une lentille ; des meridiens qui ondulent en dessinent le volume.
        float radius = a.packet.size();
        float breathe = 1 + .04f * Mth.sin(time * .35f);
        s.disc(Pass.VOID, center, s.right, s.up, radius * breathe, BLACK, .04f * alpha, .42f * alpha);
        s.ring(Pass.GLOW, center, s.right, s.up, radius * breathe, .22f, VIOLET, .55f * alpha);
        s.ring(Pass.GLOW, center, s.right, s.up, radius * breathe * .97f, .05f, PALE, .7f * alpha);
        for (int i = 0; i < 4; i++) {
            float spin = time * (i % 2 == 0 ? .05f : -.04f) + i * Mth.PI / 4;
            float tilt = .55f + .25f * Mth.sin(time * .09f + i * 1.7f);
            Vec3 u = new Vec3(Mth.cos(spin), 0, Mth.sin(spin));
            Vec3 v = new Vec3(0, 1, 0).scale(Mth.cos(tilt)).add(u.cross(new Vec3(0, 1, 0)).scale(Mth.sin(tilt))).normalize();
            float wobble = 1 + .06f * Mth.sin(time * .5f + i * 2.1f);
            s.ring(Pass.GLOW, center, u, v, radius * breathe * wobble, .06f, i % 2 == 0 ? PALE : VIOLET, .45f * alpha);
        }
    }

    /** Poing du Roi : la cible attiree vers Lucifero par un lien de gravite ondulant. */
    private static void pull(DarkShapes s, Active a, float time, float partialTick) {
        Entity owner = owner(a);
        Entity target = a.packet.extra().length > 0 && Minecraft.getInstance().level != null
                ? Minecraft.getInstance().level.getEntity(a.packet.extra()[0]) : null;
        Vec3 from = owner == null ? a.packet.start() : owner.getPosition(partialTick).add(0, owner.getBbHeight() * .6, 0);
        Vec3 to = target == null ? a.packet.end() : target.getPosition(partialTick).add(0, target.getBbHeight() * .5, 0);
        float alpha = a.fade(time);
        Vec3[] points = new Vec3[10];
        Vec3 side = to.subtract(from).cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-4 ? X : side.normalize();
        for (int i = 0; i < points.length; i++) {
            float t = i / (points.length - 1f);
            points[i] = from.lerp(to, t).add(side.scale(Mth.sin(t * Mth.PI * 3 + time) * .3 * Mth.sin(t * Mth.PI)));
        }
        s.strip(Pass.VOID, points, .7f, BLACK, .6f * alpha);
        s.strip(Pass.GLOW, points, .25f, VIOLET, alpha);
        if (target != null) s.ring(Pass.GLOW, to, s.right, s.up, target.getBbWidth() * 1.2f, .2f, PALE, .8f * alpha);
    }

    /** Coup du Poing : des ondes de choc s'ouvrent en cone dans l'axe du coup. */
    private static void fist(DarkShapes s, Active a, float time) {
        Vec3 start = a.packet.start(), end = a.packet.end();
        Vec3 direction = end.subtract(start).normalize();
        Vec3 u = direction.cross(new Vec3(0, 1, 0));
        u = u.lengthSqr() < 1e-4 ? X : u.normalize();
        Vec3 v = direction.cross(u).normalize();
        float t = Mth.clamp(time / a.life(), 0, 1);
        for (int i = 0; i < 3; i++) {
            float k = Mth.clamp(t * 1.6f - i * .15f, 0, 1);
            Vec3 at = start.add(direction.scale(k * start.distanceTo(end) * (1 + i * .5)));
            s.ring(Pass.GLOW, at, u, v, a.packet.size() * (.6f + k * 1.8f), .3f, i == 0 ? PALE : VIOLET, (1 - k) * .9f);
        }
        s.disc(Pass.VOID, start, u, v, a.packet.size() * 1.4f * (1 - t), BLACK, .7f * (1 - t), 0);
    }

    /** Charge de l'ultime : des anneaux convergent vers Lucifero. */
    private static void charge(DarkShapes s, Active a, float time) {
        float t = Mth.clamp(time / a.life(), 0, 1);
        Vec3 center = a.packet.start();
        s.ring(Pass.GLOW, center, X, Z, a.packet.size() * (1 - t), .4f, VIOLET, .8f * Mth.sin(t * Mth.PI));
        s.ring(Pass.GLOW, center, s.right, s.up, a.packet.size() * .6f * (1 - t), .2f, PALE, .7f * Mth.sin(t * Mth.PI));
    }

    /** Apparition : une sphere noire s'ouvre au-dessus du point d'arrivee et l'encre en coule jusqu'au sol. */
    private static void entrance(DarkShapes s, Active a, float time) {
        Vec3 feet = a.packet.start(), top = a.packet.end();
        float open = Mth.clamp(time / 15, 0, 1);
        float close = Mth.clamp((a.packet.ticks() - time) / 15, 0, 1);
        float radius = 3.2f * open * open * (3 - 2 * open) * close;
        sphere(s, top, radius, 1);
        for (int i = 0; i < 9; i++) {
            float angle = DarkShapes.noise(a.seed, i) * Mth.TWO_PI;
            float reach = Mth.clamp((time - 6 - i) / 20, 0, 1) * close;
            Vec3 from = top.add(Mth.cos(angle) * radius * .6, -radius * .5, Mth.sin(angle) * radius * .6);
            Vec3 to = from.lerp(new Vec3(from.x, feet.y, from.z), reach);
            s.strip(Pass.VOID, new Vec3[]{from, from.lerp(to, .5), to}, .25f + .2f * DarkShapes.noise(a.seed, i + 9),
                    BLACK, .85f * close);
        }
        s.disc(Pass.VOID, feet.add(0, .05, 0), X, Z, a.packet.size() * .4f * open, BLACK, .55f * close, 0);
    }

    /** Onde d'arrivee du boss : un anneau court au sol et ouvre des fissures rayonnantes. */
    private static void pressure(DarkShapes s, Active a, float time) {
        Vec3 center = a.packet.start();
        float t = Mth.clamp(time / 14, 0, 1);
        float alpha = a.fade(time);
        s.ring(Pass.GLOW, center.add(0, .1, 0), X, Z, a.packet.size() * t, 1.2f, VIOLET, (1 - t) * .9f + .1f * alpha);
        s.disc(Pass.VOID, center.add(0, .05, 0), X, Z, a.packet.size() * t, BLACK, .4f * alpha, .05f * alpha);
        cracks(s, center, a.packet.size() * .5f * t, 14, a.seed, alpha);
    }

    /** Aura permanente : voile noir, pierres en orbite, fissures sous les pieds. */
    private static void aura(DarkShapes s, LivingEntity devil, float partialTick) {
        Vec3 feet = devil.getPosition(partialTick);
        float height = devil.getBbHeight();
        float time = devil.tickCount + partialTick;
        boolean boss = devil instanceof LuciferoEntity;
        float strength = boss && ((LuciferoEntity) devil).phase() >= 2 ? 1.4f : 1;
        s.disc(Pass.VOID, feet.add(0, height * .55, 0), s.right, s.up, height * .75f * strength, BLACK, .3f, 0);
        s.ring(Pass.GLOW, feet.add(0, height * .55, 0), s.right, s.up, height * .7f * strength, .25f, VIOLET,
                .18f + .06f * Mth.sin(time * .15f));
        int stones = boss ? 8 : 5;
        for (int i = 0; i < stones; i++) {
            float angle = time * .05f + i * Mth.TWO_PI / stones;
            double radius = (1.3 + .5 * DarkShapes.noise(devil.getId(), i)) * strength;
            double y = height * (.2 + .6 * DarkShapes.noise(devil.getId(), i + 10)) + Math.sin(time * .07 + i) * .2;
            Vec3 at = feet.add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
            float size = .08f + .07f * DarkShapes.noise(devil.getId(), i + 20);
            Vec3 u = new Vec3(Math.cos(angle * 2), 0, Math.sin(angle * 2)).scale(size);
            s.box(at, u, new Vec3(0, size, 0), new Vec3(-u.z, 0, u.x), 0x2A2430, .95f);
        }
        if (devil.onGround() || boss) {
            double ground = groundBelow(devil, feet);
            cracks(s, new Vec3(feet.x, ground, feet.z), 1.8f * strength, 7, devil.getId(), .6f);
        }
    }

    private static double groundBelow(LivingEntity devil, Vec3 feet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return feet.y;
        BlockPos pos = BlockPos.containing(feet);
        for (int i = 0; i < 6; i++, pos = pos.below()) {
            if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) return pos.getY() + .02;
        }
        return feet.y;
    }

    // ---------------------------------------------------------------------------------------------- aides

    private static void groundRings(DarkShapes s, Vec3 at, float radius, int count, float alpha) {
        for (int i = 0; i < count; i++) {
            s.ring(Pass.GLOW, at.add(0, .08, 0), X, Z, radius * (1 - i * .28f), .25f, i == 0 ? VIOLET : PALE,
                    alpha * (1 - i * .25f));
        }
    }

    /** Fissures noires rayonnantes au sol, dentelees et stables d'une image a l'autre. */
    private static void cracks(DarkShapes s, Vec3 center, float radius, int count, int seed, float alpha) {
        for (int i = 0; i < count; i++) {
            float angle = i * Mth.TWO_PI / count + DarkShapes.noise(seed, i) * .5f;
            float length = radius * (.6f + .4f * DarkShapes.noise(seed, i + 40));
            Vec3[] points = new Vec3[5];
            for (int k = 0; k < points.length; k++) {
                float t = k / (points.length - 1f);
                float wobble = (DarkShapes.noise(seed, i * 7 + k) - .5f) * .5f;
                points[k] = center.add(Mth.cos(angle + wobble) * length * t, .04, Mth.sin(angle + wobble) * length * t);
            }
            s.strip(Pass.VOID, points, .22f, BLACK, .8f * alpha);
            s.strip(Pass.GLOW, points, .08f, VIOLET, .5f * alpha);
        }
    }

    private static Entity owner(Active a) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? null : level.getEntity(a.packet.owner());
    }

    private static Debris[] debris(GravityFxPacket packet) {
        int[] extra = packet.extra();
        RandomSource random = RandomSource.create(packet.owner() * 17L + extra.length);
        Debris[] list = new Debris[extra.length / 2];
        Vec3 center = packet.start();
        for (int i = 0; i < list.length; i++) {
            int key = extra[i * 2];
            int dx = (key & 127) - 64, dy = (key >> 7 & 127) - 64, dz = (key >> 14 & 127) - 64;
            BlockState state = Block.stateById(extra[i * 2 + 1]);
            Vec3 base = new Vec3(Mth.floor(center.x) + dx, Mth.floor(center.y) + dy, Mth.floor(center.z) + dz);
            double rise = (packet.end().y - center.y) * (.5 + random.nextDouble() * .9);
            Vec3 axis = new Vec3(random.nextDouble() - .5, random.nextDouble() - .5, random.nextDouble() - .5).normalize();
            list[i] = new Debris(state, base, rise, (random.nextFloat() - .5f) * 6, axis);
        }
        return list;
    }

    /** Les vrais blocs arraches par le Renversement : ils montent en tournant, flottent, puis retombent d'un coup. */
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        var blocks = mc.getBlockRenderer();
        float partialTick = event.getPartialTick();
        for (Active active : ACTIVE) {
            if (active.debris == null) continue;
            float time = active.age + partialTick;
            float slam = active.packet.ticks();
            for (Debris debris : active.debris) {
                if (debris.state.getRenderShape() != RenderShape.MODEL) continue;
                double height;
                if (time < slam) height = debris.rise * Mth.clamp(time / 10, 0, 1) + Math.sin(time * .2 + debris.spin) * .15;
                else height = debris.rise * (1 - Mth.clamp((time - slam) / 3, 0, 1));
                if (time > slam + 3) continue;
                Vec3 at = debris.base.add(.5, height + .5, .5);
                pose.pushPose();
                pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
                float angle = Math.min(time, slam) * debris.spin * .02f;
                pose.mulPose(new org.joml.Quaternionf().rotateAxis(angle, (float) debris.axis.x, (float) debris.axis.y,
                        (float) debris.axis.z));
                pose.translate(-.5, -.5, -.5);
                int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(at));
                blocks.renderSingleBlock(debris.state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
        buffers.endBatch();
    }

    // ---------------------------------------------------------------------------------------------- particules

    /** Eclat a l'arrivee d'une forme : poussiere et eclats du sol touche. */
    private static void burst(Active active) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        GravityFxPacket packet = active.packet;
        switch (packet.shape()) {
            case IMPACT, SLAM, IMPLODE -> debrisBurst(level, packet.start(), packet.size(), 24);
            case PRESSURE -> debrisBurst(level, packet.start(), packet.size() * .4f, 60);
            default -> { }
        }
    }

    /**
     * Gerbe d'eclats et de poussiere au sol. Pas de grosse fumee vanilla : ses carres pixelises derivaient jusqu'a la
     * camera et bouchaient l'image (captures du 2026-12-07, GUIDE_01 section 6). Rien ne nait pres de la camera.
     */
    private static void debrisBurst(ClientLevel level, Vec3 at, float radius, int count) {
        RandomSource random = level.random;
        BlockState ground = level.getBlockState(BlockPos.containing(at).below());
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2, distance = random.nextDouble() * radius;
            double x = at.x + Math.cos(angle) * distance, z = at.z + Math.sin(angle) * distance;
            if (camera.distanceToSqr(x, at.y + 1, z) < 25) continue;
            if (!ground.isAir()) {
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, at.y + .2, z,
                        Math.cos(angle) * .3, .4 + random.nextDouble() * .5, Math.sin(angle) * .3);
            }
            if (i % 3 == 0) level.addParticle(ParticleTypes.POOF, x, at.y + .3, z, Math.cos(angle) * .05, .04, Math.sin(angle) * .05);
        }
    }

    private static void particles(ClientLevel level, Active active) {
        GravityFxPacket packet = active.packet;
        RandomSource random = level.random;
        switch (packet.shape()) {
            case CRUSH -> {
                if (active.age > packet.ticks()) return;
                for (int i = 0; i < 6; i++) {
                    double angle = random.nextDouble() * Math.PI * 2, distance = Math.sqrt(random.nextDouble()) * packet.size();
                    level.addParticle(ParticleTypes.ASH, packet.start().x + Math.cos(angle) * distance,
                            packet.start().y + 4 + random.nextDouble() * 4, packet.start().z + Math.sin(angle) * distance,
                            0, -.8, 0);
                }
            }
            case ENTRANCE -> {
                if (active.age > packet.ticks()) return;
                Vec3 top = packet.end();
                for (int i = 0; i < 3; i++) {
                    level.addParticle(ParticleTypes.SQUID_INK, top.x + (random.nextDouble() - .5) * 3, top.y - 1.5,
                            top.z + (random.nextDouble() - .5) * 3, 0, -.25, 0);
                }
            }
            case SINGULARITY -> {
                if (active.stopped >= 0) return;
                Vec3 direction = packet.end().subtract(packet.start()).normalize();
                Vec3 at = packet.start().add(direction.scale(Math.min(packet.start().distanceTo(packet.end()),
                        active.age * GravityCombat.SINGULARITY_SPEED)));
                for (int i = 0; i < 4; i++) {
                    level.addParticle(ParticleTypes.PORTAL, at.x + random.nextGaussian(), at.y + random.nextGaussian(),
                            at.z + random.nextGaussian(), 0, 0, 0);
                }
            }
            case REVERSAL -> {
                if (active.age < packet.ticks() && active.age % 3 == 0) {
                    level.addParticle(ParticleTypes.REVERSE_PORTAL, packet.start().x + random.nextGaussian() * packet.size() * .4,
                            packet.start().y + .3, packet.start().z + random.nextGaussian() * packet.size() * .4, 0, .3, 0);
                }
            }
            default -> { }
        }
    }

    private static void auraParticles(ClientLevel level, LivingEntity devil) {
        if (devil.tickCount % 3 != 0) return;
        RandomSource random = level.random;
        AABB box = devil.getBoundingBox();
        level.addParticle(ParticleTypes.SMOKE, box.minX + random.nextDouble() * box.getXsize(), box.minY + .1,
                box.minZ + random.nextDouble() * box.getZsize(), 0, .02, 0);
    }
}
