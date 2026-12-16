package com.blackclover.mod.magic.gravity;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.combat.ManaZone;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.gravity.GravityMagic.Technique;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.GravityFxPacket;
import com.blackclover.mod.network.GravityFxPacket.Pose;
import com.blackclover.mod.network.GravityFxPacket.Shape;
import com.blackclover.mod.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Autorite serveur des six techniques de gravite de Lucifero (docs/gameplay/LUCIFERO.md, section 4). Meme forme que
 * {@code LightCombat} : un sort actif par lanceur et par niveau, avance a la fin du tick du niveau, joueur ou PNJ.
 * Les clients ne recoivent que des {@link GravityFxPacket} : ils composent la geometrie eux-memes.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class GravityCombat {
    private static final int MAX_CASTS = 32;
    private static final Map<ServerLevel, Map<UUID, Cast>> ACTIVE = new HashMap<>();

    // Doigt du Roi : la pression part au tick 6 et ecrase la cible dans le sol.
    static final int FINGER_HIT = 6, FINGER_END = 12;
    static final double FINGER_RANGE = 40, FINGER_PIT = 2.5;
    /** Recul devant le point vise, dans la Zone de mana : le Doigt et la sphere se lisent avant de toucher. */
    private static final double ZONE_STANDOFF = 4;
    // Ecrasement : trois secondes de pression a partir du tick 8, un coup par seconde.
    static final int CRUSH_START = 8, CRUSH_END = 68, CRUSH_PERIOD = 20, CRUSH_HITS = 3;
    /** Rayon de l'Ecrasement : tout le champ de bataille, comme 1:56-2:06 (meme echelle que le champ de 64 blocs). */
    public static final double CRUSH_RADIUS = 64;
    /** Crateres de l'Ecrasement : un central large et plat, puis une couronne de douze crateres secondaires. */
    static final int CRUSH_CRATERS = 13;
    static final double CRUSH_CRATER_DEPTH = 2.5;
    // Singularite : sphere lancee au tick 6, 2,4 blocs par tick ; elle fore un tunnel puis implose.
    static final int SINGULARITY_LAUNCH = 6;
    /** Vitesse de la sphere, lue aussi par le client qui la fait avancer seul. */
    public static final double SINGULARITY_SPEED = 2.4;
    static final double SINGULARITY_RANGE = 48, SINGULARITY_BORE = 1.5,
            SINGULARITY_HIT = 1.8, IMPLODE_PULL = 6, IMPLODE_RADIUS = 3;
    /** Rafale tenue : une sphere toutes les quatre ticks, cinq au plus, un palier de mana par seconde. */
    public static final int VOLLEY_UPKEEP = 20;
    static final int VOLLEY_GAP = 4, VOLLEY_MAX = 5, VOLLEY_DAMAGE_HITS = 3;
    // Rochers arraches : le sol se souleve au tick 4, les etres restent cloues au sol, tout retombe au tick 40.
    static final int REVERSAL_LIFT = 4, REVERSAL_SLAM = 40, REVERSAL_END = 44, REVERSAL_BLOCKS = 72;
    static final double REVERSAL_RADIUS = 10, REVERSAL_HEIGHT = 6;
    // Distorsion de l'espace (ex-Anneau) : cinq secondes ; projectiles renvoyes, coups au contact divises par deux.
    static final int RING_END = 100;
    static final double RING_RADIUS = 4;
    static final float RING_MELEE_TAKEN = .5f;
    // Poing du Roi : attraction jusqu'au tick 8, coup au tick 14, puis vol rasant a travers les murs sur
    // fistDistance blocs (160 par defaut, a l'echelle de l'anime ou Asta part sur des kilometres).
    static final int FIST_PULL_END = 8, FIST_HIT = 14;
    static final double FIST_REACH = 4.5, FIST_SPEED = 6, FIST_RISE = .05;
    /**
     * Le corps projete detruit ce qu'il percute : trou de {@code FIST_HOLE} blocs de rayon par mur, avec
     * {@code FIST_WALL_DAMAGE} degats par mur (cinq murs au plus), {@code FIST_SLAM_DAMAGE} contre un mur trop dur, et
     * {@code FIST_LAND_DAMAGE} quand il retombe au sol, dans un cratere de {@code FIST_LAND_CRATER} blocs.
     */
    static final double FIST_HOLE = 2.5, FIST_LAND_CRATER = 9;
    /** Ticks de vol apres un mur pendant lesquels un nouveau contact compte comme le meme mur. */
    static final int FIST_WALL_GAP = 4;
    public static final float FIST_WALL_DAMAGE = 6, FIST_SLAM_DAMAGE = 12, FIST_LAND_DAMAGE = 8;
    static final int FIST_WALLS_HURT = 5;
    /** Apres l'atterrissage, la cible ne prend pas de degats de chute pendant ce temps (ticks). */
    static final int FIST_SAFE_FALL = 100;
    /** Cibles du Poing en vol, jusqu'au tick indique (garde-fou si l'atterrissage est manque). */
    private static final Map<LivingEntity, Long> FLYING = new java.util.WeakHashMap<>();
    /** Cibles du Poing qui n'ont pas encore touche le sol, avec leur lanceur (pour les regles de destruction). */
    private static final Map<UUID, LivingEntity> SLAM = new HashMap<>();
    /** Cibles projetees par le Poing, protegees des degats de chute jusqu'au tick indique. */
    private static final Map<UUID, Long> SAFE_FALL = new HashMap<>();

    private GravityCombat() {}

    private static final class Sphere {
        final int index;
        Vec3 position;
        final Vec3 direction;
        double travelled;
        boolean done;

        Sphere(int index, Vec3 position, Vec3 direction) {
            this.index = index;
            this.position = position;
            this.direction = direction;
        }
    }

    private static final class Cast {
        final Technique technique;
        final Vec3 aim;
        final float damage;
        final Map<UUID, Float> dealt = new HashMap<>();
        int age;
        final List<Sphere> spheres = new ArrayList<>();
        boolean volley, held;
        int lastSphere = -100;
        LivingEntity grabbed;
        Vec3 launch;
        int flight = -1, flightTicks, walls, lastWall = -1000;
        final List<UUID> lifted = new ArrayList<>();

        Cast(Technique technique, Vec3 aim, float damage) {
            this.technique = technique;
            this.aim = aim;
            this.damage = damage;
        }
    }

    // ---------------------------------------------------------------------------------------------- entree

    public static boolean begin(LivingEntity caster, Technique technique, Vec3 aim, float damage) {
        if (technique == Technique.DEVIL_KING || !(caster.level() instanceof ServerLevel level) || !caster.isAlive()
                || TimeStop.isFrozen(caster) || DevilKingGravity.active(caster)) return false;
        var casts = ACTIVE.computeIfAbsent(level, unused -> new HashMap<>());
        if (casts.size() >= MAX_CASTS || casts.containsKey(caster.getUUID())) return false;
        casts.put(caster.getUUID(), new Cast(technique, aim, damage));
        BCNetwork.sendNear(caster, GravityFxPacket.pose(caster.getId(), pose(technique), duration(technique)));
        SpellUtil.sound(level, caster.position(), castSound(technique), 1.4f, 1f);
        return true;
    }

    /** Singularite tenue : les spheres partent tant que {@link #endHold} n'a pas ete appele. */
    static boolean beginHold(LivingEntity caster, Vec3 aim, float damage) {
        if (!begin(caster, Technique.SINGULARITY, aim, damage)) return false;
        Cast cast = castOf(caster);
        cast.volley = true;
        cast.held = true;
        return true;
    }

    public static boolean holding(LivingEntity caster) {
        Cast cast = castOf(caster);
        return cast != null && cast.volley && cast.held;
    }

    public static void endHold(LivingEntity caster) {
        Cast cast = castOf(caster);
        if (cast != null) cast.held = false;
    }

    /** Vrai pendant un sort qui fige son lanceur (tout sauf l'Anneau et l'Ecrasement) ou pendant l'ultime. */
    public static boolean committed(LivingEntity caster) {
        if (DevilKingGravity.active(caster)) return true;
        Cast cast = castOf(caster);
        return cast != null && cast.technique != Technique.RING && cast.technique != Technique.CRUSH;
    }

    public static boolean ringActive(LivingEntity caster) {
        Cast cast = castOf(caster);
        return cast != null && cast.technique == Technique.RING;
    }

    /** Technique en cours (pour les poses et les tests), ou null. */
    public static Technique active(LivingEntity caster) {
        Cast cast = castOf(caster);
        return cast == null ? null : cast.technique;
    }

    public static void cancel(LivingEntity caster) {
        var casts = ACTIVE.get(caster.level());
        if (casts != null) stop(casts, caster, casts.get(caster.getUUID()));
    }

    private static Cast castOf(LivingEntity caster) {
        return ACTIVE.getOrDefault(caster.level(), Map.of()).get(caster.getUUID());
    }

    private static void stop(Map<UUID, Cast> casts, LivingEntity caster, Cast cast) {
        if (cast == null || !casts.remove(caster.getUUID(), cast)) return;
        if (cast.grabbed != null) cast.grabbed.setNoGravity(false);
        if (caster.level() instanceof ServerLevel level) release(level, cast);
    }

    /** Les etres cloues sous les Rochers arraches sont relaches si le sort est coupe. */
    private static void release(ServerLevel level, Cast cast) { cast.lifted.clear(); }

    // ------------------------------------------------------------------------------------------- charge

    /** Debut de la charge de l'ultime : le bourdon grave. */
    static void charge(LivingEntity caster) {
        SpellUtil.sound((ServerLevel) caster.level(), caster.position(), ModSounds.GRAVITY_CHARGE.get(), 1.4f, 1f);
        BCNetwork.sendNear(caster, GravityFxPacket.pose(caster.getId(), Pose.DEVIL_KING_GRAVITY_CHARGE,
                DevilKingTimeline.CHARGE));
    }

    static void chargePulse(LivingEntity caster, float ratio) {
        Vec3 center = caster.position().add(0, caster.getBbHeight() * .55, 0);
        fx(caster, Shape.CHARGE, center, center, 2f + ratio * 8f, 8);
    }

    // ------------------------------------------------------------------------------------------- evenements

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void interrupt(LivingDamageEvent event) {
        LivingEntity caster = event.getEntity();
        if (!(caster.level() instanceof ServerLevel level) || event.getAmount() <= 0) return;
        if (caster instanceof ServerPlayer player) {
            ManaCapability.get(player).ifPresent(data -> {
                var spell = data.selectedSpell();
                if (data.isCharging() && spell != null && spell.interruptibleCharge()
                        && data.attributeId().equals(GravityMagic.ID)) data.cancelCharge();
            });
        }
        // La pression royale ne se brise pas sur un coup : seuls la Singularite et le Poing, qui demandent
        // une visee, s'interrompent avant leur depart.
        var casts = ACTIVE.get(level);
        Cast cast = casts == null ? null : casts.get(caster.getUUID());
        if (cast != null && (cast.technique == Technique.SINGULARITY && cast.age < SINGULARITY_LAUNCH && !cast.volley
                || cast.technique == Technique.FIST && cast.age < FIST_HIT)) stop(casts, caster, cast);
    }

    /** Distorsion de l'espace (ch. 318) : un coup au contact glisse, divise par deux, et l'agresseur est repousse. */
    @SubscribeEvent
    public static void ring(LivingHurtEvent event) {
        LivingEntity defender = event.getEntity();
        if (!ringActive(defender) || !(event.getSource().getDirectEntity() instanceof LivingEntity attacker)
                || attacker.distanceTo(defender) > RING_RADIUS + 1) return;
        event.setAmount(event.getAmount() * RING_MELEE_TAKEN);
        Vec3 away = attacker.position().subtract(defender.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1e-4) away = new Vec3(1, 0, 0);
        attacker.setDeltaMovement(away.normalize().scale(1.6).add(0, .45, 0));
        attacker.hurtMarked = true;
        fx(defender, Shape.RING, defender.position(), attacker.position(), (float) RING_RADIUS, 6);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var casts = ACTIVE.get(level);
        if (casts == null) return;
        for (var entry : List.copyOf(casts.entrySet())) {
            UUID casterId = entry.getKey();
            Cast cast = entry.getValue();
            if (casts.get(casterId) != cast) continue;
            if (!(level.getEntity(casterId) instanceof LivingEntity caster)) {
                casts.remove(casterId, cast);
                release(level, cast);
            } else if (!caster.isAlive() || TimeStop.isFrozen(caster) || !advance(level, caster, cast)) {
                stop(casts, caster, cast);
            }
        }
        if (casts.isEmpty()) ACTIVE.remove(level);
    }

    private static boolean advance(ServerLevel level, LivingEntity caster, Cast cast) {
        int tick = cast.age++;
        return switch (cast.technique) {
            case FINGER -> finger(level, caster, cast, tick);
            case CRUSH -> crush(level, caster, cast, tick);
            case SINGULARITY -> singularity(level, caster, cast, tick);
            case REVERSAL -> reversal(level, caster, cast, tick);
            case RING -> ring(level, caster, cast, tick);
            case FIST -> fist(level, caster, cast, tick);
            case DEVIL_KING -> false;
        };
    }

    // ------------------------------------------------------------------------------------------- techniques

    /** Doigt du Roi : une colonne de pression invisible tombe sur la premiere cible de la ligne. */
    private static boolean finger(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick != FINGER_HIT) return tick < FINGER_END;
        Vec3 origin = ManaZone.origin(caster, cast.technique.id, hand(caster), cast.aim, ZONE_STANDOFF);
        Vec3 direction = cast.aim.subtract(origin).normalize();
        if (direction.lengthSqr() == 0) return false;
        BlockHitResult block = clip(level, caster, origin, origin.add(direction.scale(FINGER_RANGE)));
        if (block == null) return false;
        Vec3 end = block.getLocation();
        LivingEntity struck = firstAlong(level, caster, origin, end, .6);
        Vec3 point = struck != null ? struck.position() : end;
        if (struck != null && hurt(caster, struck, cast.damage, cast.technique)) {
            struck.setDeltaMovement(struck.getDeltaMovement().multiply(.2, 0, .2).add(0, -2.2, 0));
            struck.hurtMarked = true;
            struck.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 3, false, false));
        }
        if (struck != null || block.getType() == HitResult.Type.BLOCK) {
            pit(level, caster, BlockPos.containing(point.x, point.y - .5, point.z), FINGER_PIT, FINGER_PIT);
            SpellUtil.sound(level, point, ModSounds.GRAVITY_FIST_IMPACT.get(), 1.2f, 1.25f);
            fx(caster, Shape.IMPACT, point, point, (float) FINGER_PIT, 10);
        }
        fx(caster, Shape.FINGER, origin, point, .4f, 10);
        return true;
    }

    /** Ecrasement : tout ce qui se tient dans la zone est plaque au sol trois secondes. */
    private static boolean crush(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        double radius = CRUSH_RADIUS * scale();
        Vec3 center = ground(level, cast.aim);
        if (tick == CRUSH_START) {
            fx(caster, Shape.CRUSH, center, center, (float) radius, CRUSH_END - CRUSH_START);
            crushCraters(level, caster, center, radius);
            SpellUtil.screenFx(level, center, radius * 2.5, .9f, 18, 0, 3, GravityMagic.COLOR);
        }
        if (tick < CRUSH_START) return true;
        float cap = CRUSH_HITS * cast.damage * power(caster);
        boolean strike = (tick - CRUSH_START) % CRUSH_PERIOD == 0;
        for (LivingEntity target : within(level, caster, center, radius)) {
            // Le coup d'abord : son recul vanilla souleverait la cible, la pression l'annule aussitot.
            if (strike) cappedHurt(caster, target, cast, cap, cast.damage);
            Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(motion.x * .25, Math.min(motion.y, -.6), motion.z * .25);
            target.hurtMarked = true;
            target.fallDistance = 0;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 4, false, false));
        }
        return tick < CRUSH_END;
    }

    /**
     * Crateres de l'Ecrasement, en largeur et pas en profondeur (1:56-2:06 de la reference) : un grand cratere plat au
     * centre, puis une couronne de crateres secondaires qui couvre tout le rayon. Ils passent par
     * {@link Destruction#press} (budget en temps, aucun empilement) : la zone s'aplatit sans retarder le serveur.
     * Renvoie le nombre de crateres mis en file.
     */
    public static int crushCraters(ServerLevel level, LivingEntity caster, Vec3 center, double radius) {
        double scale = BCConfig.DESTRUCTION_SCALE.get();
        int opened = 0;
        if (Destruction.press(level, caster, BlockPos.containing(center), radius * .6 * scale,
                Math.max(1, CRUSH_CRATER_DEPTH * scale), radius * .15, resistance())) opened++;
        Random random = new Random(caster.getId() * 17L + level.getGameTime());
        for (int i = 1; i < CRUSH_CRATERS; i++) {
            double angle = Mth.TWO_PI * i / (CRUSH_CRATERS - 1) + random.nextDouble() * .5;
            double distance = radius * (.55 + .35 * random.nextDouble());
            Vec3 at = center.add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
            if (DevilPresence.crater(level, caster, at, radius * (.15 + .1 * random.nextDouble()))) opened++;
        }
        return opened;
    }

    /** Singularite : une sphere noire fore le decor en ligne droite puis implose en attirant tout. */
    private static boolean singularity(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        boolean launch = cast.volley
                ? cast.held && cast.spheres.size() < VOLLEY_MAX && tick >= SINGULARITY_LAUNCH
                && tick - cast.lastSphere >= VOLLEY_GAP
                : tick == SINGULARITY_LAUNCH;
        if (launch) {
            // Dans la Zone de mana, la salve vise l'etre sous le reticule : sans lui, la sphere naitrait derriere.
            Vec3 aim = !cast.volley || !(caster instanceof ServerPlayer player) ? cast.aim
                    : ManaZone.carries(caster, cast.technique.id)
                    ? ManaZone.aimed(player, SINGULARITY_RANGE, living -> canHit(caster, living))
                    : SpellUtil.aimPoint(player, SINGULARITY_RANGE);
            Vec3 origin = ManaZone.origin(caster, cast.technique.id, hand(caster), aim, ZONE_STANDOFF);
            Vec3 direction = aim.subtract(origin).normalize();
            if (direction.lengthSqr() > 0) {
                Sphere sphere = new Sphere(cast.spheres.size(), origin, direction);
                cast.spheres.add(sphere);
                cast.lastSphere = tick;
                double range = SINGULARITY_RANGE * rangeFactor(caster);
                fx(caster, Shape.SINGULARITY, origin, origin.add(direction.scale(range)), (float) SINGULARITY_BORE,
                        (int) Math.ceil(range / SINGULARITY_SPEED), sphere.index);
                SpellUtil.sound(level, origin, ModSounds.GRAVITY_SINGULARITY.get(), 1.2f, 1f);
            }
        }
        boolean flying = false;
        for (Sphere sphere : cast.spheres) {
            if (sphere.done) continue;
            flying = true;
            fly(level, caster, cast, sphere);
        }
        if (cast.volley) return cast.held && tick < SINGULARITY_LAUNCH + VOLLEY_GAP * VOLLEY_MAX + 2 || flying;
        return tick <= SINGULARITY_LAUNCH || flying;
    }

    private static void fly(ServerLevel level, LivingEntity caster, Cast cast, Sphere sphere) {
        double range = SINGULARITY_RANGE * rangeFactor(caster);
        Vec3 next = sphere.position.add(sphere.direction.scale(SINGULARITY_SPEED));
        sphere.travelled += SINGULARITY_SPEED;
        boolean blocked = bore(level, caster, next);
        LivingEntity struck = firstAlong(level, caster, sphere.position, next, SINGULARITY_HIT);
        sphere.position = next;
        if (struck != null || blocked || sphere.travelled >= range || !level.hasChunkAt(BlockPos.containing(next))) {
            implode(level, caster, cast, sphere, struck != null ? struck.getBoundingBox().getCenter() : next);
        }
    }

    /** Fore une sphere de decor ; vrai si un bloc trop dur l'arrete. */
    private static boolean bore(ServerLevel level, LivingEntity caster, Vec3 center) {
        double radius = SINGULARITY_BORE * scale();
        int r = Mth.ceil(radius);
        BlockPos origin = BlockPos.containing(center);
        boolean blocked = false;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-r, -r, -r), origin.offset(r, r, r))) {
            if (pos.distToCenterSqr(center) > radius * radius) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (!Destruction.removeBlock(level, caster, pos, resistance()) && !state.getCollisionShape(level, pos).isEmpty()
                    && pos.distToCenterSqr(center) < 1) blocked = true;
        }
        return blocked;
    }

    private static void implode(ServerLevel level, LivingEntity caster, Cast cast, Sphere sphere, Vec3 point) {
        sphere.done = true;
        float cap = (cast.volley ? VOLLEY_DAMAGE_HITS : 1) * cast.damage * power(caster);
        for (LivingEntity target : within(level, caster, point, IMPLODE_PULL * scale())) {
            Vec3 pull = point.subtract(target.getBoundingBox().getCenter());
            double distance = pull.length();
            if (distance > 1e-3) {
                target.setDeltaMovement(target.getDeltaMovement().add(pull.normalize().scale(Math.min(1.4, distance * .35))));
                target.hurtMarked = true;
            }
            if (distance <= IMPLODE_RADIUS * scale()) cappedHurt(caster, target, cast, cap, cast.damage);
        }
        pit(level, caster, BlockPos.containing(point), 3.5, 3.5);
        fx(caster, Shape.IMPLODE, point, point, (float) (IMPLODE_RADIUS * scale()), 14, sphere.index);
        SpellUtil.sound(level, point, ModSounds.GRAVITY_IMPLODE.get(), 1.6f, 1f);
        SpellUtil.screenFx(level, point, 24, .6f, 10, 0, 2, GravityMagic.COLOR);
    }

    /**
     * Rochers arraches (identifiant {@code gravity_reversal}) : la couche superieure du sol s'arrache et monte pendant
     * que la gravite cloue les etres de la zone au sol, puis les rochers s'abattent sur eux (ch. 328 : il lance des
     * rochers ; personne n'est souleve, docs/gameplay/LUCIFERO.md, section 11). Les blocs arraches sont transmis aux clients (position puis etat) pour qu'ils les fassent flotter.
     */
    private static boolean reversal(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        double radius = REVERSAL_RADIUS * scale();
        Vec3 center = ground(level, cast.aim);
        if (tick == REVERSAL_LIFT) {
            int[] torn = tear(level, caster, center, radius * .75);
            fx(caster, Shape.REVERSAL, center, center.add(0, REVERSAL_HEIGHT, 0), (float) radius,
                    REVERSAL_SLAM - REVERSAL_LIFT, torn);
            SpellUtil.sound(level, center, ModSounds.GRAVITY_REVERSAL_LIFT.get(), 1.6f, 1f);
            for (LivingEntity target : within(level, caster, center, radius)) cast.lifted.add(target.getUUID());
        }
        if (tick > REVERSAL_LIFT && tick < REVERSAL_SLAM) {
            // Personne ne flotte (ch. 328) : la gravite cloue au sol ceux qui sont sous les rochers qui montent.
            for (UUID id : cast.lifted) {
                if (!(level.getEntity(id) instanceof LivingEntity target) || !target.isAlive()) continue;
                Vec3 motion = target.getDeltaMovement();
                target.setDeltaMovement(motion.x * .25, Math.min(motion.y, -.6), motion.z * .25);
                target.hurtMarked = true;
                target.fallDistance = 0;
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 4, false, false));
            }
        }
        if (tick == REVERSAL_SLAM) {
            // Les rochers s'abattent sur eux.
            for (UUID id : cast.lifted) {
                if (!(level.getEntity(id) instanceof LivingEntity target) || !target.isAlive()) continue;
                target.setDeltaMovement(0, -3.2, 0);
                target.hurtMarked = true;
                target.fallDistance = 0;
                hurt(caster, target, cast.damage, cast.technique);
            }
            cast.lifted.clear();
            Destruction.press(level, caster, BlockPos.containing(center), radius * .9 * BCConfig.DESTRUCTION_SCALE.get(),
                    3 * destruction(), radius * .2, resistance());
            fx(caster, Shape.SLAM, center.add(0, REVERSAL_HEIGHT, 0), center, (float) radius, 16);
            SpellUtil.sound(level, center, ModSounds.GRAVITY_REVERSAL_SLAM.get(), 2f, 1f);
            SpellUtil.screenFx(level, center, radius * 3, 1.4f, 20, .15f, 4, GravityMagic.COLOR);
        }
        return tick < REVERSAL_END;
    }

    /** Arrache jusqu'a {@link #REVERSAL_BLOCKS} blocs de surface ; renvoie (position compactee, etat) par bloc. */
    private static int[] tear(ServerLevel level, LivingEntity caster, Vec3 center, double radius) {
        if (!Destruction.allowed(level, caster)) return new int[0];
        Random random = new Random(caster.getId() * 31L + level.getGameTime());
        List<Integer> data = new ArrayList<>();
        int r = Mth.ceil(radius);
        int attempts = 0;
        while (data.size() < REVERSAL_BLOCKS * 2 && attempts++ < REVERSAL_BLOCKS * 4) {
            int dx = random.nextInt(r * 2 + 1) - r, dz = random.nextInt(r * 2 + 1) - r;
            if (dx * dx + dz * dz > radius * radius) continue;
            int x = Mth.floor(center.x) + dx, z = Mth.floor(center.z) + dz;
            if (!level.hasChunkAt(new BlockPos(x, (int) center.y, z))) continue;
            BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
            if (Math.abs(top.getY() - center.y) > 6) continue;
            BlockState state = level.getBlockState(top);
            if (state.isAir() || !state.getFluidState().isEmpty()) continue;
            if (!Destruction.removeBlock(level, caster, top, resistance())) continue;
            data.add(dx + 64 | (top.getY() - Mth.floor(center.y) + 64) << 7 | (dz + 64) << 14);
            data.add(Block.getId(state));
        }
        return data.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Distorsion de l'espace : les projectiles qui entrent dans la sphere repartent vers leur tireur. */
    private static boolean ring(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) fx(caster, Shape.RING, caster.position(), caster.position(), (float) RING_RADIUS, RING_END);
        Vec3 center = caster.getBoundingBox().getCenter();
        for (Projectile projectile : level.getEntitiesOfClass(Projectile.class,
                caster.getBoundingBox().inflate(RING_RADIUS), p -> p.getOwner() != caster)) {
            Vec3 motion = projectile.getDeltaMovement();
            if (motion.dot(center.subtract(projectile.position())) <= 0) continue;
            projectile.setDeltaMovement(motion.scale(-1.2));
            projectile.setOwner(caster);
            projectile.hurtMarked = true;
            fx(caster, Shape.RING, center, projectile.position(), .8f, 6);
        }
        return tick < RING_END;
    }

    /**
     * Poing du Roi : la cible est attiree vers Lucifero, frappee, puis projetee trente blocs plus loin ; le
     * serveur suit son vol et ouvre un passage dans les murs qu'elle traverse.
     */
    private static boolean fist(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) {
            cast.grabbed = nearest(level, caster, cast.aim, 3.5);
            if (cast.grabbed != null) {
                // Saisie par le poing, la cible echappe au champ (qui annulerait l'attraction) jusqu'au coup.
                FLYING.put(cast.grabbed, level.getGameTime() + FIST_HIT + 2);
                fx(caster, Shape.PULL, hand(caster), cast.grabbed.getBoundingBox().getCenter(), .6f, FIST_HIT,
                        cast.grabbed.getId());
            }
        }
        LivingEntity target = cast.grabbed;
        if (target != null && !target.isAlive()) {
            cast.grabbed = null;
            return false;
        }
        if (tick <= FIST_PULL_END && target != null) {
            Vec3 front = caster.position().add(flatLook(caster).scale(2)).add(0, .3, 0);
            Vec3 pull = front.subtract(target.position());
            target.setDeltaMovement(pull.scale(Math.min(.6, 3 / Math.max(1, pull.length()))));
            target.hurtMarked = true;
            target.fallDistance = 0;
        }
        if (tick > FIST_PULL_END && tick < FIST_HIT && target != null) {
            target.setDeltaMovement(target.getDeltaMovement().scale(.3));
            target.hurtMarked = true;
        }
        if (tick == FIST_HIT) {
            Vec3 heading = flatLook(caster).add(0, FIST_RISE, 0).normalize();
            Vec3 knuckles = hand(caster).add(heading.scale(1.2));
            fx(caster, Shape.FIST, knuckles, knuckles.add(heading.scale(4)), 1.2f, 10);
            SpellUtil.sound(level, knuckles, ModSounds.GRAVITY_FIST.get(), 1.6f, 1f);
            if (target == null || target.distanceTo(caster) > FIST_REACH + target.getBbWidth()) {
                cast.grabbed = null;
                pit(level, caster, BlockPos.containing(knuckles.add(heading.scale(3))), 2.5, 2);
                return true;
            }
            if (!hurt(caster, target, cast.damage, cast.technique)) {
                cast.grabbed = null;
                return true;
            }
            cast.launch = heading.scale(FIST_SPEED);
            cast.flight = 0;
            cast.flightTicks = flightTicks(caster);
            cast.walls = 0;
            cast.lastWall = -1000;
            target.setNoGravity(true);
            FLYING.put(target, level.getGameTime() + cast.flightTicks + 2);
            fx(caster, Shape.IMPACT, target.getBoundingBox().getCenter(), target.getBoundingBox().getCenter(), 2.2f, 10);
            SpellUtil.screenFx(level, target.position(), 32, 1.1f, 12, .1f, 5, GravityMagic.COLOR);
        }
        if (cast.flight >= 0 && target != null) return flight(level, caster, cast, target);
        return tick < FIST_HIT + 4;
    }

    private static boolean flight(ServerLevel level, LivingEntity caster, Cast cast, LivingEntity target) {
        Vec3 center = target.getBoundingBox().getCenter();
        Vec3 ahead = center.add(cast.launch);
        // Jamais hors de la zone simulee : une cible qui entrerait dans un chunk sans tick resterait figee en l'air,
        // sans gravite. Le vol s'arrete donc juste avant, comme contre un mur trop dur.
        // Marge d'un demi-chunk : apres l'arret, le corps glisse encore un peu et ne doit pas franchir le bord.
        if (!flyable(level, ahead.add(cast.launch.normalize().scale(target.getBbWidth() + 8)))) {
            land(level, caster, cast, target, target.position());
            return false;
        }
        BlockHitResult hit = clip(level, caster, center, ahead.add(cast.launch.normalize().scale(target.getBbWidth())));
        if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
            // Le corps defonce le mur : un trou rond bien plus large que lui, et le choc lui coute des PV. Contre un
            // mur trop dur pour ceder, il s'y ecrase.
            boolean through = smash(level, caster, hit.getBlockPos());
            fx(caster, Shape.IMPACT, hit.getLocation(), hit.getLocation(), 2.6f, 10);
            SpellUtil.sound(level, hit.getLocation(), ModSounds.GRAVITY_FIST_IMPACT.get(), 1.6f, .8f);
            SpellUtil.screenFx(level, hit.getLocation(), 24, .7f, 8, 0, 2, GravityMagic.COLOR);
            if (!through) {
                collide(target, FIST_SLAM_DAMAGE);
                land(level, caster, cast, target, hit.getLocation());
                return false;
            }
            // Un mur, un choc : sous charge, le trou peut se finir au tick suivant et le corps retoucher le meme mur.
            if (cast.flight - cast.lastWall > FIST_WALL_GAP && cast.walls++ < FIST_WALLS_HURT) {
                collide(target, FIST_WALL_DAMAGE);
            }
            cast.lastWall = cast.flight;
        }
        target.setDeltaMovement(cast.launch);
        target.hurtMarked = true;
        target.fallDistance = 0;
        if (++cast.flight >= cast.flightTicks) {
            land(level, caster, cast, target, target.position());
            return false;
        }
        return true;
    }

    private static void land(ServerLevel level, LivingEntity caster, Cast cast, LivingEntity target, Vec3 point) {
        FLYING.remove(target);
        target.setNoGravity(false);
        // Elan restant, sauf au bord de la zone simulee : la le corps retombe a la verticale.
        Vec3 heading = cast.launch.normalize();
        target.setDeltaMovement(flyable(level, target.position().add(heading.scale(8))) ? heading.scale(.4) : Vec3.ZERO);
        target.hurtMarked = true;
        target.fallDistance = 0;
        if (SAFE_FALL.size() > 256) SAFE_FALL.values().removeIf(until -> until < level.getGameTime());
        SAFE_FALL.put(target.getUUID(), level.getGameTime() + FIST_SAFE_FALL);
        cast.grabbed = null;
        fx(caster, Shape.IMPACT, point, point, 3.5f, 14);
        SpellUtil.screenFx(level, point, 28, .9f, 12, 0, 3, GravityMagic.COLOR);
        // Le corps retombe : au contact du sol, il s'y ecrase (cratere et degats), sans les degats de chute vanilla.
        if (SLAM.size() > 256) SLAM.keySet().removeIf(id -> !SAFE_FALL.containsKey(id));
        SLAM.put(target.getUUID(), caster);
        if (target.onGround()) slam(level, target);
    }

    /** Trou rond de {@link #FIST_HOLE} blocs autour du point d'impact ; faux si le bloc touche resiste. */
    private static boolean smash(ServerLevel level, LivingEntity caster, BlockPos wall) {
        boolean through = true;
        int r = Mth.ceil(FIST_HOLE);
        double limit = FIST_HOLE * FIST_HOLE;
        for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-r, -r, -r), wall.offset(r, r, r))) {
            if (pos.distSqr(wall) > limit) continue;
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && !Destruction.removeBlock(level, caster, pos, resistance())
                    && !state.getCollisionShape(level, pos).isEmpty() && pos.equals(wall)) through = false;
        }
        return through;
    }

    /** Choc du corps projete contre le decor : degats a chaque contact, pas de fenetre d'invulnerabilite. */
    private static void collide(LivingEntity target, float damage) {
        target.invulnerableTime = 0;
        target.hurt(target.damageSources().flyIntoWall(), damage);
    }

    /** Atterrissage du corps projete : cratere large, degats fixes. */
    private static void slam(ServerLevel level, LivingEntity target) {
        LivingEntity caster = SLAM.remove(target.getUUID());
        if (caster == null) return;
        Vec3 point = target.position();
        Destruction.press(level, caster, BlockPos.containing(point.x, point.y - .5, point.z),
                FIST_LAND_CRATER * destruction(), 2 * destruction(), 3, resistance());
        collide(target, FIST_LAND_DAMAGE);
        fx(caster, Shape.IMPACT, point, point, 4.5f, 16);
        SpellUtil.sound(level, point, ModSounds.GRAVITY_FIST_IMPACT.get(), 2f, .7f);
        SpellUtil.screenFx(level, point, 32, 1f, 14, 0, 3, GravityMagic.COLOR);
    }

    // ---------------------------------------------------------------------------------------------- outils

    /** Nombre de ticks de vol du Poing : la distance configuree, mise a l'echelle de la portee du lanceur. */
    static int flightTicks(LivingEntity caster) {
        return Math.max(1, (int) Math.ceil(BCConfig.GRAVITY_FIST_DISTANCE.get() * rangeFactor(caster) / FIST_SPEED));
    }

    /** Une cible projetee peut-elle passer ici : chunk simule (entites tickees), dans la bordure et le monde. */
    public static boolean flyable(ServerLevel level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        return !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.isPositionEntityTicking(pos);
    }

    /**
     * Cible du Poing, de sa saisie a la fin de son vol. Le champ de Lucifero ne la plaque pas : sinon, sa propre aura
     * (qui touche une cible de grade inferieur au Capitaine) annulerait l'attraction puis la projection.
     */
    public static boolean flying(LivingEntity target) {
        Long until = FLYING.get(target);
        return until != null && target.level().getGameTime() <= until;
    }

    /** La cible du Poing est encore protegee de la chute qui suit sa projection. */
    public static boolean fallSafe(LivingEntity target) {
        Long until = SAFE_FALL.get(target.getUUID());
        return until != null && target.level().getGameTime() <= until;
    }

    /** Pas de degats de chute apres une projection du Poing : la retombee fait partie du coup, pas d'un bug. */
    @SubscribeEvent
    public static void safeFall(net.minecraftforge.event.entity.living.LivingFallEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || SAFE_FALL.isEmpty() && SLAM.isEmpty()) return;
        if (fallSafe(target)) {
            event.setDamageMultiplier(0);
            if (target.level() instanceof ServerLevel level) slam(level, target);
        } else {
            SAFE_FALL.remove(target.getUUID());
            SLAM.remove(target.getUUID());
        }
    }

    /**
     * Contact avec le sol apres le vol, meme sans chute vanilla (un etre plaque par le champ n'accumule aucune
     * hauteur de chute) : l'ecrasement part au premier tick au sol.
     */
    @SubscribeEvent
    public static void landing(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent event) {
        if (SLAM.isEmpty()) return;
        LivingEntity target = event.getEntity();
        if (target.onGround() && !flying(target) && target.level() instanceof ServerLevel level
                && SLAM.containsKey(target.getUUID())) {
            slam(level, target);
        }
    }

    static boolean canHit(LivingEntity caster, LivingEntity target) {
        if (caster == target || !target.isAlive() || target.isSpectator() || caster.isAlliedTo(target)) return false;
        if (caster instanceof RpgNpcEntity npc && !npc.mayFight(target)) return false;
        if (target instanceof OwnableEntity pet && caster.getUUID().equals(pet.getOwnerUUID())) return false;
        return !(caster instanceof Player player && target instanceof Player other) || player.canHarmPlayer(other);
    }

    static boolean hurt(LivingEntity caster, LivingEntity target, float damage, Technique technique) {
        if (caster instanceof ServerPlayer player) return SpellUtil.hurt(target, player, damage, technique.id);
        return target.hurt(caster.damageSources().indirectMagic(caster, caster), damage * power(caster));
    }

    /** Coup d'une technique a coups multiples, plafonne par cible comme dans {@code LightCombat}. */
    private static void cappedHurt(LivingEntity caster, LivingEntity target, Cast cast, float cap, float damage) {
        float remaining = cap - cast.dealt.getOrDefault(target.getUUID(), 0f);
        if (remaining <= 0) return;
        float before = target.getHealth();
        target.invulnerableTime = 0;
        CombatEvasion.consumeEvaded(target);
        float amount = Math.min(remaining / power(caster), damage);
        if (hurt(caster, target, amount, cast.technique)) {
            cast.dealt.merge(target.getUUID(), Math.max(0, before - target.getHealth()), Float::sum);
        } else if (CombatEvasion.consumeEvaded(target)) {
            cast.dealt.merge(target.getUUID(), amount * power(caster), Float::sum);
        }
    }

    private static float power(LivingEntity caster) { return SpellUtil.powerFactor(caster); }

    private static double rangeFactor(LivingEntity caster) { return SpellUtil.rangeFactor(caster); }

    private static List<LivingEntity> within(ServerLevel level, LivingEntity caster, Vec3 center, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                entity -> canHit(caster, entity) && entity.getBoundingBox().getCenter().distanceToSqr(center) <= radius * radius);
    }

    private static LivingEntity firstAlong(ServerLevel level, LivingEntity caster, Vec3 start, Vec3 end, double width) {
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(width),
                entity -> canHit(caster, entity))) {
            var collision = target.getBoundingBox().inflate(width).clip(start, end);
            if (collision.isEmpty()) continue;
            double distance = collision.get().distanceToSqr(start);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = target;
            }
        }
        return best;
    }

    private static LivingEntity nearest(ServerLevel level, LivingEntity caster, Vec3 point, double radius) {
        LivingEntity best = null;
        double bestDistance = radius * radius;
        for (LivingEntity target : within(level, caster, point, radius)) {
            double distance = target.getBoundingBox().getCenter().distanceToSqr(point);
            if (distance <= bestDistance && caster.hasLineOfSight(target)) {
                bestDistance = distance;
                best = target;
            }
        }
        return best;
    }

    static BlockHitResult clip(ServerLevel level, Entity caster, Vec3 start, Vec3 end) {
        if (!level.hasChunkAt(BlockPos.containing(start))) return null;
        Vec3 reach = end;
        for (int i = 0; i < 12 && !level.hasChunksAt(BlockPos.containing(start), BlockPos.containing(reach)); i++) {
            reach = start.lerp(reach, .5);
        }
        if (!level.hasChunksAt(BlockPos.containing(start), BlockPos.containing(reach))) return null;
        return level.clip(new ClipContext(start, reach, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
    }

    /** Point au sol sous la visee (la visee peut etre le centre d'un etre en vol). */
    static Vec3 ground(ServerLevel level, Vec3 aim) {
        BlockHitResult hit = level.clip(new ClipContext(aim, aim.add(0, -16, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, (Entity) null));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : aim;
    }

    static Vec3 hand(LivingEntity caster) {
        return caster.getEyePosition().add(0, -.36, 0).add(caster.getLookAngle().scale(.6));
    }

    private static Vec3 flatLook(LivingEntity caster) {
        Vec3 look = caster.getLookAngle().multiply(1, 0, 1);
        return look.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : look.normalize();
    }

    private static void pit(ServerLevel level, LivingEntity caster, BlockPos center, double radius, double depth) {
        Destruction.combatPit(level, caster, center, radius * destruction(), depth * destruction(), resistance());
    }

    private static double scale() { return BCConfig.GRAVITY_SCALE.get(); }

    private static double destruction() { return BCConfig.DESTRUCTION_SCALE.get() * scale(); }

    static double resistance() { return BCConfig.GRAVITY_BLOCK_RESISTANCE.get(); }

    static Pose pose(Technique technique) {
        return switch (technique) {
            case FINGER -> Pose.KINGS_FINGER;
            case CRUSH -> Pose.GRAVITY_CRUSH;
            case SINGULARITY -> Pose.SINGULARITY;
            case REVERSAL -> Pose.GRAVITY_REVERSAL;
            case RING -> Pose.GRAVITY_RING;
            case FIST -> Pose.KINGS_FIST;
            case DEVIL_KING -> Pose.DEVIL_KING_GRAVITY;
        };
    }

    static int duration(Technique technique) {
        return switch (technique) {
            case FINGER -> FINGER_END + 4;
            case CRUSH -> 24;
            case SINGULARITY -> 16;
            case REVERSAL -> REVERSAL_END;
            case RING -> 20;
            case FIST -> FIST_HIT + 10;
            case DEVIL_KING -> DevilKingTimeline.RELEASE;
        };
    }

    private static SoundEvent castSound(Technique technique) {
        return switch (technique) {
            case FINGER -> ModSounds.GRAVITY_FINGER.get();
            case CRUSH -> ModSounds.GRAVITY_CRUSH.get();
            case SINGULARITY -> ModSounds.GRAVITY_CHARGE.get();
            case REVERSAL -> ModSounds.GRAVITY_CHARGE.get();
            case RING -> ModSounds.GRAVITY_RING.get();
            case FIST -> ModSounds.GRAVITY_FIST.get();
            case DEVIL_KING -> ModSounds.DEVIL_KING_RISE.get();
        };
    }

    static void fx(LivingEntity caster, Shape shape, Vec3 start, Vec3 end, float size, int ticks, int... extra) {
        BCNetwork.sendNear(caster, new GravityFxPacket(shape, caster.getId(), start, end, size, ticks, extra));
    }
}
