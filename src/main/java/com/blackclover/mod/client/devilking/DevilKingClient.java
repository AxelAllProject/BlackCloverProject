package com.blackclover.mod.client.devilking;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.ScreenFx;
import com.blackclover.mod.client.gravity.LuciferoPoses;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.gravity.DevilKingGravity;
import com.blackclover.mod.magic.gravity.DevilKingTimeline;
import com.blackclover.mod.magic.gravity.DevilKingTimeline.Column;
import com.blackclover.mod.magic.gravity.DevilKingTimeline.Secondary;
import com.blackclover.mod.magic.gravity.DevilKingTimeline.Slab;
import com.blackclover.mod.network.DevilKingPacket;
import com.blackclover.mod.network.GravityFxPacket.Pose;
import com.blackclover.mod.registry.ModParticles;
import com.blackclover.mod.registry.ModSounds;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.blackclover.mod.magic.gravity.DevilKingTimeline.*;

/**
 * Etat client des Gravites du Roi demon en cours. Chacune se deroule ici tick par tick, sur l'horloge du client
 * (GUIDE_01, section 3) : sons, particules, tremblements, vol et touches neutralisees de Lucifero quand c'est le
 * joueur local, capture des blocs des pans de terrain avant que le serveur ne les arrache.
 * {@link DevilKingCamera} et {@link DevilKingRenderer} lisent cet etat pour composer l'image.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class DevilKingClient {
    private static final int CANCEL_FADE = 14;
    private static final List<Active> ACTIVE = new ArrayList<>();

    private DevilKingClient() {}

    /** Un bloc d'un pan arrache, relatif au pivot du pan. */
    record Piece(float x, float y, float z, BlockState state) {}

    /** Les blocs d'un pan, captures avant l'arrachement ; {@code pivot} est leur centre de gravite au repos. */
    record Captured(Vec3 pivot, List<Piece> pieces, BlockState face) {}

    /** Une Gravite du Roi demon vue par ce client. */
    public static final class Active {
        public final DevilKingPacket packet;
        public final List<Secondary> secondaries;
        public final List<Slab> slabs;
        /** Direction horizontale de Lucifero vers la cible. */
        public final Vec3 heading;
        final double clearance;
        final RandomSource random;
        final Map<Integer, Captured> captured = new HashMap<>();
        private final Map<Integer, Vec3> landings = new HashMap<>();
        int age;
        int cancelledAt = -1;

        /**
         * Lance par un PNJ : le monde montre l'attaque (formes, pans, sons), mais pas sa mise en scene (bandes noires,
         * etalonnage, ciel, aide de cadrage). Un lanceur inconnu de ce client est traite comme un joueur.
         */
        public final boolean byNpc;

        Active(DevilKingPacket packet, ClientLevel level) {
            this.packet = packet;
            Entity known = level.getEntity(packet.casterId());
            this.byNpc = known != null && !(known instanceof net.minecraft.world.entity.player.Player);
            this.secondaries = DevilKingTimeline.secondaries(packet.seed(), packet.scale());
            this.slabs = DevilKingTimeline.slabs(packet.seed(), packet.scale());
            Vec3 flat = packet.target().subtract(packet.origin()).multiply(1, 0, 1);
            Entity caster = level.getEntity(packet.casterId());
            if (flat.lengthSqr() < 1) {
                flat = caster != null ? caster.getLookAngle().multiply(1, 0, 1) : new Vec3(0, 0, 1);
                if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1);
            }
            this.heading = flat.normalize();
            this.clearance = caster != null ? DevilKingGravity.clearance(level, caster, packet.origin()) : RISE_HEIGHT;
            this.random = RandomSource.create(packet.seed() ^ 0x2545F4914F6CDD1DL);
        }

        /** Temps ecoule en ticks, interpole. */
        public float time(float partial) { return age + partial; }

        /** 1 en temps normal, descend vers 0 apres une interruption. */
        public float presence(float partial) {
            if (cancelledAt < 0) return 1;
            return Mth.clamp(1 - (age + partial - cancelledAt) / CANCEL_FADE, 0, 1);
        }

        public boolean cancelled() { return cancelledAt >= 0; }

        public boolean mine() {
            var player = Minecraft.getInstance().player;
            return player != null && player.getId() == packet.casterId();
        }

        public Entity caster() {
            var level = Minecraft.getInstance().level;
            return level == null || packet.casterId() < 0 ? null : level.getEntity(packet.casterId());
        }

        /** Pieds de Lucifero : l'entite si elle est connue, sinon la courbe de vol depuis le point de depart. */
        public Vec3 casterPosition(float partial) {
            Entity caster = caster();
            return caster != null ? caster.getPosition(partial) : packet.origin().add(0, lift(time(partial), clearance), 0);
        }

        public Vec3 origin() { return packet.origin(); }

        public Vec3 target() { return packet.target(); }

        public double scale() { return packet.scale(); }

        /** Echelle des cadrages et des tailles visibles. */
        public double size() { return DevilKingTimeline.size(packet.scale()); }

        /** Centre de la singularite a ce tick. */
        public Vec3 sphere(float t) {
            return packet.target().add(0, singularityHeight(t, packet.scale()), 0);
        }

        /** Sol du cratere secondaire ou retombe un pan, lu une fois avant que le cratere ne s'ouvre. */
        Vec3 landing(int secondary) {
            return landings.computeIfAbsent(secondary, index -> {
                Vec3 at = secondaries.get(index).at(packet.target());
                var level = Minecraft.getInstance().level;
                if (level == null) return at;
                int x = Mth.floor(at.x), z = Mth.floor(at.z);
                int y = level.hasChunk(x >> 4, z >> 4) ? DevilKingTimeline.surface(level, x, z, Mth.floor(packet.target().y) - 1,
                        DevilKingTimeline.reach(packet.scale())) : Integer.MIN_VALUE;
                return new Vec3(at.x, y == Integer.MIN_VALUE ? at.y : y + 1, at.z);
            });
        }

        /** Pose d'un pan capture a ce tick (pivot et echelle), ou null s'il n'est pas a dessiner. */
        DevilKingTimeline.Pose pose(Slab slab, Captured captured, float t) {
            if (t < slab.tick()) return null;
            Vec3 landing = slab.falls() ? landing(slab.secondary()) : captured.pivot();
            int land = slab.falls() ? secondaries.get(slab.secondary()).tick() : END;
            var pose = slabPose(slab, packet.target(), captured.pivot(), landing, land, t, packet.scale());
            return pose.scale() <= .01 ? null : pose;
        }
    }

    public static List<Active> active() { return ACTIVE; }

    /** L'ultime lance par le joueur local, s'il y en a un. */
    public static Active mine() {
        for (Active active : ACTIVE) if (active.mine() && !active.cancelled()) return active;
        return null;
    }

    public static void receive(DevilKingPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (packet.cancel()) {
            for (Active active : ACTIVE) {
                if (active.packet.seed() == packet.seed() && !active.cancelled()) active.cancelledAt = active.age;
            }
            if (packet.casterId() >= 0) LuciferoPoses.clear(packet.casterId());
            return;
        }
        ACTIVE.removeIf(active -> active.packet.casterId() == packet.casterId() && packet.casterId() >= 0);
        Active active = new Active(packet, mc.level);
        ACTIVE.add(active);
        if (ACTIVE.size() > 3) ACTIVE.remove(0);
        // Les blocs des pans sont lus tout de suite, bien avant que le serveur ne les arrache (tick 80 et suivants).
        capture(mc.level, active);
        LuciferoPoses.play(packet.casterId(), Pose.DEVIL_KING_GRAVITY, RELEASE);
    }

    // ------------------------------------------------------------------ horloge

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }
        for (Active active : ACTIVE) {
            if (!active.cancelled()) events(mc.level, active);
            active.age++;
        }
        ACTIVE.removeIf(active -> active.age > END || active.cancelled() && active.age > active.cancelledAt + CANCEL_FADE);
        DevilKingCamera.tick();
        clouds(mc);
    }

    /** Le joueur qui incarne Lucifero suit la courbe de vol que le serveur impose a un PNJ. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !(event.player instanceof LocalPlayer player)) return;
        Active active = mine();
        if (active == null || active.age >= RELEASE || player.isPassenger()) return;
        double goal = active.origin().y + lift(active.age + 1, active.clearance);
        player.setDeltaMovement(0, Mth.clamp(goal - player.getY(), -1.2, 1.2), 0);
        player.fallDistance = 0;
    }

    /** Pendant l'ultime, Lucifero ne se deplace pas : les touches de deplacement sont neutralisees. */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        Active active = mine();
        if (active == null || active.age >= RELEASE) return;
        var input = event.getInput();
        input.forwardImpulse = 0;
        input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE.clear();
        DevilKingCamera.reset();
        clouds(Minecraft.getInstance());
    }

    private static CloudStatus savedClouds;

    /** Les nuages vanilla traverseraient le ciel du crepuscule : retires pendant l'ultime. */
    private static void clouds(Minecraft mc) {
        boolean hide = false;
        for (Active active : ACTIVE) {
            hide |= !active.byNpc && !active.cancelled() && active.age > 2 && active.age < END && witness(active) > 0;
        }
        var option = mc.options.cloudStatus();
        if (hide && savedClouds == null) {
            savedClouds = option.get();
            option.set(CloudStatus.OFF);
        } else if (!hide && savedClouds != null) {
            if (option.get() == CloudStatus.OFF) option.set(savedClouds);
            savedClouds = null;
        }
    }

    /** Intensite pour ce client : pleine pour Lucifero et la zone, decroissante pour un temoin lointain. */
    static float witness(Active active) {
        if (active.mine()) return 1;
        var player = Minecraft.getInstance().player;
        if (player == null) return 0;
        Vec3 eye = player.position();
        double near = PRESSURE_RADIUS * Math.max(.5, active.scale());
        double d = Math.min(eye.distanceTo(active.origin()), eye.distanceTo(active.target()));
        return (float) (1 - ramp(d, near, near + 96));
    }

    // ------------------------------------------------------------------ capture des pans

    /**
     * Surface au sens de MOTION_BLOCKING_NO_LEAVES, que le client ne recoit pas : on descend depuis MOTION_BLOCKING
     * (camera seulement ; les pans et crateres lisent {@link DevilKingTimeline#surface}, comme le serveur).
     */
    static int surface(ClientLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, y, z);
        while (y > level.getMinBuildHeight() && !DevilKingTimeline.ground(level.getBlockState(cursor.setY(y)))) y--;
        return y;
    }

    /** Lit les blocs de chaque pan, comme le serveur les retirera : la meme emprise, les memes couches. */
    private static void capture(ClientLevel level, Active active) {
        double resistance = BCConfig.GRAVITY_BLOCK_RESISTANCE.get();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int line = Mth.floor(active.target().y) - 1, reach = DevilKingTimeline.reach(active.scale());
        for (Slab slab : active.slabs) {
            List<int[]> blocks = new ArrayList<>();
            List<BlockState> states = new ArrayList<>();
            BlockState face = null;
            for (Column column : DevilKingTimeline.columns(slab, active.target())) {
                if (!level.hasChunk(column.x() >> 4, column.z() >> 4)) continue;
                int top = DevilKingTimeline.surface(level, column.x(), column.z(), line, reach);
                if (top == Integer.MIN_VALUE) continue;
                for (int y = top + SLAB_ABOVE; y > top - column.depth(); y--) {
                    BlockState state = level.getBlockState(cursor.set(column.x(), y, column.z()));
                    if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                            || state.getRenderShape() != RenderShape.MODEL
                            || state.getBlock().getExplosionResistance() > resistance) continue;
                    blocks.add(new int[] {column.x(), y, column.z()});
                    states.add(state);
                    if (y == top && face == null) face = state;
                }
            }
            if (blocks.isEmpty()) continue;
            double sx = 0, sy = 0, sz = 0;
            for (int[] b : blocks) {
                sx += b[0] + .5;
                sy += b[1] + .5;
                sz += b[2] + .5;
            }
            Vec3 pivot = new Vec3(sx / blocks.size(), sy / blocks.size(), sz / blocks.size());
            List<Piece> pieces = new ArrayList<>(blocks.size());
            for (int i = 0; i < blocks.size(); i++) {
                int[] b = blocks.get(i);
                pieces.add(new Piece((float) (b[0] - pivot.x), (float) (b[1] - pivot.y), (float) (b[2] - pivot.z), states.get(i)));
            }
            active.captured.put(slab.index(), new Captured(pivot, pieces, face != null ? face : states.get(0)));
        }
    }

    // ------------------------------------------------------------------ deroule

    private static void events(ClientLevel level, Active active) {
        int t = active.age;
        float w = witness(active);
        if (w <= 0) return;
        Vec3 caster = active.casterPosition(0);
        Vec3 target = active.target();
        Vec3 sphere = active.sphere(t);
        double s = active.scale();
        if (t == RISE) {
            ambient(ModSounds.DEVIL_KING_RISE.get(), w, 1);
            shake(caster, 48, 1.2f, 20, 0);
        }
        if (t < FINGER) rise(level, active, caster, t);
        if (t == FINGER) {
            ambient(ModSounds.DEVIL_KING_FINGER.get(), w, 1);
        }
        if (t == FINGER + 8) {
            // La pression tombe : tout ce qui est dans la zone est plaque au sol.
            shake(target, PRESSURE_RADIUS * s + 32, 2.2f, 14, 2);
            press(level, active, target);
        }
        if (t == SINGULARITY) {
            ambient(ModSounds.DEVIL_KING_SINGULARITY.get(), w, 1);
            shake(sphere, 160, 1.4f, 12, 0);
        }
        for (int i = 0; i < PULSES.length; i++) {
            if (PULSES[i] != t || t == SINGULARITY) continue;
            float k = i / (float) (PULSES.length - 1);
            shake(sphere, 160, .4f + 1.1f * k, 6, 0);
        }
        if (t == TEAR) {
            ambient(ModSounds.DEVIL_KING_TEAR.get(), w, 1);
            shake(target, 160, 1.8f, 30, 0);
        }
        if (t > TEAR && t < TENSION && t % 12 == 0) shake(target, 160, .9f, 12, 0);
        for (Slab slab : active.slabs) {
            if (slab.tick() == t) {
                Vec3 at = slab.center(target);
                positional(ModSounds.GRAVITY_REVERSAL_LIFT.get(), at, 2.2f, .7f + active.random.nextFloat() * .3f);
                Captured captured = active.captured.get(slab.index());
                if (captured != null) burst(level, active, captured.pivot(), captured.face(), 24);
            }
            if (t > slab.tick() && t < TENSION && t % 2 == 0) trail(level, active, slab, t);
        }
        if (t == TENSION) {
            ambient(ModSounds.DEVIL_KING_SILENCE.get(), w * .9f, 1);
        }
        if (t == IMPACT - 10) ambient(ModSounds.DEVIL_KING_COLLAPSE.get(), w, 1);
        if (t == FALL) shake(caster, 64, 1.2f, 4, 0);
        if (t == IMPACT) {
            ambient(ModSounds.DEVIL_KING_IMPACT.get(), w, 1);
            shake(target, CRATER_RADIUS * s * 3 + 64, 5f, 34, 4);
            impact(level, active, target);
        }
        if (t > IMPACT && t < REVIEW && t % 6 == 0) shake(target, CRATER_RADIUS * s * 2 + 32, 1.2f * (1 - (t - IMPACT) / 40f), 8, 0);
        for (Secondary secondary : active.secondaries) {
            if (secondary.tick() != t) continue;
            Vec3 at = active.landing(active.secondaries.indexOf(secondary));
            positional(ModSounds.GRAVITY_REVERSAL_SLAM.get(), at, 4f, .7f + active.random.nextFloat() * .25f);
            shake(at, 96, 1.6f, 10, 0);
            dust(level, active, at, secondary.radius(), 40);
        }
        if (t == REVIEW) ambient(ModSounds.DEVIL_KING_AFTERMATH.get(), w, 1);
        if (t == DESCEND) positional(ModSounds.GRAVITY_DESCEND.get(), caster, 2f, .8f);
    }

    /** Son de la cinematique entendu partout pareil : la camera est loin du lanceur pendant les plans scriptes. */
    private static void ambient(SoundEvent sound, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound.getLocation(), SoundSource.PLAYERS,
                volume, pitch, RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    private static void positional(SoundEvent sound, Vec3 at, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.PLAYERS, volume, pitch,
                RandomSource.create(), at.x, at.y, at.z));
    }

    private static void shake(Vec3 center, double radius, float shake, int ticks, int hitstop) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        double distance = player.position().distanceTo(center);
        if (distance > radius) return;
        float k = (float) (1 - distance / radius);
        ScreenFx.trigger(shake * (.35f + .65f * k), ticks, 0, k > .5f ? hitstop : 0, 0xFFFFFF);
    }

    private static int quality() {
        return switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> 2;
            case MINIMAL -> 4;
        };
    }

    private static boolean near(Vec3 at, double radius) {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        return camera.getPosition().distanceToSqr(at) < radius * radius;
    }

    private static void particle(ClientLevel level, ParticleOptions type, Vec3 at, Vec3 velocity) {
        level.addParticle(type, true, at.x, at.y, at.z, velocity.x, velocity.y, velocity.z);
    }

    /** Volutes sombres qui montent autour de Lucifero pendant qu'il s'eleve, ailes ouvertes une a une. */
    private static void rise(ClientLevel level, Active active, Vec3 caster, int t) {
        if (!near(caster, 96)) return;
        RandomSource random = active.random;
        for (int i = 0; i < 4 / quality(); i++) {
            double angle = random.nextDouble() * Mth.TWO_PI, ring = 1.2 + random.nextDouble() * 2.5;
            Vec3 at = caster.add(Math.cos(angle) * ring, random.nextDouble() * 2.6, Math.sin(angle) * ring);
            particle(level, ModParticles.DARK_STREAK.get(), at, new Vec3(-Math.sin(angle) * .08, -.12 - random.nextDouble() * .1, Math.cos(angle) * .08));
        }
        if (t % 5 == 0) {
            // Chaque paire d'ailes qui s'ouvre chasse l'air : un anneau de poussiere sous lui.
            Vec3 ground = active.origin();
            for (int i = 0; i < 24 / quality(); i++) {
                double angle = Mth.TWO_PI * i / (24 / quality());
                particle(level, ParticleTypes.CLOUD, ground.add(Math.cos(angle) * 1.5, .2, Math.sin(angle) * 1.5),
                        new Vec3(Math.cos(angle) * .45, .02, Math.sin(angle) * .45));
            }
        }
    }

    /** L'index se leve : la poussiere est chassee au sol autour de la cible et du lanceur, d'un coup. */
    private static void press(ClientLevel level, Active active, Vec3 target) {
        RandomSource random = active.random;
        double radius = Math.min(40, PRESSURE_RADIUS * active.scale());
        for (int i = 0; i < 90 / quality(); i++) {
            double angle = random.nextDouble() * Mth.TWO_PI, r = random.nextDouble() * radius;
            Vec3 at = target.add(Math.cos(angle) * r, .1, Math.sin(angle) * r);
            if (!near(at, 80)) continue;
            particle(level, ParticleTypes.CLOUD, at, new Vec3(Math.cos(angle) * .2, -.05, Math.sin(angle) * .2));
        }
    }

    /** Gerbe de terre au moment ou un pan se decolle. */
    private static void burst(ClientLevel level, Active active, Vec3 at, BlockState face, int amount) {
        if (!near(at, 96) || face == null) return;
        RandomSource random = active.random;
        var dust = new BlockParticleOption(ParticleTypes.BLOCK, face);
        double size = active.size();
        for (int i = 0; i < amount / quality(); i++) {
            Vec3 p = at.add(random.nextGaussian() * 2 * size, random.nextDouble(), random.nextGaussian() * 2 * size);
            particle(level, dust, p, new Vec3(random.nextGaussian() * .2, .2 + random.nextDouble() * .5, random.nextGaussian() * .2));
        }
        for (int i = 0; i < amount / 6 / quality() + 1; i++) {
            particle(level, ParticleTypes.CLOUD, at.add(random.nextGaussian() * 2 * size, .3, random.nextGaussian() * 2 * size),
                    new Vec3(random.nextGaussian() * .04, .06, random.nextGaussian() * .04));
        }
    }

    /** Terre qui tombe du dessous d'un pan qui monte. */
    private static void trail(ClientLevel level, Active active, Slab slab, int t) {
        Captured captured = active.captured.get(slab.index());
        if (captured == null) return;
        var pose = active.pose(slab, captured, t);
        if (pose == null || !near(pose.position(), 110)) return;
        RandomSource random = active.random;
        var dust = new BlockParticleOption(ParticleTypes.BLOCK, captured.face());
        double size = active.size();
        for (int i = 0; i < 3 / quality() + 1; i++) {
            Vec3 at = pose.position().add(random.nextGaussian() * 1.6 * size, -1.2 * size, random.nextGaussian() * 1.6 * size);
            particle(level, dust, at, new Vec3(0, -.2, 0));
        }
    }

    /** Impact : colonnes de poussiere sur tout le pourtour, terre projetee au centre. */
    private static void impact(ClientLevel level, Active active, Vec3 target) {
        RandomSource random = active.random;
        double radius = CRATER_RADIUS * active.scale();
        int ring = (int) Math.min(90, 20 + radius) / quality();
        for (int i = 0; i < ring; i++) {
            double angle = Mth.TWO_PI * i / ring + random.nextDouble() * .1;
            double r = radius * (.35 + random.nextDouble() * .7);
            Vec3 at = target.add(Math.cos(angle) * r, .5 + random.nextDouble() * 2, Math.sin(angle) * r);
            if (!near(at, 220)) continue;
            particle(level, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, at,
                    new Vec3(Math.cos(angle) * .12, .06 + random.nextDouble() * .1, Math.sin(angle) * .12));
        }
        dust(level, active, target, Math.min(radius, 24), 120);
        if (near(target, 160)) particle(level, ParticleTypes.EXPLOSION_EMITTER, target.add(0, 1, 0), Vec3.ZERO);
    }

    /** Poussiere et terre d'un point d'impact, si la camera est assez pres pour la voir. */
    private static void dust(ClientLevel level, Active active, Vec3 at, double radius, int amount) {
        if (!near(at, 140)) return;
        RandomSource random = active.random;
        BlockState floor = level.getBlockState(BlockPos.containing(at.x, at.y - .5, at.z));
        boolean blocks = !floor.isAir() && floor.getRenderShape() != RenderShape.INVISIBLE;
        var debris = blocks ? new BlockParticleOption(ParticleTypes.BLOCK, floor) : null;
        for (int i = 0; i < amount / quality(); i++) {
            double angle = random.nextDouble() * Mth.TWO_PI, r = random.nextDouble() * radius;
            Vec3 p = at.add(Math.cos(angle) * r, random.nextDouble() * 2, Math.sin(angle) * r);
            Vec3 out = new Vec3(Math.cos(angle) * (.3 + random.nextDouble() * .5), .3 + random.nextDouble() * .9, Math.sin(angle) * (.3 + random.nextDouble() * .5));
            if (debris != null && i % 2 == 0) particle(level, debris, p, out);
            else particle(level, ParticleTypes.CLOUD, p, out.scale(.35));
        }
    }
}
