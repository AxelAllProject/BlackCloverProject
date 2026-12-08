package com.blackclover.mod.client.judgment;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.magic.light.JudgmentTimeline;
import com.blackclover.mod.magic.light.JudgmentTimeline.Strike;
import com.blackclover.mod.network.JudgmentPacket;
import com.blackclover.mod.registry.ModSounds;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.blackclover.mod.magic.light.JudgmentTimeline.*;

/**
 * Etat client des Fleches du jugement en cours. Chaque Jugement recu se deroule ici tick par tick
 * (sons, particules, debris, vol du joueur lanceur) ; {@link JudgmentCamera} et
 * {@link JudgmentRenderer} le lisent pour composer l'image.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class JudgmentClient {
    private static final int CANCEL_FADE = 12;
    private static final List<Active> ACTIVE = new ArrayList<>();

    private JudgmentClient() {}

    /** Un Jugement vu par ce client. */
    public static final class Active {
        public final JudgmentPacket packet;
        public final List<Strike> strikes;
        public final List<Debris> debris = new ArrayList<>();
        final Map<Strike, Double> grounds = new HashMap<>();
        final RandomSource random;
        int age;
        int cancelledAt = -1;

        /**
         * Lance par un PNJ : le monde montre l'attaque (formes, pans, sons), mais pas sa mise en scene (bandes noires,
         * etalonnage, ciel, aide de cadrage). Un lanceur inconnu de ce client est traite comme un joueur.
         */
        public final boolean byNpc;

        Active(JudgmentPacket packet) {
            this.packet = packet;
            Entity known = caster();
            this.byNpc = known != null && !(known instanceof net.minecraft.world.entity.player.Player);
            this.strikes = JudgmentTimeline.strikes(packet.seed(), packet.radius());
            this.random = RandomSource.create(packet.seed() ^ 0x5DEECE66DL);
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

        /** Position du lanceur : l'entite si elle est visible, sinon la courbe de vol attendue. */
        public Vec3 casterPosition(float partial) {
            Entity caster = caster();
            if (caster != null) return caster.getPosition(partial);
            return packet.start().add(0, Math.min(packet.hover(), lift(time(partial))), 0);
        }

        public Vec3 center() { return packet.center(); }

        public double ceiling() { return packet.ceiling(); }

        public float radius() { return packet.radius(); }

        /**
         * Sol sous une fleche, lu une fois sur la carte des hauteurs (des milliers de fleches : pas de
         * lancer de rayon). Fige ensuite, pour que la pluie ne saute pas quand le cratere se creuse.
         */
        public double ground(Strike strike) {
            return grounds.computeIfAbsent(strike, s -> {
                var level = Minecraft.getInstance().level;
                if (level == null) return center().y;
                int x = Mth.floor(center().x + s.dx());
                int z = Mth.floor(center().z + s.dz());
                if (!level.hasChunk(x >> 4, z >> 4)) return center().y;
                int y = JudgmentTimeline.ground(level, x, z, ceiling());
                return y == Integer.MIN_VALUE ? center().y : y;
            });
        }
    }

    /** Bloc arrache, purement visuel : rien n'est cree dans le monde, rien ne peut etre ramasse. */
    public static final class Debris {
        public final BlockState state;
        public Vec3 position, previous, velocity;
        public final Vector3f axis;
        public final float spin, size;
        public int age;
        public final int life;

        Debris(BlockState state, Vec3 position, Vec3 velocity, Vector3f axis, float spin, float size, int life) {
            this.state = state;
            this.position = this.previous = position;
            this.velocity = velocity;
            this.axis = axis;
            this.spin = spin;
            this.size = size;
            this.life = life;
        }
    }

    public static List<Active> active() { return ACTIVE; }

    /** Le Jugement lance par le joueur local, s'il y en a un. */
    public static Active mine() {
        for (Active active : ACTIVE) if (active.mine() && !active.cancelled()) return active;
        return null;
    }

    /**
     * Le Jugement subi par le joueur local : lance par quelqu'un d'autre, et le joueur se trouve dans
     * le cercle de frappe. C'est la qu'il a besoin de voir ce qui tombe ; au-dela il n'est que
     * spectateur et garde sa vue telle quelle.
     */
    public static Active watched() {
        var player = Minecraft.getInstance().player;
        if (player == null) return null;
        Active watched = null;
        double nearest = Double.MAX_VALUE;
        for (Active active : ACTIVE) {
            if (active.mine() || active.cancelled() || active.byNpc) continue;
            double distance = player.position().distanceTo(active.center());
            if (distance > active.radius() || distance >= nearest) continue;
            nearest = distance;
            watched = active;
        }
        return watched;
    }

    public static void receive(JudgmentPacket packet) {
        if (Minecraft.getInstance().level == null) return;
        if (packet.cancel()) {
            for (Active active : ACTIVE) {
                if (active.packet.seed() == packet.seed() && !active.cancelled()) active.cancelledAt = active.age;
            }
            return;
        }
        ACTIVE.removeIf(active -> active.packet.casterId() == packet.casterId() && packet.casterId() >= 0);
        ACTIVE.add(new Active(packet));
        if (ACTIVE.size() > 4) ACTIVE.remove(0);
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
            tickDebris(active);
            active.age++;
        }
        ACTIVE.removeIf(active -> active.age > END || active.cancelled() && active.age > active.cancelledAt + CANCEL_FADE);
        JudgmentCamera.tick();
        clouds(mc);
    }

    /** Le joueur lanceur suit la meme courbe de vol que le serveur pour un PNJ. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !(event.player instanceof LocalPlayer player)) return;
        Active active = mine();
        if (active == null || active.age >= RELEASE || player.isPassenger()) return;
        double target = active.packet.start().y + Math.min(active.packet.hover(), lift(active.age + 1));
        player.setDeltaMovement(0, Mth.clamp(target - player.getY(), -1.2, 1.2), 0);
        player.fallDistance = 0;
    }

    /** Pendant le sort, les touches de deplacement sont neutralisees : Licht reste en vol stationnaire. */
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
        JudgmentCamera.reset();
        clouds(Minecraft.getInstance());
    }

    private static CloudStatus savedClouds;

    /**
     * Les nuages vanilla traverseraient le ciel nocturne et le sceau : ils sont retires pendant le
     * Jugement, et le reglage du joueur est rendu des la fin (ou a la deconnexion).
     */
    private static void clouds(Minecraft mc) {
        boolean hide = false;
        for (Active active : ACTIVE) {
            hide |= !active.cancelled() && active.age > 4 && active.age < CLOSE + 24
                    && (active.mine() || mc.player != null && mc.player.distanceToSqr(active.center()) < Math.pow(active.radius() * 3 + 96, 2));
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

    private static void events(ClientLevel level, Active active) {
        int t = active.age;
        Vec3 caster = active.casterPosition(0);
        Vec3 sky = new Vec3(active.center().x, active.ceiling(), active.center().z);
        if (t == ASCEND) play(ModSounds.JUDGMENT_ASCEND.get(), caster, 1.4f, 1);
        if (t == FIRMAMENT - 2) play(ModSounds.JUDGMENT_FIRMAMENT.get(), caster.add(sky).scale(.5), 2.2f, 1);
        if (t == SILENCE) play(ModSounds.JUDGMENT_INHALE.get(), caster, 1.2f, 1);
        if (t == RAIN) play(ModSounds.JUDGMENT_RELEASE.get(), caster, 2f, 1);
        if (t == IMPACT - 19) play(ModSounds.JUDGMENT_COLOSSUS_FALL.get(), sky.lerp(active.center(), .6), 3f, 1);
        if (t == IMPACT) {
            play(ModSounds.JUDGMENT_COLOSSUS_IMPACT.get(), active.center(), 6f, 1);
            impact(level, active);
        }
        if (t == CLOSE) play(ModSounds.JUDGMENT_CLOSURE.get(), sky, 4f, 1);
        if (t < RAIN - 2 && t % 2 == 0) gather(level, active, caster);
        // Le sifflement precede le choc d'environ cinq ticks, comme le fichier son. Sur des milliers de
        // fleches, on fait entendre les deux plus proches de l'auditeur a chaque tick.
        Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Strike first = null, second = null;
        double firstD = 80 * 80, secondD = 80 * 80;
        for (Strike strike : active.strikes) {
            if (strike.tick() == t) {
                double dx = active.center().x + strike.dx() - ear.x, dz = active.center().z + strike.dz() - ear.z;
                double d = dx * dx + dz * dz;
                if (d < firstD) {
                    second = first;
                    secondD = firstD;
                    first = strike;
                    firstD = d;
                } else if (d < secondD) {
                    second = strike;
                    secondD = d;
                }
            }
            if (strike.landing() == t) {
                double dx = active.center().x + strike.dx() - ear.x, dz = active.center().z + strike.dz() - ear.z;
                // Particules et debris : seulement la ou on peut les voir.
                if (dx * dx + dz * dz < 72 * 72) land(level, active, strike);
            }
        }
        for (Strike strike : new Strike[]{first, second}) {
            if (strike == null) continue;
            Vec3 at = new Vec3(active.center().x + strike.dx(), active.ground(strike), active.center().z + strike.dz());
            play(ModSounds.JUDGMENT_STRIKE.get(), at, strike.heavy() ? 2.4f : 1.3f, .9f + active.random.nextFloat() * .25f);
        }
    }

    private static void play(SoundEvent sound, Vec3 at, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.PLAYERS, volume, pitch,
                RandomSource.create(), at.x, at.y, at.z));
    }

    private static int quality() {
        return switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> 2;
            case MINIMAL -> 4;
        };
    }

    /** Etincelles aspirees vers la main pendant l'ascension et la formation du firmament. */
    private static void gather(ClientLevel level, Active active, Vec3 caster) {
        RandomSource random = active.random;
        Vec3 hand = caster.add(0, 2.3, 0);
        for (int i = 0; i < 6 / quality(); i++) {
            Vec3 from = hand.add(random.nextGaussian() * 3.5, random.nextGaussian() * 2.5 - 1.5, random.nextGaussian() * 3.5);
            Vec3 speed = hand.subtract(from).scale(.09);
            level.addParticle(ParticleTypes.END_ROD, from.x, from.y, from.z, speed.x, speed.y, speed.z);
        }
    }

    private static void land(ClientLevel level, Active active, Strike strike) {
        RandomSource random = active.random;
        double y = active.ground(strike);
        Vec3 at = new Vec3(active.center().x + strike.dx(), y, active.center().z + strike.dz());
        BlockState floor = level.getBlockState(BlockPos.containing(at.x, y - .1, at.z));
        int q = quality();
        if (!floor.isAir() && floor.getRenderShape() != RenderShape.INVISIBLE) {
            var dust = new BlockParticleOption(ParticleTypes.BLOCK, floor);
            for (int i = 0; i < (strike.heavy() ? 26 : 9) / q; i++) {
                level.addParticle(dust, at.x, y + .2, at.z, random.nextGaussian() * .35, .25 + random.nextFloat() * .55,
                        random.nextGaussian() * .35);
            }
            // Chaque fleche arrache un peu de sol ; les lourdes, une gerbe.
            for (int i = 0; i < (strike.heavy() ? 6 : 1); i++) fling(level, active, at, strike.heavy() ? 4.5 : 2, .55, .85);
        }
        for (int i = 0; i < 5 / q; i++) {
            level.addParticle(ParticleTypes.END_ROD, at.x, y + .3, at.z, random.nextGaussian() * .22, random.nextFloat() * .4,
                    random.nextGaussian() * .22);
        }
        // Fumee vanilla : rare, ses gros pixels attrapent la lumiere doree de l'etalonnage.
        if (strike.heavy()) level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, y + .4, at.z, 0, .05, 0);
    }

    /** Arrache un bloc de surface et le projette : visuel seulement, le cratere reel est creuse par le serveur. */
    private static void fling(ClientLevel level, Active active, Vec3 around, double spread, double speed, double up) {
        RandomSource random = active.random;
        if (active.debris.size() > 420) return;
        double angle = random.nextDouble() * Mth.TWO_PI;
        double distance = spread * Math.sqrt(random.nextDouble());
        int x = Mth.floor(around.x + Math.cos(angle) * distance);
        int z = Mth.floor(around.z + Math.sin(angle) * distance);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        if (Math.abs(y - around.y) > 8) return;
        BlockState state = level.getBlockState(new BlockPos(x, y, z));
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) return;
        Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        double power = speed * (.6 + random.nextDouble() * .8);
        Vec3 velocity = out.scale(power).add(0, up * (.7 + random.nextDouble() * .6), 0);
        Vector3f axis = new Vector3f(random.nextFloat() - .5f, random.nextFloat() - .5f, random.nextFloat() - .5f).normalize();
        active.debris.add(new Debris(state, new Vec3(x + .5, y + .6, z + .5), velocity, axis,
                (random.nextFloat() - .5f) * .7f, .55f + random.nextFloat() * .45f, 36 + random.nextInt(30)));
    }

    /** La fleche colossale : souffle de debris, fumee, eclats. */
    private static void impact(ClientLevel level, Active active) {
        Vec3 center = active.center();
        int q = quality();
        // Le grand cratere fait une trentaine de blocs : le souffle arrache le sol bien au-dela du centre.
        for (int i = 0; i < 260 / q; i++) fling(level, active, center, 28, 1.3, 1.5);
        RandomSource random = active.random;
        for (int i = 0; i < 90 / q; i++) {
            level.addParticle(ParticleTypes.END_ROD, center.x, center.y + 1, center.z, random.nextGaussian() * .9,
                    random.nextDouble() * 1.3, random.nextGaussian() * .9);
        }
        level.addParticle(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y + 1, center.z, 0, 0, 0);
    }

    private static void tickDebris(Active active) {
        for (Debris debris : active.debris) {
            debris.previous = debris.position;
            debris.position = debris.position.add(debris.velocity);
            debris.velocity = debris.velocity.scale(.965).add(0, -.075, 0);
            debris.age++;
        }
        active.debris.removeIf(debris -> debris.age >= debris.life);
    }
}
