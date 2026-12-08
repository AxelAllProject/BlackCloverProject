package com.blackclover.mod.client.dimension;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.DarkFx;
import com.blackclover.mod.client.DarkPoses;
import com.blackclover.mod.client.ScreenFx;
import com.blackclover.mod.magic.dark.DimensionTimeline;
import com.blackclover.mod.magic.dark.DimensionTimeline.Slice;
import com.blackclover.mod.network.DimensionPacket;
import com.blackclover.mod.registry.ModParticles;
import com.blackclover.mod.registry.ModSounds;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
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

import static com.blackclover.mod.magic.dark.DimensionTimeline.*;

/**
 * Etat client des Taillades dimensionnelles en cours. Chacune se deroule ici tick par tick (sons, particules,
 * pose de Yami, touches neutralisees) ; {@link DimensionCamera} et {@link DimensionRenderer} la lisent pour
 * composer l'image.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class DimensionClient {
    private static final int CANCEL_FADE = 12;
    private static final List<Active> ACTIVE = new ArrayList<>();

    private DimensionClient() {}

    /** Position de la lame a une image du coup de sabre : de la mi-lame au bout de son voile. */
    record BladeSample(float time, Vec3 inner, Vec3 outer) {}

    /** Une Taillade vue par ce client. */
    public static final class Active {
        public final DimensionPacket packet;
        public final Vec3 heading;
        public final double distance;
        public final double length;
        public final List<Slice> slices;
        final RandomSource random;
        /** Trace du coup de sabre, remplie image par image par le rendu. */
        final List<BladeSample> trail = new ArrayList<>();
        private final Map<Long, Double> grounds = new HashMap<>();
        int age;
        int cancelledAt = -1;

        /**
         * Lance par un PNJ : le monde montre l'attaque (formes, pans, sons), mais pas sa mise en scene (bandes noires,
         * etalonnage, ciel, aide de cadrage). Un lanceur inconnu de ce client est traite comme un joueur.
         */
        public final boolean byNpc;

        Active(DimensionPacket packet) {
            this.packet = packet;
            Entity known = caster();
            this.byNpc = known != null && !(known instanceof net.minecraft.world.entity.player.Player);
            this.heading = DimensionTimeline.heading(packet.origin(), packet.aim());
            this.distance = DimensionTimeline.distance(packet.origin(), packet.aim());
            this.length = DimensionTimeline.length(packet.origin(), packet.aim(), packet.scale());
            this.slices = DimensionTimeline.slices(packet.seed(), packet.origin(), packet.aim(), packet.scale());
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

        /** Ce client est la cible : il voit la cinematique de face, sans plans scriptes. */
        public boolean targeted() {
            var player = Minecraft.getInstance().player;
            return player != null && player.getId() == packet.targetId();
        }

        public Entity caster() {
            var level = Minecraft.getInstance().level;
            return level == null || packet.casterId() < 0 ? null : level.getEntity(packet.casterId());
        }

        public Entity target() {
            var level = Minecraft.getInstance().level;
            return level == null ? null : level.getEntity(packet.targetId());
        }

        /** Pieds de Yami : l'entite si elle est connue, sinon le point de depart. */
        public Vec3 casterPosition(float partial) {
            Entity caster = caster();
            return caster != null ? caster.getPosition(partial) : packet.origin();
        }

        /** Pieds de la cible : l'entite tant qu'elle vit, sinon le point vise au relachement. */
        public Vec3 targetPosition(float partial) {
            Entity target = target();
            return target != null && target.isAlive() ? target.getPosition(partial) : packet.aim();
        }

        public Vec3 origin() { return packet.origin(); }

        public Vec3 aim() { return packet.aim(); }

        /** Point de la ligne de coupe a la distance {@code along} des pieds de Yami. */
        public Vec3 along(double along) { return packet.origin().add(heading.scale(along)); }

        /** Avancee du front de la coupe. */
        public double front(float t) { return DimensionTimeline.front(t, packet.origin(), packet.aim(), packet.scale()); }

        /** Sol sous un point, lu une fois puis fige : la coupe ne saute pas quand la tranchee se creuse. */
        public double ground(double x, double z) {
            int bx = Mth.floor(x), bz = Mth.floor(z);
            return grounds.computeIfAbsent(BlockPos.asLong(bx, 0, bz), key -> {
                var level = Minecraft.getInstance().level;
                if (level == null || !level.hasChunk(bx >> 4, bz >> 4)) return packet.origin().y;
                // Meme regle que les colonnes du serveur : le relief, sauf sous un plafond ou au-dessus du vide.
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
                double line = packet.origin().y;
                return y <= level.getMinBuildHeight() || y > line + DimensionTimeline.CUT_ABOVE * scale()
                        || y < line - DimensionTimeline.CUT_BELOW * scale() ? line : (double) y;
            });
        }

        public double scale() { return packet.scale(); }
    }

    public static List<Active> active() { return ACTIVE; }

    /** La Taillade lancee par le joueur local, s'il y en a une. */
    public static Active mine() {
        for (Active active : ACTIVE) if (active.mine() && !active.cancelled()) return active;
        return null;
    }

    public static void receive(DimensionPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (packet.cancel()) {
            for (Active active : ACTIVE) {
                if (active.packet.seed() == packet.seed() && !active.cancelled()) active.cancelledAt = active.age;
            }
            if (packet.casterId() >= 0) DarkPoses.stop(packet.casterId());
            return;
        }
        ACTIVE.removeIf(active -> active.packet.casterId() == packet.casterId() && packet.casterId() >= 0);
        ACTIVE.add(new Active(packet));
        if (ACTIVE.size() > 4) ACTIVE.remove(0);
        // La charge s'efface : la cinematique prend le relais, pose comprise.
        DarkFx.endCharge(packet.casterId());
        DarkPoses.cinematic(packet.casterId(), DarkPoses.ULTIMATE, RELEASE, SLASH);
    }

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
        DimensionCamera.tick();
        clouds(mc);
    }

    /** Pendant le sort, Yami ne se deplace pas : les touches de deplacement sont neutralisees. */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        Active active = mine();
        if (active == null || active.age >= RELEASE) return;
        var input = event.getInput();
        input.forwardImpulse = 0;
        input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = false;
        input.jumping = false;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE.clear();
        DimensionCamera.reset();
        clouds(Minecraft.getInstance());
    }

    private static CloudStatus savedClouds;

    /** Les nuages vanilla traverseraient le ciel rouge et ses dechirures : retires pendant la Taillade. */
    private static void clouds(Minecraft mc) {
        boolean hide = false;
        for (Active active : ACTIVE) {
            hide |= !active.byNpc && !active.cancelled() && active.age > 2 && active.age < RELEASE + 10 && near(mc, active);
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

    /** Le joueur local voit la Taillade : lanceur, cible, ou temoin a portee. */
    static boolean near(Minecraft mc, Active active) {
        if (active.mine() || active.targeted()) return true;
        if (mc.player == null) return false;
        Vec3 eye = mc.player.position();
        return eye.distanceToSqr(active.origin()) < 96 * 96 || eye.distanceToSqr(active.aim()) < 96 * 96;
    }

    /** Intensite pour ce client : pleine pour le lanceur et la cible, decroissante pour un temoin. */
    static float witness(Active active) {
        if (active.mine() || active.targeted()) return 1;
        var player = Minecraft.getInstance().player;
        if (player == null) return 0;
        Vec3 eye = player.position();
        double d = Math.min(eye.distanceTo(active.origin()), eye.distanceTo(active.aim()));
        return (float) (1 - DimensionTimeline.ramp(d, 48, 140));
    }

    private static void events(ClientLevel level, Active active) {
        int t = active.age;
        Vec3 caster = active.casterPosition(0);
        Vec3 target = active.targetPosition(0);
        Vec3 sphere = DimensionTimeline.sphereCenter(active.origin(), active.aim());
        if (t == GRIP) play(ModSounds.DIMENSION_RUMBLE.get(), caster, 2.2f, 1);
        if (t == TEARS) play(ModSounds.DIMENSION_TEAR.get(), target.add(0, 24, 0), 3f, 1);
        if (t == TEARS + 9) play(ModSounds.DIMENSION_TEAR.get(), target.add(0, 30, 0), 2.4f, .85f);
        if (t == RAISE) play(ModSounds.DIMENSION_RUMBLE.get(), caster, 1.6f, .8f);
        if (t == RAISE + 6) {
            play(ModSounds.DIMENSION_SURGE.get(), caster, 1.8f, 1);
            surge(level, active, caster, 1);
        }
        // L'aura pulse, de plus en plus fort et rapproche : onde au sol, gerbe et grondement.
        for (int i = 0; i < PULSES.length; i++) {
            if (t != PULSES[i]) continue;
            float k = i / (float) (PULSES.length - 1);
            play(ModSounds.DIMENSION_SURGE.get(), caster, 1.2f + .8f * k, .7f + .45f * k);
            surge(level, active, caster, .5f + .5f * k);
            shake(caster, 40, .5f + .9f * k, 8, 0);
        }
        if (t == SILENCE) play(ModSounds.DIMENSION_HUM.get(), caster, 1.2f, 1);
        if (t == FORM) {
            play(ModSounds.DIMENSION_FORM.get(), sphere, 4f, 1);
            shake(sphere, 64, 1.2f, 10, 0);
        }
        // Le coup de sabre : sifflement au depart, choc quand la lame touche son point bas.
        if (t == SLASH - SWING) play(ModSounds.DIMENSION_CUT.get(), caster, 3f, 1.35f);
        if (t == SLASH) shake(caster, 64, 2.6f, 12, 2);
        if (t == CRACK) play(ModSounds.DIMENSION_CRACK.get(), sphere, 3.5f, 1);
        if (t == SPLIT) {
            play(ModSounds.DIMENSION_SPLIT.get(), sphere, 5f, 1);
            shake(sphere, 80, 3.4f, 18, 3);
        }
        if (t == IMPACT) {
            play(ModSounds.DIMENSION_CUT.get(), target, 5f, 1);
            shake(target, 96, 4.2f, 20, 4);
            shatter(level, active, target, 70);
        }
        if (t == IMPACT + 6) play(ModSounds.DIMENSION_PILLARS.get(), target.add(0, 8, 0), 3.2f, 1);
        // Tenebres aspirees par la lame pendant la montee, entrave sombre aux pieds de la cible.
        if (t >= RAISE && t < SLASH) gather(level, active, caster);
        if (t < IMPACT && t % 3 == 0) bind(level, active, active.targetPosition(0));
        // Le front de la coupe souleve terre et eclats la ou il passe.
        if (t > SPLIT && t <= RUN_END) {
            double from = active.front(t - 1), to = active.front(t);
            for (double s = from; s < to; s += 1.5) {
                Vec3 at = active.along(s);
                shatter(level, active, new Vec3(at.x, active.ground(at.x, at.z), at.z), 6);
            }
        }
        for (Slice slice : active.slices) {
            if (slice.tick() != t) continue;
            Vec3 mid = slice.from(0).add(slice.to(0)).scale(.5);
            shatter(level, active, new Vec3(mid.x, active.ground(mid.x, mid.z), mid.z), 18);
        }
    }

    private static void play(SoundEvent sound, Vec3 at, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.PLAYERS, volume, pitch,
                RandomSource.create(), at.x, at.y, at.z));
    }

    private static void shake(Vec3 center, double radius, float shake, int ticks, int hitstop) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        double distance = player.position().distanceTo(center);
        if (distance > radius) return;
        float k = (float) (1 - distance / radius);
        ScreenFx.trigger(shake * k, ticks, 0, k > .5f ? hitstop : 0, 0xFFFFFF);
    }

    private static int quality() {
        return switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> 2;
            case MINIMAL -> 4;
        };
    }

    private static void particle(ClientLevel level, ParticleOptions type, Vec3 at, Vec3 velocity) {
        level.addParticle(type, at.x, at.y, at.z, velocity.x, velocity.y, velocity.z);
    }

    /**
     * Tenebres aspirees dans la lame, de plus en plus denses avec l'aura : volutes qui montent du sol autour de Yami
     * et filets qui convergent sur toute la longueur du katana.
     */
    private static void gather(ClientLevel level, Active active, Vec3 caster) {
        RandomSource random = active.random;
        Vec3[] katana = DimensionRenderer.katana(active, 0);
        double aura = DimensionTimeline.aura(active.age);
        boolean quiet = active.age >= SILENCE;
        // Filets fins seulement : des volutes rondes pres de la camera boucheraient les plans rapproches.
        for (int i = 0; i < (1 + 3 * aura) / quality(); i++) {
            Vec3 into = katana[0].lerp(katana[1], random.nextDouble());
            double spread = quiet ? 1.2 : 2 + 2 * aura;
            Vec3 from = into.add(random.nextGaussian() * spread, random.nextGaussian() * spread * .7, random.nextGaussian() * spread);
            particle(level, ModParticles.DARK_STREAK.get(), from, into.subtract(from).scale(quiet ? .2 : .1));
        }
        if (quiet || active.age % 3 != 0) return;
        // Volutes au bord du tourbillon, loin de Yami, qui montent en tournant.
        for (int i = 0; i < (1 + 2 * aura) / quality(); i++) {
            double angle = random.nextDouble() * Mth.TWO_PI, ring = 3 + random.nextDouble() * 4 * aura;
            Vec3 at = caster.add(Math.cos(angle) * ring, .1, Math.sin(angle) * ring);
            particle(level, ModParticles.DARK_STREAK.get(), at, new Vec3(-Math.sin(angle) * .12, .1 + .12 * aura, Math.cos(angle) * .12));
        }
    }

    /** Les tenebres jaillissent autour de Yami : gerbe sombre en couronne, a chaque pulsation de l'aura. */
    private static void surge(ClientLevel level, Active active, Vec3 caster, float power) {
        RandomSource random = active.random;
        for (int i = 0; i < 40 * power / quality(); i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            Vec3 out = new Vec3(Math.cos(angle), .35 + random.nextDouble() * .9, Math.sin(angle));
            Vec3 at = caster.add(out.x * .8, .3 + random.nextDouble() * 1.6, out.z * .8);
            particle(level, i % 2 == 0 ? ModParticles.DARK_SHARD.get() : ModParticles.DARK_STREAK.get(), at,
                    out.scale((.25 + random.nextDouble() * .35) * (.7 + .6 * power)));
        }
    }

    /** Entrave : volutes sombres qui s'enroulent aux pieds de la cible. */
    private static void bind(ClientLevel level, Active active, Vec3 feet) {
        RandomSource random = active.random;
        for (int i = 0; i < 4 / quality() + 1; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            Vec3 at = feet.add(Math.cos(angle) * .9, random.nextDouble() * 1.4, Math.sin(angle) * .9);
            particle(level, ModParticles.DARK_WISP.get(), at, new Vec3(-Math.sin(angle) * .06, .02, Math.cos(angle) * .06));
        }
    }

    /** Terre et eclats souleves par une coupe : particules de bloc et fumee claire. */
    private static void shatter(ClientLevel level, Active active, Vec3 at, int amount) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.distanceToSqr(at) > 80 * 80) return;
        RandomSource random = active.random;
        BlockState floor = level.getBlockState(BlockPos.containing(at.x, at.y - .5, at.z));
        int count = amount / quality();
        if (!floor.isAir() && floor.getRenderShape() != RenderShape.INVISIBLE) {
            var dust = new BlockParticleOption(ParticleTypes.BLOCK, floor);
            for (int i = 0; i < count; i++) {
                particle(level, dust, at.add(random.nextGaussian() * 1.2, random.nextDouble() * 1.5, random.nextGaussian() * 1.2),
                        new Vec3(random.nextGaussian() * .25, .3 + random.nextDouble() * .7, random.nextGaussian() * .25));
            }
        }
        for (int i = 0; i < count / 4 + 1; i++) {
            particle(level, ParticleTypes.CLOUD, at.add(random.nextGaussian(), random.nextDouble(), random.nextGaussian()),
                    new Vec3(random.nextGaussian() * .05, .08 + random.nextDouble() * .1, random.nextGaussian() * .05));
        }
    }
}
