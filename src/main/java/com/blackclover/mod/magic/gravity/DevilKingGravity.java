package com.blackclover.mod.magic.gravity;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.gravity.DevilKingTimeline.Column;
import com.blackclover.mod.magic.gravity.DevilKingTimeline.Secondary;
import com.blackclover.mod.magic.gravity.DevilKingTimeline.Slab;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.DevilKingPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.blackclover.mod.magic.gravity.DevilKingTimeline.*;

/**
 * Autorite serveur de la Gravite du Roi demon. Le minutage et la geometrie viennent de {@link DevilKingTimeline} ;
 * ce fichier n'en tire que ce qui compte pour le jeu :
 * <ul>
 *     <li>vol de Lucifero (le serveur deplace un PNJ ; un joueur suit la meme courbe cote client, sous une
 *     levitation masquee qui evite l'expulsion pour vol sur serveur dedie) ;</li>
 *     <li>pression sur la zone : tout est ralenti et plaque au sol, puis attire vers le centre ;</li>
 *     <li>arrachement reel des pans de terrain que le client fait monter vers la singularite ;</li>
 *     <li>impact inesquivable, degats degressifs plafonnes, cratere en terrasses concentriques et crateres
 *     secondaires la ou retombent les pans.</li>
 * </ul>
 * Toute la destruction passe par {@link Destruction} : budget en temps, sans butin, enregistree pour Anastasis,
 * regle de jeu et {@code npcDestruction} respectees. Le spectacle et les sons sont clients, declenches par un seul
 * {@link DevilKingPacket}.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class DevilKingGravity {
    /** Les joueurs a cette distance de Lucifero ou de la cible recoivent la cinematique. */
    private static final double AUDIENCE = 192;
    /** Temps pris au plus, par tick, pour arracher les pans (le cratere a le budget de {@link Destruction}). */
    private static final long TEAR_NANOS = 2_000_000L;
    /** Part des degats de l'impact infligee par la chute d'un pan dans son cratere secondaire. */
    private static final float SECONDARY_SHARE = .2f;
    private static final Map<ServerLevel, Map<UUID, State>> ACTIVE = new HashMap<>();

    private DevilKingGravity() {}

    private static final class State {
        final Vec3 origin, target;
        final double scale, clearance;
        final float damage;
        final long seed;
        final List<Secondary> secondaries;
        final List<Slab> slabs;
        /** Blocs des pans en cours d'arrachement, retires dans le budget de temps. */
        final ArrayDeque<BlockPos> tearing = new ArrayDeque<>();
        /** Degats deja infliges par cible, pour le plafond commun de l'impact et des chutes de pans. */
        final Map<UUID, Float> dealt = new HashMap<>();
        int age;

        State(Vec3 origin, Vec3 target, double scale, float damage, long seed, double clearance) {
            this.origin = origin;
            this.target = target;
            this.scale = scale;
            this.damage = damage;
            this.seed = seed;
            this.clearance = clearance;
            this.secondaries = DevilKingTimeline.secondaries(seed, scale);
            this.slabs = DevilKingTimeline.slabs(seed, scale);
        }
    }

    /** Relache l'ultime vers {@code aim} ; faux si le lanceur est deja engage ou fige. */
    public static boolean start(LivingEntity caster, Vec3 aim, float damage) {
        if (!(caster.level() instanceof ServerLevel level) || !caster.isAlive() || TimeStop.isFrozen(caster)
                || active(caster)) return false;
        GravityCombat.cancel(caster);
        double scale = BCConfig.DEVIL_KING_SCALE.get();
        Vec3 origin = caster.position();
        State state = new State(origin, GravityCombat.ground(level, aim), scale, damage, level.random.nextLong(),
                clearance(level, caster, origin));
        ACTIVE.computeIfAbsent(level, unused -> new HashMap<>()).put(caster.getUUID(), state);
        broadcast(level, caster.getId(), state, false);
        caster.setNoGravity(true);
        return true;
    }

    /**
     * Hauteur libre au-dessus de Lucifero, plafonnee a {@link DevilKingTimeline#RISE_HEIGHT} : sous un toit, il ne
     * s'eleve que jusqu'a lui. Meme calcul cote client ({@code DevilKingClient}).
     */
    public static double clearance(Level level, Entity caster, Vec3 origin) {
        double height = caster.getBbHeight();
        Vec3 head = origin.add(0, height, 0);
        var hit = level.clip(new ClipContext(head, head.add(0, RISE_HEIGHT, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster));
        return hit.getType() == HitResult.Type.MISS ? RISE_HEIGHT : Math.max(0, hit.getLocation().y - head.y - .2);
    }

    public static boolean active(LivingEntity caster) {
        return ACTIVE.getOrDefault(caster.level(), Map.of()).containsKey(caster.getUUID());
    }

    /** Age de l'ultime en cours, ou -1. */
    public static int age(LivingEntity caster) {
        State state = ACTIVE.getOrDefault(caster.level(), Map.of()).get(caster.getUUID());
        return state == null ? -1 : state.age;
    }

    /** Coupe l'ultime avant son terme (mort, gel, changement de magie) : les clients coupent la cinematique. */
    public static void cancel(LivingEntity caster) {
        if (!(caster.level() instanceof ServerLevel level)) return;
        var states = ACTIVE.get(level);
        State state = states == null ? null : states.remove(caster.getUUID());
        if (state == null) return;
        if (states.isEmpty()) ACTIVE.remove(level);
        land(caster);
        broadcast(level, caster.getId(), state, true);
    }

    /** Lucifero est rendu a la gravite : sans degats de chute, levitation masquee retiree. */
    private static void land(LivingEntity caster) {
        caster.setNoGravity(false);
        caster.fallDistance = 0;
        if (caster instanceof Player) caster.removeEffect(MobEffects.LEVITATION);
    }

    private static void broadcast(ServerLevel level, int casterId, State state, boolean cancel) {
        var packet = new DevilKingPacket(casterId, state.origin, state.target, (float) state.scale, state.seed, cancel);
        for (ServerPlayer player : level.players()) {
            if (player.getId() == casterId || player.distanceToSqr(state.target) < AUDIENCE * AUDIENCE
                    || player.distanceToSqr(state.origin) < AUDIENCE * AUDIENCE) BCNetwork.sendTo(player, packet);
        }
    }

    @SubscribeEvent
    public static void protect(LivingHurtEvent event) {
        if (active(event.getEntity())) {
            event.setAmount(event.getAmount() * BCConfig.DEVIL_KING_DAMAGE_TAKEN.get().floatValue());
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var states = ACTIVE.get(level);
        if (states == null) return;
        for (var entry : List.copyOf(states.entrySet())) {
            State state = entry.getValue();
            if (!(level.getEntity(entry.getKey()) instanceof LivingEntity caster)) {
                states.remove(entry.getKey(), state);
                broadcast(level, -1, state, true);
            } else if (!caster.isAlive()) {
                cancel(caster);
            } else if (!advance(level, caster, state, state.age++)) {
                states.remove(entry.getKey(), state);
                land(caster);
            }
        }
        if (states.isEmpty()) ACTIVE.remove(level);
    }

    private static boolean advance(ServerLevel level, LivingEntity caster, State state, int tick) {
        hover(caster, state, tick);
        if (tick % 5 == 0 && tick < IMPACT) press(level, caster, state, tick);
        for (Slab slab : state.slabs) {
            if (slab.tick() == tick) tear(level, caster, state, slab);
        }
        tearing(level, caster, state);
        if (tick == IMPACT) impact(level, caster, state);
        for (int i = 0; i < state.secondaries.size(); i++) {
            Secondary secondary = state.secondaries.get(i);
            if (secondary.tick() == tick) secondary(level, caster, state, secondary);
        }
        return tick < RELEASE;
    }

    /**
     * Lucifero monte en trente ticks, plane immobile, puis redescend avant {@code RELEASE}. Un joueur se deplace
     * lui-meme sur la meme courbe ({@code DevilKingClient}) : on ne lui envoie pas de vitesse a chaque tick.
     */
    private static void hover(LivingEntity caster, State state, int tick) {
        caster.fallDistance = 0;
        if (caster instanceof Player) {
            if (caster instanceof ServerPlayer && tick % 10 == 0 && tick < RELEASE - 4) {
                caster.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 22, 0, false, false, false));
            }
            return;
        }
        if (caster.isPassenger()) return;
        double goal = state.origin.y + lift(tick + 1, state.clearance);
        caster.setDeltaMovement(0, Mth.clamp(goal - caster.getY(), -1.2, 1.2), 0);
        caster.hurtMarked = true;
    }

    /**
     * La pression : ralenti des la montee, puis plaque au sol des que l'index se leve, enfin attire vers le centre
     * pendant l'arrachement. Un etre en l'air est rabattu vers le sol.
     */
    private static void press(ServerLevel level, LivingEntity caster, State state, int tick) {
        double radius = PRESSURE_RADIUS * state.scale;
        boolean pinned = tick >= FINGER;
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(state.target, state.target).inflate(radius, 64, radius), e -> GravityCombat.canHit(caster, e))) {
            if (living.position().distanceToSqr(state.target) > radius * radius) continue;
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, pinned ? 4 : 1, false, false));
            if (!pinned) continue;
            Vec3 motion = living.getDeltaMovement();
            if (tick >= TEAR) {
                Vec3 pull = state.target.subtract(living.position()).multiply(1, 0, 1);
                if (pull.lengthSqr() > 1) motion = motion.add(pull.normalize().scale(.12));
            }
            living.setDeltaMovement(motion.x, Math.min(motion.y, 0) - (living.onGround() ? .1 : .6), motion.z);
            living.hurtMarked = true;
        }
    }

    // ------------------------------------------------------------------ pans de terrain

    /**
     * Met en file les blocs d'un pan : pour chaque colonne de son emprise, de {@code SLAB_ABOVE} couches au-dessus
     * de la surface jusqu'a sa profondeur dessous. Le client a capture les memes blocs pour les faire monter.
     */
    private static void tear(ServerLevel level, LivingEntity caster, State state, Slab slab) {
        if (!Destruction.allowed(level, caster)) return;
        int line = Mth.floor(state.target.y) - 1, reach = DevilKingTimeline.reach(state.scale);
        for (Column column : DevilKingTimeline.columns(slab, state.target)) {
            if (!level.hasChunk(column.x() >> 4, column.z() >> 4)) continue;
            int surface = DevilKingTimeline.surface(level, column.x(), column.z(), line, reach);
            if (surface == Integer.MIN_VALUE) continue;
            for (int y = surface + SLAB_ABOVE; y > surface - column.depth(); y--) {
                state.tearing.addLast(new BlockPos(column.x(), y, column.z()));
            }
        }
    }

    /** Retire les blocs des pans en attente, dans le budget de temps du tick. */
    private static void tearing(ServerLevel level, LivingEntity caster, State state) {
        if (state.tearing.isEmpty()) return;
        long start = System.nanoTime();
        double resistance = GravityCombat.resistance();
        while (!state.tearing.isEmpty() && System.nanoTime() - start < TEAR_NANOS) {
            BlockPos pos = state.tearing.removeFirst();
            if (!level.getBlockState(pos).isAir()) Destruction.removeBlock(level, caster, pos, resistance);
        }
    }

    // ------------------------------------------------------------------ impact

    /** L'impact ne s'esquive pas : degats degressifs sur le rayon du cratere, plafonnes par cible. */
    private static void impact(ServerLevel level, LivingEntity caster, State state) {
        double radius = CRATER_RADIUS * state.scale;
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(state.target, state.target).inflate(radius, 64, radius), e -> GravityCombat.canHit(caster, e))) {
            double distance = Math.sqrt(living.position().distanceToSqr(state.target));
            if (distance > radius) continue;
            strike(caster, state, living, (float) (state.damage * (1 - .6 * distance / radius)));
            living.setDeltaMovement(0, -2.5, 0);
            living.hurtMarked = true;
        }
        terraces(level, caster, state);
    }

    /** Un pan retombe : cratere secondaire et degats a qui se trouve dessous, dans le meme plafond. */
    private static void secondary(ServerLevel level, LivingEntity caster, State state, Secondary secondary) {
        Vec3 at = GravityCombat.ground(level, secondary.at(state.target).add(0, 12, 0));
        double radius = secondary.radius();
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius, 16, radius),
                e -> GravityCombat.canHit(caster, e))) {
            if (living.position().distanceToSqr(at) > radius * radius) continue;
            strike(caster, state, living, state.damage * SECONDARY_SHARE);
        }
        if (Destruction.allowed(level, caster)) {
            Destruction.burst(level, caster, BlockPos.containing(at), radius, radius * .45,
                    GravityCombat.resistance(), Math.max(1, radius / 4));
        }
    }

    /** Coup inesquivable, plafonne a {@link DevilKingTimeline#DAMAGE_CAP} par cible sur tout l'ultime. */
    private static void strike(LivingEntity caster, State state, LivingEntity living, float amount) {
        float power = caster instanceof ServerPlayer player ? SpellUtil.powerFactor(player) : 1f;
        float remaining = DAMAGE_CAP - state.dealt.getOrDefault(living.getUUID(), 0f);
        if (remaining <= 0) return;
        float capped = Math.min(amount, remaining / power);
        CombatEvasion.unavoidable(() -> {
            living.invulnerableTime = 0;
            CombatEvasion.consumeEvaded(living);
            GravityCombat.hurt(caster, living, capped, GravityMagic.Technique.DEVIL_KING);
        });
        state.dealt.merge(living.getUUID(), capped * power, Float::sum);
    }

    /**
     * Cratere en terrasses concentriques (1:07 de la reference) : chaque colonne est videe jusqu'au plancher de sa
     * terrasse, mesure depuis le sol de la cible, et rasee au-dessus (arbres, maisons). Le sol de chaque colonne est
     * cherche depuis celui de la cible ({@link DevilKingTimeline#surface}) et sert de ligne de coupe a
     * {@link Destruction#slice}, qui le garde quand la carte des hauteurs en sort (plafond). Les colonnes sont mises en
     * file par {@link Destruction#slice}, par segments de colonnes voisines au meme sol, de la terrasse du fond vers
     * le bord : le cratere s'ouvre du centre vers l'exterieur, dans le budget de temps de la destruction.
     */
    private static void terraces(ServerLevel level, LivingEntity caster, State state) {
        if (!Destruction.allowed(level, caster)) return;
        double reach = CRATER_RADIUS * state.scale * 1.08;
        int bound = (int) Math.ceil(reach);
        int cx = Mth.floor(state.target.x), cz = Mth.floor(state.target.z);
        int line = Mth.floor(state.target.y) - 1;
        int above = (int) Math.max(6, Math.round(24 * state.scale));
        int search = DevilKingTimeline.reach(state.scale);
        int size = bound * 2 + 1;
        int[] surface = new int[size * size];
        int[] floor = new int[size * size];
        byte[] band = new byte[size * size];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                int x = cx - bound + i, z = cz - bound + j, k = i * size + j;
                double dx = x + .5 - state.target.x, dz = z + .5 - state.target.z;
                int terrace = DevilKingTimeline.terrace(state.seed, dx, dz, state.scale);
                band[k] = (byte) terrace;
                if (terrace < 0 || !level.hasChunk(x >> 4, z >> 4)) {
                    band[k] = -1;
                    continue;
                }
                int ground = DevilKingTimeline.surface(level, x, z, line, search);
                // Destruction#slice coupe depuis la carte des hauteurs quand elle reste a portee : une branche de
                // bois au-dessus du feuillage la releve. On mesure alors la profondeur depuis elle, sinon la coupe
                // s'arreterait au-dessus du plancher et laisserait un pilier.
                int mapped = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                if (ground != Integer.MIN_VALUE && mapped > ground && mapped <= ground + above) ground = mapped;
                surface[k] = ground;
                floor[k] = line - (int) DevilKingTimeline.craterDepth(state.seed, dx, dz, state.scale) + 1;
                if (surface[k] == Integer.MIN_VALUE || surface[k] < floor[k]) band[k] = -1;
            }
        }
        double resistance = GravityCombat.resistance();
        for (int terrace = TERRACES - 1; terrace >= 0; terrace--) {
            for (int j = 0; j < size; j++) {
                int from = -1;
                for (int i = 0; i <= size; i++) {
                    int k = i * size + j;
                    boolean in = i < size && band[k] == terrace;
                    boolean same = in && from >= 0 && surface[k] == surface[from * size + j] && floor[k] == floor[from * size + j];
                    if (from >= 0 && !same) {
                        // Segment [from, i) : meme sol, meme plancher. La ligne de coupe est le sol lui-meme.
                        int f = from * size + j;
                        double y = surface[f] + 1;
                        double z = cz - bound + j + .5;
                        Destruction.slice(level, caster, new Vec3(cx - bound + from + .5, y, z),
                                new Vec3(cx - bound + i - 1 + .5, y, z), 0, surface[f] - floor[f], above, resistance);
                        from = -1;
                    }
                    if (in && from < 0) from = i;
                }
            }
        }
    }
}
