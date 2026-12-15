package com.blackclover.mod.client.shadow;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.CharacterClips;
import com.blackclover.mod.client.ClientForms;
import com.blackclover.mod.client.render.DarkShapes;
import com.blackclover.mod.client.render.DarkShapes.Pass;
import com.blackclover.mod.magic.shadow.NachtForms;
import com.blackclover.mod.network.ShadowFxPacket;
import com.blackclover.mod.network.ShadowFxPacket.Clip;
import com.blackclover.mod.network.ShadowFxPacket.Shape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
 * Ombres de Nacht cote client, composees a partir des {@link ShadowFxPacket} : taches posees sur le terrain
 * ({@link ShadowStain}), volumes sombres dans les passes de {@link DarkShapes}, modeles sans entite ({@link ShadowProps})
 * et clips du lanceur. Le noir est melange, jamais additif ; seul le lisere bleu-gris eclaire.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class ShadowFx {
    /** Lisere froid de l'ombre, et sa pointe claire. */
    static final int RIM = 0x6F8AB8, PALE = 0xC9DAF2, BLACK = DarkShapes.BLACK;
    private static final int FADE = 8;
    private static final double VIEW = 160, SENSE_RANGE = 32;
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);

    private static final List<Active> ACTIVE = new ArrayList<>();
    private static final List<LivingEntity> SENSED = new ArrayList<>();
    /** Boucliers brises : etre, puis indice, vers le tick client ou il se reforme. */
    private static final Map<Integer, int[]> SHIELDS = new HashMap<>();
    private static int clock;

    private ShadowFx() {}

    private static final class Active {
        final ShadowFxPacket packet;
        final int seed;
        ShadowStain stain;
        Vec3[] path;
        int age;

        Active(ShadowFxPacket packet) {
            this.packet = packet;
            this.seed = packet.owner() * 31 + (int) (packet.start().x * 7 + packet.start().z * 13);
        }

        /** Fin annoncee, sans le fondu ; une coupure l'avance. */
        int end = -1;

        float life() { return (end >= 0 ? end : packet.ticks()) + FADE; }

        float fade(float time) { return Mth.clamp((life() - time) / FADE, 0, 1); }
    }

    public static void play(ShadowFxPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        switch (packet.shape()) {
            case CLIP -> {
                Clip[] clips = Clip.values();
                if (packet.target() < 0) CharacterClips.clear(packet.owner());
                else if (packet.target() < clips.length) CharacterClips.play(packet.owner(), clips[packet.target()].clip(), packet.ticks());
            }
            case CLEAR -> clear(packet.owner(), packet.target() < 0);
            case HAND -> hands(packet);
            case TOMB -> ShadowProps.add(new ShadowProps.Prop("nacht_tomb", "seal", 110, packet.owner(), packet.start(),
                    heading(packet.end().subtract(packet.start())), 1.15f, packet.ticks() + 14));
            case ROOSTER -> {
                var rooster = new ShadowProps.Prop("nacht_rooster", "cry", 32, packet.owner(), packet.start(),
                        heading(packet.end()), 1, packet.ticks()).follow(packet.target());
                ShadowProps.add(rooster);
                ACTIVE.add(new Active(packet));
            }
            case SHIELD -> {
                int[] down = SHIELDS.computeIfAbsent(packet.owner(), unused -> new int[4]);
                if (packet.target() >= 0 && packet.target() < 4) down[packet.target()] = clock + packet.ticks();
                ACTIVE.add(new Active(new ShadowFxPacket(Shape.BURST, packet.owner(), between(packet), packet.end(), 1.2f, 10, -1)));
            }
            default -> {
                Active active = new Active(packet);
                if (packet.shape() == Shape.POOL) active.stain = new ShadowStain(level, packet.start(), packet.size(), active.seed);
                if (packet.shape() == Shape.CREEP) active.path = path(level, packet);
                ACTIVE.add(active);
            }
        }
        if (packet.shape() == Shape.BURST || packet.shape() == Shape.POOL) smoke(level, packet);
    }

    /** Le bouclier touche est celui tourne vers l'agresseur : l'eclat est entre les deux. */
    private static Vec3 between(ShadowFxPacket packet) {
        Vec3 toward = packet.end().subtract(packet.start());
        return toward.lengthSqr() < 1e-4 ? packet.start() : packet.start().add(toward.normalize().scale(1.1));
    }

    /** Bouclier de l'Union des quatre demons brise, pas encore reforme. */
    public static boolean shieldDown(int entityId, int index) {
        int[] down = SHIELDS.get(entityId);
        return down != null && down[index] > clock;
    }

    private static float heading(Vec3 toward) {
        return toward.horizontalDistanceSqr() < 1e-6 ? 0 : (float) (Mth.atan2(toward.z, toward.x) * Mth.RAD_TO_DEG) - 90;
    }

    /** Trois mains autour de la proie, tournees vers elle. */
    private static void hands(ShadowFxPacket packet) {
        Entity target = Minecraft.getInstance().level.getEntity(packet.target());
        double reach = (target == null ? .6 : target.getBbWidth()) * .5 + .5;
        float scale = Mth.clamp(packet.size() / 1.9f, .6f, 4);
        boolean brief = packet.ticks() < 28;
        for (int i = 0; i < 3; i++) {
            Vec3 out = Vec3.directionFromRotation(0, packet.owner() * 47 + 20 + i * 120);
            ShadowProps.add(new ShadowProps.Prop("nacht_shadow_hand", brief ? "grab" : "hold", brief ? 32 : 40, packet.owner(),
                    packet.start().add(out.scale(reach * Math.max(1, scale * .7))), heading(out.scale(-1)), scale, packet.ticks() + 4));
        }
    }

    private static void clear(int owner, boolean everything) {
        ShadowProps.sink(owner);
        if (!everything) return;
        for (Active active : ACTIVE) {
            if (active.packet.owner() == owner && active.end < 0 && active.age < active.packet.ticks()) active.end = active.age;
        }
    }

    // ---------------------------------------------------------------------------------------------- tick

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            reset();
            return;
        }
        if (mc.isPaused()) return;
        clock++;
        for (Active active : ACTIVE) active.age++;
        // Un lanceur mort ou disparu (tue, retire) ne tient plus son ombre : elle se defait comme a la fin du sort.
        if (clock % 5 == 0 && mc.player != null) {
            java.util.Set<Integer> gone = new java.util.HashSet<>();
            for (Active active : ACTIVE) {
                if (active.end >= 0 || active.age < 5) continue;
                var owner = mc.level.getEntity(active.packet.owner());
                if (owner != null ? !owner.isAlive() : mc.player.position().distanceTo(active.packet.start()) < 48) gone.add(active.packet.owner());
            }
            for (int owner : gone) clear(owner, true);
        }
        ACTIVE.removeIf(active -> active.age > active.life());
        if (clock % 200 == 0) SHIELDS.entrySet().removeIf(entry -> mc.level.getEntity(entry.getKey()) == null);
        ShadowProps.tick();
        SENSED.clear();
        if (mc.player != null) sense(mc.level, mc.player);
    }

    /** Felis voit les etres proches a travers les murs ; sur son terrain de chasse, Nacht voit tous ceux qui y sont. */
    private static void sense(ClientLevel level, LocalPlayer player) {
        boolean felis = ClientForms.active(player.getId()) == NachtForms.FELIS;
        Active prison = null;
        for (Active active : ACTIVE) {
            if (active.packet.shape() == Shape.DARKNESS && active.packet.owner() == player.getId() && active.end < 0) prison = active;
        }
        if (!felis && prison == null) return;
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || living == player || !living.isAlive() || living.isInvisible()
                    || living.isSpectator() || living instanceof net.minecraft.world.entity.decoration.ArmorStand) continue;
            boolean seen = felis && living.distanceToSqr(player) < SENSE_RANGE * SENSE_RANGE
                    || prison != null && living.position().distanceTo(where(prison, 1)) < prison.packet.size() + 1;
            if (seen) SENSED.add(living);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { reset(); }

    private static void reset() {
        ACTIVE.clear();
        SENSED.clear();
        SHIELDS.clear();
        ShadowProps.reset();
    }

    private static void smoke(ClientLevel level, ShadowFxPacket packet) {
        boolean burst = packet.shape() == Shape.BURST;
        int count = burst ? 14 : Math.min(40, (int) (packet.size() * 5));
        var random = level.random;
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2, reach = burst ? .2 : Math.sqrt(random.nextDouble()) * packet.size();
            double speed = burst ? .12 : .01;
            level.addParticle(ParticleTypes.SMOKE, packet.start().x + Math.cos(angle) * reach,
                    packet.start().y + (burst ? random.nextDouble() * packet.size() : .1), packet.start().z + Math.sin(angle) * reach,
                    Math.cos(angle) * speed, burst ? random.nextDouble() * .1 : .03, Math.sin(angle) * speed);
        }
    }

    // ---------------------------------------------------------------------------------------------- dessin

    public static boolean visible() { return !ACTIVE.isEmpty() || !SENSED.isEmpty() || FourDevilsClient.visible(); }

    public static void draw(DarkShapes s, float partialTick) {
        for (Active active : ACTIVE) {
            if (active.packet.start().distanceTo(s.camera()) > VIEW + active.packet.size()) continue;
            float time = active.age + partialTick;
            switch (active.packet.shape()) {
                case POOL -> active.stain.draw(s, time, ease(time / 5), active.fade(time), RIM);
                case CREEP -> creep(s, active, time);
                case DOORS -> {
                    door(s, active, time, active.packet.start(), active.packet.end());
                    door(s, active, time, active.packet.end(), active.packet.start());
                }
                case DARKNESS -> darkness(s, active, time, partialTick);
                case ROOSTER -> cry(s, active, time, partialTick);
                case CLAW -> claw(s, active, time);
                case TRAIL -> trail(s, active, time);
                case BURST -> burst(s, active, time);
                default -> {}
            }
        }
        for (LivingEntity living : SENSED) outline(s, living, partialTick);
        FourDevilsClient.draw(s, partialTick);
    }

    static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return 1 - (1 - t) * (1 - t);
    }

    private static Vec3 where(Active active, float partialTick) {
        Entity followed = active.packet.target() < 0 ? null : Minecraft.getInstance().level.getEntity(active.packet.target());
        return followed == null ? active.packet.start() : followed.getPosition(partialTick);
    }

    /** Voile plein ecran devant la camera : assombrit ce qui est deja dessine, sous les ombres qui suivent. */
    static void veil(DarkShapes s, int rgb, float alpha) {
        Vec3 forward = new Vec3(Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector());
        Vec3 middle = s.camera().add(forward.scale(.25)), u = s.right.scale(2), v = s.up.scale(2);
        s.quad(Pass.VOID, middle.subtract(u).subtract(v), middle.add(u).subtract(v), middle.add(u).add(v), middle.subtract(u).add(v),
                rgb, alpha, alpha, alpha, alpha);
    }

    /** Points du sol entre les pieds du lanceur et le but, releves une fois. */
    private static Vec3[] path(ClientLevel level, ShadowFxPacket packet) {
        double length = packet.start().distanceTo(packet.end());
        int points = Mth.clamp((int) (length * 2), 3, 120);
        Vec3[] path = new Vec3[points + 1];
        Vec3 side = packet.end().subtract(packet.start()).cross(Y);
        side = side.lengthSqr() < 1e-6 ? X : side.normalize();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i <= points; i++) {
            double t = i / (double) points;
            Vec3 at = packet.start().lerp(packet.end(), t)
                    .add(side.scale(Math.sin(t * length * .8) * .35 * Math.sin(Math.PI * t)));
            double y = at.y;
            for (int step = 3; step >= -4; step--) {
                cursor.set(Mth.floor(at.x), Mth.floor(at.y) + step, Mth.floor(at.z));
                var shape = level.getBlockState(cursor).getCollisionShape(level, cursor);
                if (!shape.isEmpty()) {
                    y = cursor.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
                    break;
                }
            }
            path[i] = new Vec3(at.x, y + .03, at.z);
        }
        return path;
    }

    /** Une langue d'ombre file au sol ; sa queue s'efface derriere elle. */
    private static void creep(DarkShapes s, Active active, float time) {
        Vec3[] path = active.path;
        float head = ease(time / Math.max(1, active.packet.ticks())) * .4f + Mth.clamp(time / Math.max(1, active.packet.ticks()), 0, 1) * .6f;
        float alpha = active.fade(time), width = active.packet.size() * .5f;
        for (int i = 1; i < path.length; i++) {
            float t = i / (float) (path.length - 1), before = (i - 1) / (float) (path.length - 1);
            if (before > head) break;
            Vec3 side = path[i].subtract(path[i - 1]).cross(Y);
            side = side.lengthSqr() < 1e-8 ? X : side.normalize();
            double wideA = width * taper(head, before) * (.8 + .4 * DarkShapes.noise(active.seed, i - 1));
            double wideB = width * taper(head, t) * (.8 + .4 * DarkShapes.noise(active.seed, i));
            Vec3 a = path[i - 1].subtract(side.scale(wideA)), b = path[i - 1].add(side.scale(wideA));
            Vec3 c = path[i].add(side.scale(wideB)), d = path[i].subtract(side.scale(wideB));
            s.quad(Pass.VOID, a, b, c, d, BLACK, .92f * alpha, .92f * alpha, .92f * alpha, .92f * alpha);
            s.quad(Pass.GLOW, b, b.add(side.scale(.12)), c.add(side.scale(.12)), c, RIM, .6f * alpha, 0, 0, .6f * alpha);
            s.quad(Pass.GLOW, a, a.subtract(side.scale(.12)), d.subtract(side.scale(.12)), d, RIM, .6f * alpha, 0, 0, .6f * alpha);
        }
    }

    private static double taper(float head, float at) { return Mth.clamp((head - at) * 12, 0, 1) * (.45 + .55 * at / Math.max(.05, head)); }

    /** Porte d'ombre : un puits ovale, debout, dont la matiere tourne lentement vers le fond. */
    private static void door(DarkShapes s, Active active, float time, Vec3 feet, Vec3 other) {
        float open = ease(time / 6) * active.fade(time);
        if (open <= 0) return;
        Vec3 out = other.subtract(feet).multiply(1, 0, 1);
        out = out.lengthSqr() < 1e-4 ? Z : out.normalize();
        Vec3 u = out.cross(Y).scale(.95 * open), v = Y.scale(1.3 * open), center = feet.add(0, 1.32, 0);
        int segments = 28;
        for (int i = 0; i < segments; i++) {
            float from = Mth.TWO_PI * i / segments, to = Mth.TWO_PI * (i + 1) / segments;
            Vec3 a = center.add(DarkShapes.direction(u, v, from).scale(jag(active.seed, i, time)));
            Vec3 b = center.add(DarkShapes.direction(u, v, to).scale(jag(active.seed, (i + 1) % segments, time)));
            s.quad(Pass.VOID, center, a, b, center, BLACK, 1, .97f, .97f, 1);
            Vec3 a2 = center.add(a.subtract(center).scale(1.14)), b2 = center.add(b.subtract(center).scale(1.14));
            s.quad(Pass.GLOW, a, a2, b2, b, RIM, .75f * open, 0, 0, .75f * open);
        }
        for (int side = -1; side <= 1; side += 2) {
            Vec3 near = center.add(out.scale(.04 * side));
            for (int i = 0; i < 3; i++) {
                float depth = (time * .02f + i / 3f) % 1;
                s.ring(Pass.GLOW, near, u, v, (1 - depth) * .85f, .07f, RIM, .3f * open * Mth.sin(depth * Mth.PI));
            }
        }
        s.disc(Pass.VOID, feet.add(0, .03, 0), X, Z, 1.2f * open, BLACK, .9f * open, 0);
    }

    private static double jag(int seed, int i, float time) {
        return 1 + .05 * Math.sin(i * 2.4 + seed + time * .1) + .05 * (DarkShapes.noise(seed, i) - .5);
    }

    /** Terrain de chasse : une coupole d'ombre. Dedans, la nuit ; l'ombre de Nacht y voit plus clair que les autres. */
    private static void darkness(DarkShapes s, Active active, float time, float partialTick) {
        Vec3 center = where(active, partialTick);
        float alpha = active.fade(time), grow = ease(time / 12);
        double radius = active.packet.size() * grow;
        double inside = s.camera().distanceTo(center) - radius;
        int rows = 9, columns = 28;
        for (int row = 0; row < rows; row++) {
            double low = Math.PI / 2 * row / rows - .12, high = Math.PI / 2 * (row + 1) / rows - .12;
            for (int i = 0; i < columns; i++) {
                double from = Math.PI * 2 * i / columns, to = Math.PI * 2 * (i + 1) / columns;
                float shade = .86f * alpha;
                s.quad(Pass.VOID, dome(center, radius, low, from, active.seed, time), dome(center, radius, low, to, active.seed, time),
                        dome(center, radius, high, to, active.seed, time), dome(center, radius, high, from, active.seed, time),
                        BLACK, shade, shade, shade, shade);
            }
        }
        s.ring(Pass.GLOW, center.add(0, .12, 0), X, Z, (float) radius, .35f, RIM, .35f * alpha);
        if (inside < 0) {
            boolean mine = Minecraft.getInstance().player != null && active.packet.owner() == Minecraft.getInstance().player.getId();
            veil(s, 0x070A12, (mine ? .3f : .55f) * alpha * Mth.clamp((float) -inside, 0, 1) * grow);
        }
    }

    private static Vec3 dome(Vec3 center, double radius, double pitch, double turn, int seed, float time) {
        double wave = radius * (1 + .02 * Math.sin(turn * 5 + pitch * 4 + time * .05 + seed));
        return center.add(Math.cos(turn) * Math.cos(pitch) * wave, Math.sin(pitch) * wave * .8, Math.sin(turn) * Math.cos(pitch) * wave);
    }

    /** Cri du coq : trois ondes courtes, au sol et a hauteur de poitrine. */
    private static void cry(DarkShapes s, Active active, float time, float partialTick) {
        Vec3 center = where(active, partialTick);
        for (int i = 0; i < 3; i++) {
            float t = (time - 12 - i * 3) / 10;
            if (t <= 0 || t >= 1) continue;
            float radius = active.packet.size() * ease(t), alpha = 1 - t;
            s.ring(Pass.VOID, center.add(0, .08, 0), X, Z, radius, 1.1f, BLACK, .6f * alpha);
            s.ring(Pass.GLOW, center.add(0, .1 + i * .5, 0), X, Z, radius, .3f, PALE, .55f * alpha);
            s.ring(Pass.GLOW, center.add(0, 1.2, 0), X, Z, radius * .96f, .12f, RIM, .7f * alpha);
        }
    }

    /** Trois griffures paralleles, courbees autour de la cible. */
    private static void claw(DarkShapes s, Active active, float time) {
        Vec3 along = active.packet.end().subtract(active.packet.start());
        if (along.lengthSqr() < 1e-4) return;
        Vec3 forward = along.normalize(), side = forward.cross(Y);
        side = side.lengthSqr() < 1e-4 ? X : side.normalize();
        Vec3 up = side.cross(forward);
        Vec3 middle = active.packet.start().lerp(active.packet.end(), .45);
        float life = active.packet.ticks(), swing = ease(time / 3), alpha = 1 - Mth.clamp((time - 3) / life, 0, 1);
        double mirror = active.packet.size();
        Vec3 down = up.scale(-.85).add(side.scale(.55 * mirror)), across = up.scale(.5).add(side.scale(.8 * mirror));
        for (int i = -1; i <= 1; i++) {
            Vec3[] cut = new Vec3[9];
            for (int p = 0; p < cut.length; p++) {
                double t = (p / (double) (cut.length - 1)) * swing;
                cut[p] = middle.add(across.scale(i * .34)).add(down.scale((t - .5) * 2.1))
                        .add(forward.scale(.55 * Math.sin(Math.PI * t) - .2));
            }
            s.strip(Pass.VOID, cut, .26f, BLACK, .95f * alpha);
            s.strip(Pass.GLOW, cut, .09f, PALE, .85f * alpha);
        }
    }

    /** Sillage d'un deplacement par l'ombre : des lambeaux etires a hauteur d'homme. */
    private static void trail(DarkShapes s, Active active, float time) {
        // Son propre sillage, vu de ses yeux, converge sur la camera en un cone noir.
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && active.packet.owner() == mc.player.getId() && mc.options.getCameraType().isFirstPerson()) return;
        Vec3 from = active.packet.start(), to = active.packet.end();
        float alpha = 1 - Mth.clamp(time / (active.packet.ticks() + FADE), 0, 1);
        float tail = ease(time / active.packet.ticks()) * .7f;
        Vec3 side = to.subtract(from).cross(Y);
        side = side.lengthSqr() < 1e-4 ? X : side.normalize();
        for (int i = 0; i < 7; i++) {
            double height = .15 + i * .27, shift = (DarkShapes.noise(active.seed, i) - .5) * .9 * active.packet.size();
            Vec3[] line = new Vec3[7];
            for (int p = 0; p < line.length; p++) {
                double t = Mth.lerp(p / (double) (line.length - 1), tail, 1);
                line[p] = from.lerp(to, t).add(0, height, 0)
                        .add(side.scale(shift * (1 - t * .6) + .12 * Math.sin(t * 6 + i + time * .3)));
            }
            s.strip(Pass.VOID, line, .5f * active.packet.size(), BLACK, .8f * alpha);
            if (i % 2 == 0) s.strip(Pass.GLOW, line, .06f, RIM, .6f * alpha);
        }
    }

    /** Eclat : des echardes d'ombre partent en etoile et retombent. */
    private static void burst(DarkShapes s, Active active, float time) {
        float t = time / (active.packet.ticks() + FADE), alpha = 1 - t, size = active.packet.size();
        Vec3 center = active.packet.start().add(0, .6, 0);
        for (int i = 0; i < 12; i++) {
            double turn = DarkShapes.noise(active.seed, i) * Math.PI * 2, pitch = DarkShapes.noise(active.seed, i + 40) * 1.4 - .3;
            Vec3 out = new Vec3(Math.cos(turn) * Math.cos(pitch), Math.sin(pitch), Math.sin(turn) * Math.cos(pitch));
            double near = size * ease(t * 1.4f) * .8, far = size * (.35 + ease(t * 2) * 1.1);
            Vec3 drop = new Vec3(0, -t * t * 1.2, 0);
            Vec3[] shard = {center.add(out.scale(near)).add(drop), center.add(out.scale((near + far) / 2)).add(drop), center.add(out.scale(far)).add(drop)};
            s.strip(Pass.VOID, shard, .22f * size, BLACK, alpha);
            s.strip(Pass.GLOW, shard, .05f * size, PALE, .6f * alpha);
        }
    }

    /** Silhouette d'un etre senti a travers les murs. */
    private static void outline(DarkShapes s, LivingEntity living, float partialTick) {
        Vec3 center = living.getPosition(partialTick).add(0, living.getBbHeight() * .5, 0);
        float pulse = 1 + .05f * Mth.sin((living.tickCount + partialTick) * .25f);
        Vec3 u = s.right.scale(living.getBbWidth() * .8 * pulse), v = s.up.scale(living.getBbHeight() * .58 * pulse);
        s.disc(Pass.SENSE, center, u, v, 1, RIM, .05f, .3f);
        s.ring(Pass.SENSE, center, u, v, 1, .12f, PALE, .5f);
    }
}
