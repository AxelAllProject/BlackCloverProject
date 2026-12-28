package com.blackclover.mod.magic.shadow;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.combat.ManaZone;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.ShadowCloneEntity;
import com.blackclover.mod.form.Form;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.shadow.ShadowMagic.Technique;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.ShadowFxPacket;
import com.blackclover.mod.network.ShadowFxPacket.Clip;
import com.blackclover.mod.network.ShadowFxPacket.Shape;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Autorite serveur des sorts d'ombre de Nacht et des capacites de ses Unions (docs/gameplay/NACHT.md, section 3). Meme
 * forme que {@code GravityCombat} : un sort actif par lanceur et par niveau, avance a la fin du tick, joueur ou PNJ.
 * S'y ajoutent ce qui dure au-dela du geste : etres tenus ({@link #held}), couloirs et terrains de chasse.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class ShadowCombat {
    private static final int MAX_CASTS = 32;

    // Plongee : sous l'ombre au tick 5, derriere la cible au tick 8.
    static final int DIVE_UNDER = 5, DIVE_RISE = 8, DIVE_END = 12, DIVE_VEIL = 40, AMBUSH_TICKS = 60;
    public static final float AMBUSH_POWER = 1.6f;
    // Entrave : l'ombre quitte ses pieds au tick 7 et court au sol ; dans la Zone de mana, elle s'ouvre sur place.
    static final int BIND_HIT = 7, BIND_END = 14, BIND_HOLD = 50;
    static final double BIND_MIN = 3, BIND_MAX = 7, CREEP_SPEED = 2.5;
    // Couloir : les portes s'ouvrent au tick 9.
    static final int DOORS_OPEN = 9, DOORS_END = 14, DOORS_TICKS = 160, DOOR_PAUSE = 20;
    static final double DOOR_REACH = .9, CORRIDOR_RANGE = 64;
    // Jardin : les mains saisissent au tick 10, entrainent sous terre au tick 20, relachent au tick 44.
    static final int GARDEN_GRAB = 10, GARDEN_UNDER = 20, GARDEN_RELEASE = 44, GARDEN_END = 50, GARDEN_VICTIMS = 8;
    static final double GARDEN_RADIUS = 9, GARDEN_THROW = 14, GARDEN_HEIGHT = 6;
    // Terrain de chasse.
    static final int PRISON_OPEN = 11, PRISON_END = 16, PRISON_TICKS = 180, PRISON_ZONE_TICKS = 280;
    static final double PRISON_RADIUS = 12, PRISON_ZONE_RADIUS = 20;
    public static final float PRISON_POWER = 1.35f;
    // Unions.
    static final int PACK_CALL = 8, PACK_END = 12, PACK_SIZE = 3, PACK_TICKS = 200;
    static final int RUSH_START = 6, RUSH_STOP = 18, RUSH_END = 20;
    static final double RUSH_SPEED = 1.15, RUSH_REACH = 1.6;
    static final int CLAW_START = 4, CLAW_GAP = 4, CLAWS = 5, CLAW_END = 24;
    static final double CLAW_RANGE = 10;
    static final int CRY = 12, CRY_END = 20, CRY_HOLD = 40;
    static final double CRY_RADIUS = 14;
    // Tombeau : ferme au tick 10, scelle au tick 100.
    static final int TOMB_CLOSE = 10, TOMB_SEAL = 100, TOMB_END = 106;

    /** Un etre libere d'une entrave ne peut pas etre repris aussitot : deux controles ne s'enchainent pas. */
    static final int HOLD_REST = 30;

    private static final Map<ServerLevel, Map<UUID, Cast>> ACTIVE = new HashMap<>();
    private static final Map<LivingEntity, Held> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> RESTED = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> AMBUSH = new WeakHashMap<>();
    private static final Map<ServerLevel, List<Field>> FIELDS = new HashMap<>();
    private static final Map<ServerLevel, List<Corridor>> CORRIDORS = new HashMap<>();

    private ShadowCombat() {}

    private static final class Cast {
        final Technique technique;
        final LivingEntity target;
        final Vec3 aim;
        final float damage, charge;
        final Set<UUID> struck = new HashSet<>();
        final List<LivingEntity> victims = new ArrayList<>();
        int age, arrival = -1;
        Vec3 center;

        Cast(Technique technique, LivingEntity target, Vec3 aim, float damage, float charge) {
            this.technique = technique;
            this.target = target;
            this.aim = aim;
            this.damage = damage;
            this.charge = charge;
        }
    }

    /** @param hidden sous terre : invisible et hors d'atteinte ; {@code keeper} : seul etre qui peut encore l'atteindre, ou null */
    private record Held(long until, Vec3 anchor, boolean hidden, LivingEntity keeper) {}

    private static final class Field {
        final LivingEntity owner;
        final double radius;
        final long until;
        final boolean follows;
        Vec3 center;

        Field(LivingEntity owner, Vec3 center, double radius, long until, boolean follows) {
            this.owner = owner;
            this.center = center;
            this.radius = radius;
            this.until = until;
            this.follows = follows;
        }

        boolean contains(Entity entity) { return entity.position().distanceToSqr(center) <= radius * radius; }
    }

    private record Corridor(LivingEntity owner, Vec3 first, Vec3 second, long until, Map<UUID, Long> passed) {}

    // ---------------------------------------------------------------------------------------------- entree

    /** Lance une technique, et prend la forme qu'elle demande ; faux, sans rien changer, si elle est refusee. */
    public static boolean begin(LivingEntity caster, Technique technique, LivingEntity target, Vec3 aim, float damage, float charge) {
        if (technique == Technique.FOUR_DEVILS || !(caster.level() instanceof ServerLevel level) || !caster.isAlive()
                || TimeStop.isFrozen(caster) || busy(caster)) return false;
        var casts = ACTIVE.computeIfAbsent(level, unused -> new HashMap<>());
        if (casts.size() >= MAX_CASTS) return false;
        if (technique == Technique.MONUMENT && target == null) return false;
        Form form = technique.form();
        if (form != null && !Forms.is(caster, form)) {
            // Les quatre demons portent deja chacun des autres : leur capacite part sans changer de corps.
            if (Forms.is(caster, NachtForms.FOUR)) {
                if (!Forms.unlocked(caster, form)) return false;
            } else if (!Forms.enter(caster, form)) return false;
        }
        casts.put(caster.getUUID(), new Cast(technique, target, aim, damage, charge));
        BCNetwork.sendNear(caster, ShadowFxPacket.clip(caster.getId(), Clip.values()[technique.ordinal()], clipTicks(technique)));
        SpellUtil.sound(level, caster.position(), castSound(technique), 1.2f, castPitch(technique));
        return true;
    }

    /** Vrai tant que son geste, l'ultime ou une entrave l'empeche d'agir. */
    public static boolean busy(LivingEntity entity) { return committed(entity) || held(entity); }

    /** Vrai pendant un sort de Nacht ou son ultime. */
    public static boolean committed(LivingEntity caster) {
        return FourDevils.active(caster) || castOf(caster) != null;
    }

    /** Technique en cours, ou null. */
    public static Technique active(LivingEntity caster) {
        Cast cast = castOf(caster);
        return cast == null ? null : cast.technique;
    }

    /** L'ombre tient cet etre : ni deplacement, ni attaque, ni sort. */
    public static boolean held(LivingEntity entity) {
        Held held = HELD.get(entity);
        return held != null && entity.level().getGameTime() < held.until;
    }

    /** Sous l'ombre : personne ne le voit ni ne l'atteint. */
    public static boolean hidden(LivingEntity entity) {
        Held held = HELD.get(entity);
        if (held != null && held.hidden && entity.level().getGameTime() < held.until) return true;
        Cast cast = castOf(entity);
        return cast != null && cast.technique == Technique.DIVE && cast.age >= DIVE_UNDER && cast.age <= DIVE_RISE;
    }

    /** Un terrain de chasse de ce lanceur est-il ouvert ? */
    public static boolean hunting(LivingEntity caster) { return field(caster) != null; }

    /** Prochain coup de l'embuscade encore arme ? */
    public static boolean ambushing(LivingEntity caster) {
        Long until = AMBUSH.get(caster);
        return until != null && caster.level().getGameTime() <= until;
    }

    /** Portes ouvertes par ce lanceur, deux points, ou null. */
    public static Vec3[] doors(LivingEntity caster) {
        for (Corridor corridor : CORRIDORS.getOrDefault(caster.level(), List.of())) {
            if (corridor.owner == caster) return new Vec3[]{corridor.first, corridor.second};
        }
        return null;
    }

    private static Cast castOf(LivingEntity caster) {
        if (ACTIVE.isEmpty()) return null;
        return ACTIVE.getOrDefault(caster.level(), Map.of()).get(caster.getUUID());
    }

    private static Field field(LivingEntity caster) {
        for (Field field : FIELDS.getOrDefault(caster.level(), List.of())) if (field.owner == caster) return field;
        return null;
    }

    public static void cancel(LivingEntity caster) {
        var casts = ACTIVE.get(caster.level());
        if (casts != null) stop(casts, caster, casts.get(caster.getUUID()));
    }

    /** Tout ce que ce lanceur a ouvert se referme (changement de magie, mort). */
    static void clear(LivingEntity caster) {
        cancel(caster);
        AMBUSH.remove(caster);
        var fields = FIELDS.get(caster.level());
        if (fields != null) fields.removeIf(field -> field.owner == caster);
        var corridors = CORRIDORS.get(caster.level());
        if (corridors != null) corridors.removeIf(corridor -> corridor.owner == caster);
        fx(caster, Shape.CLEAR, caster.position(), caster.position(), 0, 0, -1);
    }

    private static void stop(Map<UUID, Cast> casts, LivingEntity caster, Cast cast) {
        if (cast == null || !casts.remove(caster.getUUID(), cast)) return;
        abandon(cast);
        if (cast.technique == Technique.MONUMENT || cast.technique == Technique.GARDEN) {
            fx(caster, Shape.CLEAR, caster.position(), caster.position(), 0, 0, 0);
        }
    }

    /** Les etres que ce sort tenait sont rendus sur place. */
    private static void abandon(Cast cast) {
        for (LivingEntity victim : cast.victims) release(victim);
        cast.victims.clear();
    }

    // ------------------------------------------------------------------------------------------- etres tenus

    /**
     * Tient un etre sur place. La duree suit l'ecart de rang ({@link RpgStats#controlTicks}) ; 0 s'il vient d'etre
     * libere d'une autre entrave.
     */
    static int hold(LivingEntity caster, LivingEntity target, int ticks, boolean hidden, LivingEntity keeper) {
        long now = target.level().getGameTime();
        if (held(target) && HELD.get(target).keeper != null || RESTED.getOrDefault(target, 0L) > now) return 0;
        int real = RpgStats.controlTicks(caster, target, ticks);
        HELD.put(target, new Held(now + real, target.position(), hidden, keeper));
        root(target, real);
        return real;
    }

    private static void root(LivingEntity target, int ticks) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 9, false, false, true));
        target.addEffect(new MobEffectInstance(MobEffects.JUMP, ticks, -10, false, false, false));
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        if (target instanceof Mob mob) mob.getNavigation().stop();
    }

    static void release(LivingEntity target) {
        Held held = HELD.remove(target);
        if (held == null) return;
        long now = target.level().getGameTime();
        RESTED.put(target, now + HOLD_REST);
        calm(target, MobEffects.MOVEMENT_SLOWDOWN);
        calm(target, MobEffects.JUMP);
        if (held.hidden) target.removeEffect(MobEffects.INVISIBILITY);
        if (held.keeper != null) target.removeEffect(MobEffects.BLINDNESS);
        target.fallDistance = 0;
    }

    /** Retire l'effet s'il est bien celui de l'entrave. */
    private static void calm(LivingEntity target, MobEffect effect) {
        var current = target.getEffect(effect);
        if (current != null && (current.getAmplifier() == 9 || current.getAmplifier() == -10)) target.removeEffect(effect);
    }

    private static void holdAll(ServerLevel level) {
        if (HELD.isEmpty()) return;
        long now = level.getGameTime();
        for (var entry : List.copyOf(HELD.entrySet())) {
            LivingEntity target = entry.getKey();
            Held held = entry.getValue();
            if (target.level() != level) continue;
            if (!target.isAlive() || now >= held.until) {
                release(target);
                continue;
            }
            target.setDeltaMovement(Vec3.ZERO);
            target.fallDistance = 0;
            if (target instanceof Mob mob) mob.getNavigation().stop();
            if (target.position().distanceToSqr(held.anchor) > (target instanceof Player ? 1 : .04)) {
                place(target, held.anchor, target.getYRot());
            }
        }
    }

    // ------------------------------------------------------------------------------------------- evenements

    @SubscribeEvent
    public static void attack(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        Held held = HELD.get(victim);
        boolean sealed = held != null && held.keeper != null && held(victim) && event.getSource().getEntity() != held.keeper;
        if (sealed || hidden(victim)) event.setCanceled(true);
    }

    /** Embuscade de la Plongee et terrain de chasse : les coups du lanceur y portent plus fort. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker.level().isClientSide
                || attacker == event.getEntity()) return;
        if (ambushing(attacker)) {
            AMBUSH.remove(attacker);
            attacker.removeEffect(MobEffects.INVISIBILITY);
            event.setAmount(event.getAmount() * AMBUSH_POWER);
            Vec3 at = event.getEntity().getBoundingBox().getCenter();
            fx(attacker, Shape.BURST, at, at, 1.4f, 10, -1);
        }
        Field field = field(attacker);
        if (field != null && field.contains(attacker) && field.contains(event.getEntity())) {
            event.setAmount(event.getAmount() * PRISON_POWER);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void interrupt(LivingDamageEvent event) {
        LivingEntity caster = event.getEntity();
        if (!(caster.level() instanceof ServerLevel level) || event.getAmount() <= 0) return;
        if (caster instanceof ServerPlayer player) {
            ManaCapability.get(player).ifPresent(data -> {
                var spell = data.selectedSpell();
                if (data.isCharging() && spell != null && spell.interruptibleCharge()
                        && data.attributeId().equals(ShadowMagic.ID)) data.cancelCharge();
            });
        }
        var casts = ACTIVE.get(level);
        Cast cast = casts == null ? null : casts.get(caster.getUUID());
        if (cast == null) return;
        int safe = switch (cast.technique) {
            case BIND -> BIND_HIT;
            case GARDEN -> GARDEN_GRAB;
            case MONUMENT -> TOMB_CLOSE;
            default -> 0;
        };
        if (cast.age < safe) stop(casts, caster, cast);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ACTIVE.remove(level);
        FIELDS.remove(level);
        CORRIDORS.remove(level);
        HELD.keySet().removeIf(entity -> entity.level() == level);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        holdAll(level);
        fields(level);
        corridors(level);
        var casts = ACTIVE.get(level);
        if (casts == null) return;
        for (var entry : List.copyOf(casts.entrySet())) {
            UUID id = entry.getKey();
            Cast cast = entry.getValue();
            if (casts.get(id) != cast) continue;
            if (!(level.getEntity(id) instanceof LivingEntity caster)) {
                casts.remove(id, cast);
                abandon(cast);
            } else if (!caster.isAlive() || TimeStop.isFrozen(caster) || !advance(level, caster, cast)) {
                stop(casts, caster, cast);
            }
        }
        if (casts.isEmpty()) ACTIVE.remove(level);
    }

    private static boolean advance(ServerLevel level, LivingEntity caster, Cast cast) {
        int tick = cast.age++;
        return switch (cast.technique) {
            case DIVE -> dive(level, caster, cast, tick);
            case BIND -> bind(level, caster, cast, tick);
            case CORRIDOR -> corridor(level, caster, cast, tick);
            case GARDEN -> garden(level, caster, cast, tick);
            case PRISON -> prison(level, caster, tick);
            case CANIS -> pack(level, caster, cast, tick);
            case EQUUS -> rush(level, caster, cast, tick);
            case FELIS -> claws(level, caster, cast, tick);
            case GALLUS -> cry(level, caster, cast, tick);
            case MONUMENT -> monument(level, caster, cast, tick);
            case FOUR_DEVILS -> false;
        };
    }

    // ------------------------------------------------------------------------------------------- techniques

    /** Plongee : il s'enfonce dans son ombre et ressort dans le dos de sa cible, ou au point vise. */
    private static boolean dive(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) fx(caster, Shape.POOL, caster.position(), caster.position(), 1.6f, 16, -1);
        if (tick == DIVE_UNDER) {
            caster.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, DIVE_VEIL, 0, false, false, true));
        }
        if (tick != DIVE_RISE) return tick < DIVE_END;
        Vec3 from = caster.position();
        LivingEntity target = cast.target != null && cast.target.isAlive() && cast.target.level() == level ? cast.target : null;
        Vec3 spot = target == null ? spot(level, caster, ground(level, cast.aim)) : around(level, caster, target, 180);
        if (spot == null) return true;
        Vec3 look = (target == null ? caster.getLookAngle() : target.position().subtract(spot)).multiply(1, 0, 1);
        place(caster, spot, yaw(look));
        AMBUSH.put(caster, level.getGameTime() + AMBUSH_TICKS);
        fx(caster, Shape.TRAIL, from, spot, 1, 14, -1);
        fx(caster, Shape.POOL, spot, spot, 1.6f, 18, -1);
        SpellUtil.sound(level, spot, SoundEvents.ENDERMAN_TELEPORT, .6f, .6f);
        return true;
    }

    /** Entrave : une flaque court jusqu'au point vise, s'ouvre et ligote ceux qui s'y tiennent. */
    private static boolean bind(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == BIND_HIT) {
            Vec3 aim = cast.target != null && cast.target.isAlive() ? cast.target.position() : cast.aim;
            cast.center = ground(level, aim);
            boolean zone = ManaZone.carries(caster, cast.technique.id);
            Vec3 origin = zone ? ManaZone.origin(caster, cast.technique.id, caster.position(), cast.center, 0) : caster.position();
            int travel = zone ? 0 : (int) Math.ceil(origin.distanceTo(cast.center) / CREEP_SPEED);
            cast.arrival = tick + travel;
            if (travel > 0) fx(caster, Shape.CREEP, caster.position(), cast.center, 1.1f, travel, -1);
        }
        if (tick == cast.arrival) {
            double radius = BIND_MIN + (BIND_MAX - BIND_MIN) * cast.charge;
            fx(caster, Shape.POOL, cast.center, cast.center, (float) radius, BIND_HOLD, -1);
            SpellUtil.sound(level, cast.center, SoundEvents.SCULK_CATALYST_BLOOM, 1.4f, .6f);
            for (LivingEntity target : standing(level, caster, cast.center, radius)) {
                if (!strike(caster, target, cast.damage, cast.technique)) continue;
                int ticks = hold(caster, target, BIND_HOLD, false, null);
                if (ticks > 0) fx(caster, Shape.HAND, target.position(), target.position(), target.getBbHeight(), ticks, target.getId());
            }
        }
        return tick < Math.max(BIND_END, cast.arrival);
    }

    private static boolean corridor(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick != DOORS_OPEN) return tick < DOORS_END;
        Vec3 flat = flatLook(caster);
        Vec3 near = spot(level, caster, ground(level, caster.position().add(flat.scale(2.4)).add(0, .5, 0)));
        if (near == null) near = caster.position();
        // Un PNJ ouvre la seconde porte dans le dos de sa cible ; un joueur, devant le point qu'il vise.
        Vec3 far;
        if (cast.target != null && cast.target.isAlive()) far = around(level, caster, cast.target, 150);
        else {
            Vec3 back = caster.position().subtract(cast.aim).multiply(1, 0, 1);
            back = back.lengthSqr() < 1e-4 ? Vec3.ZERO : back.normalize().scale(.8);
            far = spot(level, caster, ground(level, cast.aim.add(back).add(0, .5, 0)));
        }
        if (far == null || far.distanceToSqr(near) < 9) {
            if (caster instanceof ServerPlayer player) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.blackclover.corridor_blocked"), true);
            }
            return true;
        }
        var corridors = CORRIDORS.computeIfAbsent(level, unused -> new ArrayList<>());
        corridors.removeIf(corridor -> corridor.owner == caster);
        Corridor corridor = new Corridor(caster, near, far, level.getGameTime() + DOORS_TICKS, new HashMap<>());
        corridors.add(corridor);
        fx(caster, Shape.DOORS, near, far, 1.2f, DOORS_TICKS, -1);
        SpellUtil.sound(level, near, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.2f, .6f);
        SpellUtil.sound(level, far, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.2f, .6f);
        if (caster instanceof RpgNpcEntity) pass(level, corridor, caster, far);
        return true;
    }

    private static void corridors(ServerLevel level) {
        var corridors = CORRIDORS.get(level);
        if (corridors == null) return;
        long now = level.getGameTime();
        corridors.removeIf(corridor -> now >= corridor.until || !corridor.owner.isAlive() || corridor.owner.level() != level);
        for (Corridor corridor : corridors) {
            for (int side = 0; side < 2; side++) {
                Vec3 door = side == 0 ? corridor.first : corridor.second, exit = side == 0 ? corridor.second : corridor.first;
                for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                        new AABB(door, door.add(0, 2, 0)).inflate(DOOR_REACH, 0, DOOR_REACH), e -> passes(corridor.owner, e))) {
                    if (corridor.passed.getOrDefault(entity.getUUID(), 0L) > now || busy(entity)) continue;
                    pass(level, corridor, entity, exit);
                }
            }
        }
        if (corridors.isEmpty()) CORRIDORS.remove(level);
    }

    /** Lui et les siens : joueurs, mages et betes familieres qu'il ne peut pas blesser. */
    private static boolean passes(LivingEntity owner, LivingEntity entity) {
        return entity == owner || (entity instanceof Player || entity instanceof RpgNpcEntity || entity instanceof OwnableEntity)
                && !entity.isSpectator() && !canHit(owner, entity);
    }

    private static void pass(ServerLevel level, Corridor corridor, LivingEntity entity, Vec3 exit) {
        corridor.passed.put(entity.getUUID(), level.getGameTime() + DOOR_PAUSE);
        place(entity, exit, entity.getYRot());
        SpellUtil.sound(level, exit, SoundEvents.ENDERMAN_TELEPORT, .5f, .6f);
    }

    /** Invitation : l'ombre couvre le sol, saisit, entraine dessous et recrache en l'air plus loin. */
    private static boolean garden(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == GARDEN_GRAB) {
            boolean zone = ManaZone.carries(caster, cast.technique.id);
            cast.center = zone ? ground(level, ManaZone.origin(caster, cast.technique.id, caster.position(), cast.aim, 0))
                    : caster.position();
            fx(caster, Shape.POOL, cast.center, cast.center, (float) GARDEN_RADIUS, GARDEN_RELEASE - GARDEN_GRAB + 6, -1);
            SpellUtil.sound(level, cast.center, SoundEvents.SCULK_CATALYST_BLOOM, 1.8f, .5f);
            List<LivingEntity> caught = standing(level, caster, cast.center, GARDEN_RADIUS);
            caught.sort(Comparator.comparingDouble(e -> e.distanceToSqr(caster)));
            for (LivingEntity target : caught) {
                if (cast.victims.size() >= GARDEN_VICTIMS) break;
                if (!strike(caster, target, cast.damage / 3, cast.technique)) continue;
                int ticks = hold(caster, target, GARDEN_RELEASE - GARDEN_GRAB + 1, false, null);
                if (ticks <= 0) continue;
                cast.victims.add(target);
                fx(caster, Shape.HAND, target.position(), target.position(), target.getBbHeight(),
                        Math.min(ticks, GARDEN_UNDER - GARDEN_GRAB), target.getId());
            }
        }
        if (tick == GARDEN_UNDER) {
            // Un etre plus fort que lui s'est deja degage : l'ombre ne l'emporte pas.
            cast.victims.removeIf(victim -> !victim.isAlive() || !held(victim));
            for (LivingEntity victim : cast.victims) {
                Held held = HELD.get(victim);
                HELD.put(victim, new Held(held.until, held.anchor, true, null));
                victim.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, GARDEN_RELEASE - GARDEN_UNDER + 2, 0, false, false, false));
                fx(caster, Shape.BURST, victim.position(), victim.position(), 1.2f, 12, -1);
            }
        }
        if (tick == GARDEN_RELEASE && !cast.victims.isEmpty()) {
            Vec3 heading = flatLook(caster);
            Vec3 side = new Vec3(-heading.z, 0, heading.x);
            int index = 0;
            for (LivingEntity victim : List.copyOf(cast.victims)) {
                if (!victim.isAlive() || !held(victim)) continue;
                double offset = (index++ - (cast.victims.size() - 1) / 2.0) * 2;
                Vec3 spot = air(level, victim, cast.center, heading.scale(GARDEN_THROW).add(side.scale(offset)));
                release(victim);
                place(victim, spot, victim.getYRot());
                strike(caster, victim, cast.damage * 2 / 3, cast.technique);
                victim.setDeltaMovement(heading.scale(.35).add(0, -.5, 0));
                victim.hurtMarked = true;
                fx(caster, Shape.POOL, ground(level, spot), spot, 2.2f, 20, -1);
                fx(caster, Shape.BURST, spot, spot, 2, 14, -1);
            }
            cast.victims.clear();
            SpellUtil.sound(level, caster.position(), SoundEvents.WARDEN_SONIC_BOOM, .7f, .7f);
            SpellUtil.screenFx(level, cast.center, 28, .6f, 10, 0, 2, ShadowMagic.COLOR);
        }
        return tick < GARDEN_END;
    }

    /** Terrain de chasse : obscurite fixe, ou qui le suit si sa Zone de mana est ouverte. */
    private static boolean prison(ServerLevel level, LivingEntity caster, int tick) {
        if (tick != PRISON_OPEN) return tick < PRISON_END;
        boolean zone = ManaZone.active(caster);
        double radius = zone ? PRISON_ZONE_RADIUS : PRISON_RADIUS;
        int ticks = zone ? PRISON_ZONE_TICKS : PRISON_TICKS;
        var fields = FIELDS.computeIfAbsent(level, unused -> new ArrayList<>());
        fields.removeIf(field -> field.owner == caster);
        fields.add(new Field(caster, caster.position(), radius, level.getGameTime() + ticks, zone));
        fx(caster, Shape.DARKNESS, caster.position(), caster.position(), (float) radius, ticks, zone ? caster.getId() : -1);
        SpellUtil.sound(level, caster.position(), SoundEvents.WARDEN_AMBIENT, 1.6f, .6f);
        return true;
    }

    private static void fields(ServerLevel level) {
        var fields = FIELDS.get(level);
        if (fields == null) return;
        long now = level.getGameTime();
        for (Iterator<Field> it = fields.iterator(); it.hasNext();) {
            Field field = it.next();
            if (now >= field.until || !field.owner.isAlive() || field.owner.level() != level) {
                it.remove();
                continue;
            }
            if (field.follows) field.center = field.owner.position();
            if ((field.until - now) % 10 != 0) continue;
            if (field.contains(field.owner)) {
                field.owner.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 14, 0, false, false, true));
            }
            for (LivingEntity target : within(level, field.owner, field.center, field.radius)) {
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false, true));
                // Une creature aveugle perd sa proie des qu'elle n'est plus a portee de bras.
                if (target instanceof Mob mob && mob.getTarget() == field.owner && mob.distanceTo(field.owner) > 4) mob.setTarget(null);
            }
        }
        if (fields.isEmpty()) FIELDS.remove(level);
    }

    /** Canis : trois clones a tete de chien se levent de son ombre et chassent sa cible. */
    private static boolean pack(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick != PACK_CALL) return tick < PACK_END;
        for (ShadowCloneEntity clone : level.getEntitiesOfClass(ShadowCloneEntity.class, caster.getBoundingBox().inflate(64),
                clone -> clone.getOwner() == caster)) clone.sink();
        Vec3 look = flatLook(caster);
        for (int i = 0; i < PACK_SIZE; i++) {
            Vec3 side = look.yRot((float) Math.toRadians(-60 + 60 * i)).scale(2.4);
            Vec3 at = spot(level, caster, ground(level, caster.position().add(side).add(0, .5, 0)));
            if (at == null) at = caster.position();
            ShadowCloneEntity clone = ShadowCloneEntity.create(level, caster, cast.target, cast.damage, PACK_TICKS);
            clone.moveTo(at.x, at.y, at.z, yaw(look), 0);
            clone.setYHeadRot(yaw(look));
            level.addFreshEntity(clone);
            fx(caster, Shape.POOL, at, at, 1.2f, 24, -1);
        }
        return true;
    }

    /** Equus : une ruee de boucliers, chaque etre sur son chemin n'est percute qu'une fois. */
    private static boolean rush(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick < RUSH_START) return true;
        if (cast.center == null) {
            Vec3 toward = cast.target == null ? flatLook(caster) : cast.target.position().subtract(caster.position()).multiply(1, 0, 1);
            cast.center = toward.lengthSqr() < 1e-4 ? flatLook(caster) : toward.normalize();
        }
        if (tick <= RUSH_STOP) {
            caster.setDeltaMovement(cast.center.x * RUSH_SPEED, Math.min(caster.getDeltaMovement().y, 0), cast.center.z * RUSH_SPEED);
            caster.hurtMarked = true;
            caster.fallDistance = 0;
            if (tick % 3 == 0) {
                fx(caster, Shape.TRAIL, caster.position().subtract(cast.center.scale(2.5)), caster.position(), 1.4f, 10, -1);
            }
            Vec3 front = caster.getBoundingBox().getCenter().add(cast.center.scale(1));
            for (LivingEntity target : within(level, caster, front, RUSH_REACH + .8)) {
                if (!cast.struck.add(target.getUUID())) continue;
                if (!strike(caster, target, cast.damage, cast.technique)) continue;
                target.setDeltaMovement(cast.center.scale(1.5).add(0, .45, 0));
                target.hurtMarked = true;
                fx(caster, Shape.BURST, front, front, 2, 12, -1);
                SpellUtil.sound(level, front, SoundEvents.SHIELD_BLOCK, 1.4f, .6f);
                SpellUtil.screenFx(level, front, 14, .5f, 8, 0, 2, ShadowMagic.COLOR);
            }
        }
        if (tick == RUSH_STOP) {
            caster.setDeltaMovement(cast.center.scale(.2));
            caster.hurtMarked = true;
        }
        return tick < RUSH_END;
    }

    /** Felis : cinq coups de griffes, d'ombre en ombre, sur le plus proche des etres les moins frappes. */
    private static boolean claws(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        int claw = (tick - CLAW_START) / CLAW_GAP;
        if (tick < CLAW_START || (tick - CLAW_START) % CLAW_GAP != 0 || claw >= CLAWS) return tick < CLAW_END;
        List<LivingEntity> near = within(level, caster, caster.getBoundingBox().getCenter(), CLAW_RANGE);
        near.removeIf(target -> !caster.hasLineOfSight(target));
        // Chacun son tour : quand tous ont pris un coup, la ronde recommence.
        if (near.stream().allMatch(target -> cast.struck.contains(target.getUUID()))) cast.struck.clear();
        LivingEntity target = near.stream().filter(e -> !cast.struck.contains(e.getUUID()))
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(caster))).orElse(null);
        Vec3 look = flatLook(caster);
        if (target == null) {
            Vec3 chest = caster.getBoundingBox().getCenter();
            fx(caster, Shape.CLAW, chest.add(look.scale(.6)), chest.add(look.scale(2.4)), claw % 2 == 0 ? 1 : -1, 8, -1);
            return true;
        }
        cast.struck.add(target.getUUID());
        Vec3 from = caster.position();
        // Il reparait d'un cote puis de l'autre, la cible toujours devant ses yeux : un joueur garde sa visee.
        Vec3 spot = around(level, caster, target, look, claw % 2 == 0 ? 35 : -35);
        if (spot != null) {
            place(caster, spot, caster instanceof Player ? caster.getYRot() : yaw(target.position().subtract(spot)));
            fx(caster, Shape.TRAIL, from, spot, .8f, 8, -1);
        }
        Vec3 chest = target.getBoundingBox().getCenter();
        Vec3 toward = chest.subtract(caster.getBoundingBox().getCenter()).normalize();
        fx(caster, Shape.CLAW, chest.subtract(toward.scale(.9)), chest.add(toward.scale(.9)), claw % 2 == 0 ? 1 : -1, 8, target.getId());
        target.invulnerableTime = 0;
        strike(caster, target, cast.damage, cast.technique);
        SpellUtil.sound(level, chest, SoundEvents.PLAYER_ATTACK_SWEEP, .9f, 1.5f);
        return true;
    }

    /** Gallus : la carapace de coq crie, tout ce qui est autour se fige. */
    private static boolean cry(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) fx(caster, Shape.ROOSTER, caster.position(), flatLook(caster), (float) CRY_RADIUS, 32, caster.getId());
        if (tick == CRY) {
            SpellUtil.sound(level, caster.position(), SoundEvents.WARDEN_ROAR, 2f, 1.7f);
            SpellUtil.sound(level, caster.position(), SoundEvents.PARROT_IMITATE_RAVAGER, 2f, 1.3f);
            SpellUtil.screenFx(level, caster.position(), 24, .8f, 14, 0, 0, ShadowMagic.COLOR);
            for (LivingEntity target : within(level, caster, caster.getBoundingBox().getCenter(), CRY_RADIUS)) {
                if (strike(caster, target, cast.damage, cast.technique)) hold(caster, target, CRY_HOLD, false, null);
            }
        }
        return tick < CRY_END;
    }

    /**
     * Monument : le tombeau se referme sur lui et sa cible. Personne d'autre ne les atteint. Un etre plus fort brise
     * le sceau avant l'heure ; les degats suivent alors la part du temps passee dedans.
     */
    private static boolean monument(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        LivingEntity target = cast.target;
        if (!target.isAlive() || target.level() != level) return false;
        if (tick == TOMB_CLOSE) {
            if (target.distanceTo(caster) > cast.technique.use.maxRange() * SpellUtil.rangeFactor(caster) + 4) return false;
            RESTED.remove(target);
            Vec3 spot = around(level, caster, target, flatLook(caster), 0);
            if (spot != null) place(caster, spot, yaw(target.position().subtract(spot)));
            cast.arrival = hold(caster, target, TOMB_SEAL - TOMB_CLOSE, false, caster);
            if (cast.arrival <= 0) return false;
            root(caster, cast.arrival);
            HELD.put(caster, new Held(level.getGameTime() + cast.arrival, caster.position(), false, target));
            cast.victims.add(target);
            cast.victims.add(caster);
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, cast.arrival + 10, 0, false, false, true));
            Vec3 middle = caster.position().add(target.position()).scale(.5);
            fx(caster, Shape.TOMB, middle, middle.add(flatLook(caster)), 1, cast.arrival, target.getId());
            SpellUtil.sound(level, middle, SoundEvents.BEACON_DEACTIVATE, 2f, .5f);
            SpellUtil.sound(level, middle, SoundEvents.ANVIL_LAND, .8f, .5f);
        }
        if (cast.arrival > 0 && tick == TOMB_CLOSE + cast.arrival) {
            float share = cast.arrival / (float) (TOMB_SEAL - TOMB_CLOSE);
            abandon(cast);
            CombatEvasion.unavoidable(() -> strike(caster, target, cast.damage * share, cast.technique));
            Vec3 at = target.position();
            SpellUtil.sound(level, at, SoundEvents.WITHER_BREAK_BLOCK, 1.2f, .6f);
            SpellUtil.screenFx(level, at, 24, 1f, 12, 0, 3, ShadowMagic.COLOR);
            Destruction.combatPit(level, caster, BlockPos.containing(at.x, at.y - .5, at.z), 4 * destruction(), 2 * destruction(), resistance());
        }
        return tick < (cast.arrival > 0 ? TOMB_CLOSE + cast.arrival + TOMB_END - TOMB_SEAL : TOMB_END);
    }

    // ---------------------------------------------------------------------------------------------- outils

    static boolean canHit(LivingEntity caster, LivingEntity target) {
        if (caster == target || !target.isAlive() || target.isSpectator() || caster.isAlliedTo(target)) return false;
        if (caster instanceof RpgNpcEntity npc && !npc.mayFight(target)) return false;
        if (target instanceof OwnableEntity pet && caster.getUUID().equals(pet.getOwnerUUID())) return false;
        return !(caster instanceof Player player && target instanceof Player other) || player.canHarmPlayer(other);
    }

    static boolean strike(LivingEntity caster, LivingEntity target, float damage, Technique technique) {
        target.invulnerableTime = 0;
        if (caster instanceof ServerPlayer player) return SpellUtil.hurt(target, player, damage, technique.id);
        return target.hurt(caster.damageSources().indirectMagic(caster, caster), damage * SpellUtil.powerFactor(caster));
    }

    private static List<LivingEntity> within(ServerLevel level, LivingEntity caster, Vec3 center, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                entity -> canHit(caster, entity) && entity.getBoundingBox().getCenter().distanceToSqr(center) <= radius * radius);
    }

    /** Etres qui se tiennent sur une flaque : au-dessus d'elle, au plus trois blocs en l'air. */
    private static List<LivingEntity> standing(ServerLevel level, LivingEntity caster, Vec3 center, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius, 3, radius),
                entity -> canHit(caster, entity) && entity.position().subtract(center).horizontalDistanceSqr() <= radius * radius);
    }

    /** Point au sol sous la visee. */
    static Vec3 ground(ServerLevel level, Vec3 aim) {
        BlockHitResult hit = level.clip(new ClipContext(aim.add(0, .05, 0), aim.add(0, -24, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, (Entity) null));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : aim;
    }

    /** Place libre autour de la cible, a {@code degrees} de son regard : 180 est dans son dos. */
    private static Vec3 around(ServerLevel level, LivingEntity entity, LivingEntity target, double degrees) {
        return around(level, entity, target, flatLook(target), degrees - 180);
    }

    /** Place libre face a la cible quand on regarde dans l'axe {@code look}, ecartee de {@code degrees}. */
    private static Vec3 around(ServerLevel level, LivingEntity entity, LivingEntity target, Vec3 look, double degrees) {
        double distance = 1.1 + (target.getBbWidth() + entity.getBbWidth()) / 2;
        for (double turn : new double[]{0, 30, -30, 70, -70, 120, -120, 180}) {
            Vec3 offset = look.scale(-distance).yRot((float) Math.toRadians(degrees + turn));
            Vec3 spot = spot(level, entity, target.position().add(offset));
            // Jamais de l'autre cote d'une paroi : il s'y retrouvait seul, ou dans le vide.
            if (spot != null && level.clip(new ClipContext(target.getEyePosition(), spot.add(0, entity.getBbHeight() / 2, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target)).getType() == HitResult.Type.MISS) return spot;
        }
        return null;
    }

    /** Place ou ce corps tient sans collision, a un bloc pres en hauteur ; null sinon. */
    static Vec3 spot(ServerLevel level, LivingEntity entity, Vec3 at) {
        if (!level.isPositionEntityTicking(BlockPos.containing(at)) || !level.getWorldBorder().isWithinBounds(at.x, at.z)) return null;
        for (double lift : new double[]{0, .5, 1, -1, 1.5, 2}) {
            AABB box = entity.getDimensions(entity.getPose()).makeBoundingBox(at.add(0, lift, 0)).deflate(.01);
            if (level.noCollision(entity, box) && !RpgNpcEntity.wet(entity, box)) return at.add(0, lift, 0);
        }
        return null;
    }

    /** Point en l'air a {@link #GARDEN_HEIGHT} blocs au plus, sans traverser de mur ni de plafond. */
    private static Vec3 air(ServerLevel level, LivingEntity victim, Vec3 center, Vec3 offset) {
        Vec3 from = center.add(0, 1.2, 0);
        for (double share = 1; share > .1; share -= .2) {
            for (double height = GARDEN_HEIGHT; height >= 0; height -= 2) {
                Vec3 at = from.add(offset.scale(share)).add(0, height, 0);
                AABB box = victim.getDimensions(victim.getPose()).makeBoundingBox(at);
                if (level.isPositionEntityTicking(BlockPos.containing(at)) && level.noCollision(victim, box)
                        && level.clip(new ClipContext(from, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, victim)).getType()
                        == HitResult.Type.MISS) return at;
            }
        }
        return victim.position();
    }

    static void place(LivingEntity entity, Vec3 spot, float yaw) {
        entity.stopRiding();
        if (entity instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            player.connection.teleport(spot.x, spot.y, spot.z, yaw, player.getXRot());
        } else {
            entity.moveTo(spot.x, spot.y, spot.z, yaw, entity.getXRot());
            entity.setYHeadRot(yaw);
            entity.setYBodyRot(yaw);
        }
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
        entity.fallDistance = 0;
    }

    static float yaw(Vec3 look) { return (float) Math.toDegrees(Math.atan2(-look.x, look.z)); }

    static Vec3 flatLook(LivingEntity caster) {
        Vec3 look = caster.getLookAngle().multiply(1, 0, 1);
        return look.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, caster.getYRot()) : look.normalize();
    }

    static double destruction() { return BCConfig.DESTRUCTION_SCALE.get(); }

    /** Meme durete que les autres mages : l'ombre tranche ce que la gravite ecrase. */
    static double resistance() { return BCConfig.GRAVITY_BLOCK_RESISTANCE.get(); }

    private static int clipTicks(Technique technique) {
        return switch (technique) {
            case DIVE -> 20;
            case BIND, CANIS -> 22;
            case CORRIDOR -> 24;
            case GARDEN -> 60;
            case PRISON, FELIS -> 28;
            case EQUUS -> 26;
            case GALLUS -> 32;
            case MONUMENT -> 110;
            case FOUR_DEVILS -> FourDevilsTimeline.RELEASE;
        };
    }

    private static SoundEvent castSound(Technique technique) {
        return switch (technique) {
            case DIVE, CORRIDOR -> SoundEvents.ILLUSIONER_PREPARE_MIRROR;
            case BIND, GARDEN -> SoundEvents.EVOKER_PREPARE_ATTACK;
            case PRISON, MONUMENT -> SoundEvents.ILLUSIONER_PREPARE_BLINDNESS;
            case CANIS -> SoundEvents.WOLF_HOWL;
            case EQUUS -> SoundEvents.RAVAGER_ROAR;
            case FELIS -> SoundEvents.CAT_HISS;
            case GALLUS -> SoundEvents.PHANTOM_FLAP;
            case FOUR_DEVILS -> SoundEvents.WARDEN_ROAR;
        };
    }

    private static float castPitch(Technique technique) {
        return switch (technique) {
            case CANIS, EQUUS -> .7f;
            case FELIS, GALLUS -> .6f;
            default -> .8f;
        };
    }

    static void fx(LivingEntity caster, Shape shape, Vec3 start, Vec3 end, float size, int ticks, int target) {
        BCNetwork.sendNear(caster, new ShadowFxPacket(shape, caster.getId(), start, end, size, ticks, target));
    }
}
