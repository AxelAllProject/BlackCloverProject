package com.blackclover.mod.magic.dark;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.DarkCue;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.ManaZone;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.DarkEffectEntity;
import com.blackclover.mod.entity.DarkVisual.Form;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.dark.YamiMagic.Technique;
import com.blackclover.mod.magic.light.LightBeamEvent;
import com.blackclover.mod.magic.time.TimeOffense;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.mobility.GroundDash;
import com.blackclover.mod.mobility.GroundMotion;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.DarkFxPacket;
import com.blackclover.mod.network.KiSensePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Phases serveur des six sorts de tenebres. Un lancer = un {@link Cast} et un compteur de ticks ; un
 * contact « tick N » se resout pendant le tick N. Tout l'etat est transitoire : rien n'est sauvegarde.
 *
 * <p>Le lanceur est un joueur ou un PNJ (Yami, {@code YamiEntity}). Le joueur vise avec son regard ; le PNJ vise sa
 * cible, suivie tant qu'elle vit. La charge de mana, le controle d'attribut et la perception envoyee a l'ecran restent
 * propres au joueur ; les instants visuels ({@link DarkCue}) partent pour les deux, leurs effets clients ne dependant
 * que de l'identifiant d'entite.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class DarkCombat {
    public static final int DIMENSION_CHARGE = 40;
    public static final int DIMENSION_MIN_CHARGE = 20;
    public static final float MOON_POWER = 1.2f;

    private static final int MAX_CASTS = 32;
    private static final double SLASH_RANGE = 48, SLASH_SPEED = 2.8;
    /** Zone de mana : recul du croissant et de la pointe devant le point vise, et portee de visee de l'estoc. */
    private static final double SLASH_STANDOFF = 4, THRUST_STANDOFF = 2.2, ZONE_THRUST_RANGE = 20;
    private static final double THRUST_TIP = 3.2, THRUST_BLAST = 14, RUSH_STEP = 1.5;
    private static final int KI_TICKS = 80, KI_CHARGES = 2, KI_PAUSE = 10, KI_RIPOSTE_DELAY = 4, KI_SENSED = 32;
    private static final double KI_RIPOSTE_RANGE = 4.5, KI_SENSE_RANGE = 20, KI_STEP = 1.6;
    private static final int HOLE_OPEN = 8, HOLE_IMPLODE = 88;
    /** Blocs arraches par tick par le trou : une partie seulement, pour borner le travail serveur. */
    private static final int HOLE_SAMPLES_PER_TICK = 40, HOLE_MAX_DEBRIS = 140;
    private static final float HOLE_RESISTANCE = 9f;
    private static final double HOLE_RANGE = 30, HOLE_PULL = 22, HOLE_BLAST = 12;
    private static final int MOON_RISE = 16, MOON_TICKS = 160;
    private static final double MOON_RADIUS = 12, MOON_ABSORB = 4;
    private static final float MOON_DAMPEN = .65f;

    private static final Map<ServerLevel, List<Cast>> ACTIVE = new HashMap<>();
    /** Charges de l'ultime annoncees aux clients, pour annoncer aussi leur annulation. */
    private static final Map<UUID, ServerPlayer> CHARGING = new HashMap<>();

    private DarkCombat() {}

    private record Riposte(UUID target, int due) {}

    private static final class Cast {
        final UUID owner;
        final Technique technique;
        final float damage;
        final Set<UUID> hit = new HashSet<>();
        final List<DarkEffectEntity> effects = new ArrayList<>();
        final List<Riposte> ripostes = new ArrayList<>();
        /** Blocs arraches par le trou noir, en vol vers le centre. */
        final List<FallingBlockEntity> debris = new ArrayList<>();
        /** Cinematique de l'ultime, de son relachement a la liberation de Yami. */
        DimensionSlash slash;
        int age;
        int engaged;
        Vec3 direction = Vec3.ZERO;
        Vec3 origin = Vec3.ZERO;
        Vec3 end = Vec3.ZERO;
        /** Estoc dans la Zone de mana : la ou nait la pointe ; null, elle part de Yami. */
        Vec3 tip;
        boolean wall;
        boolean spent;
        boolean rushing;
        int charges = KI_CHARGES;
        long nextDodge;
        /** Monde du lancer, pour prevenir les clients quand son lanceur a disparu. */
        ServerLevel level;
        /** Cible d'un PNJ ; null pour un joueur, qui vise avec son regard. */
        final UUID target;
        /** Dernier point connu de la cible d'un PNJ (centre de sa boite). */
        Vec3 aim;

        Cast(LivingEntity owner, Technique technique, float damage, LivingEntity target) {
            this.owner = owner.getUUID();
            this.technique = technique;
            this.damage = damage;
            this.engaged = technique.engaged;
            this.target = target == null ? null : target.getUUID();
            this.aim = target == null ? null : target.getBoundingBox().getCenter();
        }

        boolean stance() { return technique == Technique.KI && charges > 0 && age < KI_TICKS; }

        boolean moon() { return technique == Technique.MOON && age > MOON_RISE && age <= MOON_RISE + MOON_TICKS; }
    }

    // ---------------------------------------------------------------- entrees

    /** Lance une technique pour un joueur, qui vise avec son regard. Faux : rien n'est depense. */
    static boolean begin(ServerPlayer caster, Technique technique, float damage) {
        return begin(caster, technique, damage, null);
    }

    /**
     * Lance une technique. Un PNJ donne sa cible : il vise ses yeux vers elle, jamais son regard. Faux : rien n'est
     * depense.
     */
    static boolean begin(LivingEntity caster, Technique technique, float damage, LivingEntity target) {
        if (!(caster.level() instanceof ServerLevel level)) return false;
        boolean player = caster instanceof ServerPlayer;
        if (!player && (target == null || target.level() != level || !target.isAlive())) return false;
        if (!caster.isAlive() || caster.isSpectator() || TimeStop.isFrozen(caster) || CombatEngine.isStunned(caster)
                || committed(caster)) return false;
        List<Cast> casts = ACTIVE.getOrDefault(level, List.of());
        if (casts.size() >= MAX_CASTS) return false;
        boolean single = technique == Technique.KI || technique == Technique.HOLE || technique == Technique.MOON;
        if (single && find(caster, cast -> cast.technique == technique && (technique != Technique.KI || cast.stance())) != null) {
            return false;
        }
        Cast cast = new Cast(caster, technique, damage, player ? null : target);
        Vec3 eyes = caster.getEyePosition();
        Vec3 look = look(level, caster, cast);
        switch (technique) {
            case SLASH -> {
                if (!loaded(level, eyes, eyes.add(look.scale(SLASH_RANGE)))) return false;
            }
            case THRUST -> {
                if (!loaded(level, eyes, eyes.add(look.scale(THRUST_BLAST + 3 * RUSH_STEP)))) return false;
            }
            case HOLE -> {
                // Le PNJ ouvre le trou sur sa cible quand elle est a portee ; le joueur, au bout de son regard.
                Vec3 reach = !player && cast.aim.distanceTo(eyes) <= HOLE_RANGE ? cast.aim : eyes.add(look.scale(HOLE_RANGE));
                if (!loaded(level, eyes, reach)) return false;
                BlockHitResult wall = clip(level, caster, eyes, reach);
                cast.origin = wall.getType() == HitResult.Type.MISS ? reach : wall.getLocation().subtract(look.scale(.6));
                if (!level.getWorldBorder().isWithinBounds(BlockPos.containing(cast.origin))) return false;
            }
            case DIMENSION -> {
                // L'ultime tranche une cible : sans etre vise, il est refuse et rien n'est depense.
                LivingEntity locked = caster instanceof ServerPlayer aiming ? DimensionSlash.lock(level, aiming)
                        : DimensionSlash.lock(level, caster, target);
                if (locked == null || !loaded(level, caster.position(), locked.position())) return false;
                cast.slash = DimensionSlash.start(level, caster, locked, damage);
            }
            default -> { }
        }
        // Un sort lance pendant un dash le coupe, meme s'il n'engage pas son lanceur.
        if (caster instanceof ServerPlayer dashing) GroundDash.yieldToStrike(dashing);
        ACTIVE.computeIfAbsent(level, unused -> new ArrayList<>()).add(cast);
        // La posture protege des l'acceptation ; sa riposte reste differee.
        if (technique == Technique.KI) cue(caster, DarkCue.KI_STANCE, Vec3.ZERO, Vec3.ZERO, KI_TICKS, KI_CHARGES);
        if (technique == Technique.DIMENSION) CHARGING.remove(caster.getUUID());
        return true;
    }

    static void startCharge(ServerPlayer caster) {
        CHARGING.put(caster.getUUID(), caster);
        cue(caster, DarkCue.DIM_CHARGE, Vec3.ZERO, Vec3.ZERO, DIMENSION_CHARGE, DIMENSION_MIN_CHARGE);
    }

    /** Le lanceur ne peut ni lancer, ni frapper, ni dasher. */
    public static boolean committed(LivingEntity caster) {
        return find(caster, cast -> cast.age <= cast.engaged) != null;
    }

    public static boolean inStance(LivingEntity caster) { return find(caster, Cast::stance) != null; }

    public static boolean holeOpen(LivingEntity caster) {
        return find(caster, cast -> cast.technique == Technique.HOLE) != null;
    }

    public static boolean moonRisen(LivingEntity caster) { return find(caster, Cast::moon) != null; }

    /** Retire tout etat du lanceur (joueur ou PNJ), sans degat, implosion ni fermeture. */
    public static void clear(LivingEntity caster) {
        boolean removed = caster instanceof ServerPlayer player && cancelCharge(player);
        for (List<Cast> casts : ACTIVE.values()) {
            for (Cast cast : List.copyOf(casts)) {
                if (!cast.owner.equals(caster.getUUID())) continue;
                casts.remove(cast);
                discard(caster, cast);
                removed = true;
            }
        }
        if (removed) cue(caster, DarkCue.CLEAR, Vec3.ZERO, Vec3.ZERO, 0, 0);
    }

    private static boolean cancelCharge(ServerPlayer player) {
        if (CHARGING.remove(player.getUUID()) == null) return false;
        ManaCapability.get(player).ifPresent(ManaData::cancelCharge);
        cue(player, DarkCue.DIM_CANCEL, Vec3.ZERO, Vec3.ZERO, 0, 0);
        return true;
    }

    private static void discard(LivingEntity caster, Cast cast) {
        for (DarkEffectEntity effect : cast.effects) effect.discard();
        swallow(cast);
        // Ultime interrompu avant son terme : les clients coupent la cinematique.
        if (cast.slash == null || cast.age >= DimensionTimeline.RELEASE) return;
        if (caster != null && caster.level() instanceof ServerLevel level) cast.slash.cancel(level, caster);
        else if (cast.level != null) cast.slash.abandon(cast.level);
    }

    private static Cast find(LivingEntity caster, Predicate<Cast> filter) {
        for (Cast cast : ACTIVE.getOrDefault(caster.level(), List.of())) {
            if (cast.owner.equals(caster.getUUID()) && filter.test(cast)) return cast;
        }
        return null;
    }

    // ---------------------------------------------------------------- tick

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        for (ServerPlayer player : List.copyOf(CHARGING.values())) {
            if (player.level() == level) tickCharge(player);
        }
        List<Cast> casts = ACTIVE.get(level);
        if (casts == null) return;
        // Un degat peut retirer un autre lancer pendant la resolution.
        for (Cast cast : List.copyOf(casts)) {
            if (!casts.contains(cast)) continue;
            if (!(level.getEntity(cast.owner) instanceof LivingEntity caster)) {
                casts.remove(cast);
                cast.level = level;
                discard(null, cast);
            } else if (!sustained(caster)) {
                clear(caster);
            } else if (!advance(level, caster, cast)) {
                casts.remove(cast);
            }
        }
        if (casts.isEmpty()) ACTIVE.remove(level, casts);
    }

    private static void tickCharge(ServerPlayer player) {
        boolean charging = ManaCapability.get(player).map(ManaData::isCharging).orElse(false);
        if (!charging || player.isRemoved() || !sustained(player)) cancelCharge(player);
    }

    /**
     * Un lanceur mort, gele ou (joueur) passe a une autre magie perd tous ses etats. L'ultime ne s'interrompt pas :
     * le gel du temps ne le coupe pas, comme les Fleches du jugement.
     */
    private static boolean sustained(LivingEntity caster) {
        return caster.isAlive() && !caster.isSpectator() && (!TimeStop.isFrozen(caster) || slashing(caster))
                && (!(caster instanceof ServerPlayer player) || SpellUtil.attributeOf(player) == MagicAttributes.DARK);
    }

    /** Yami est dans la cinematique de son ultime, entre le relachement et sa liberation. */
    public static boolean slashing(LivingEntity caster) {
        return find(caster, cast -> cast.slash != null && cast.age <= DimensionTimeline.RELEASE) != null;
    }

    /** Pendant l'ultime, qui ne peut pas etre interrompu, Yami encaisse une part reduite des degats. */
    @SubscribeEvent
    public static void steel(LivingHurtEvent event) {
        LivingEntity caster = event.getEntity();
        if (!caster.level().isClientSide && slashing(caster)) {
            event.setAmount(event.getAmount() * BCConfig.DARK_DIMENSION_DAMAGE_TAKEN.get().floatValue());
        }
    }

    private static boolean advance(ServerLevel level, LivingEntity caster, Cast cast) {
        int tick = cast.age++;
        return switch (cast.technique) {
            case SLASH -> slash(level, caster, cast, tick);
            case THRUST -> thrust(level, caster, cast, tick);
            case KI -> ki(level, caster, cast, tick);
            case HOLE -> hole(level, caster, cast, tick);
            case MOON -> moon(level, caster, cast, tick);
            case DIMENSION -> cast.slash.tick(level, caster, tick, cast.technique.id);
        };
    }

    // ---------------------------------------------------------------- taillade

    private static boolean slash(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) cue(caster, DarkCue.SLASH_WINDUP, Vec3.ZERO, Vec3.ZERO, 5, 0);
        if (tick < 5) return true;
        // Contre un mur proche, l'engagement dure plus longtemps que l'onde.
        if (cast.spent) return cast.age <= cast.engaged;
        if (tick == 5) {
            Vec3 eyes = caster.getEyePosition();
            Vec3 look = look(level, caster, cast);
            Vec3 hand = hand(caster, look);
            BlockHitResult blocked = clip(level, caster, eyes, hand);
            cast.origin = blocked.getType() == HitResult.Type.MISS ? hand : blocked.getLocation().subtract(look.scale(.1));
            Vec3 aimed = !(caster instanceof ServerPlayer player) ? aim(level, cast) : ManaZone.carries(caster, cast.technique.id)
                    ? ManaZone.aimed(player, SLASH_RANGE, living -> touchable(caster, living)) : SpellUtil.aimPoint(player, SLASH_RANGE);
            cast.origin = ManaZone.origin(caster, cast.technique.id, cast.origin, aimed, SLASH_STANDOFF);
            Vec3 aim = aimed.subtract(cast.origin);
            cast.direction = aim.lengthSqr() < .01 || aim.dot(look) <= 0 ? look : aim.normalize();
            Vec3 far = cast.origin.add(cast.direction.scale(SLASH_RANGE));
            if (!loaded(level, cast.origin, far)) return false;
            BlockHitResult block = clip(level, caster, cast.origin, far);
            cast.wall = block.getType() != HitResult.Type.MISS;
            cast.end = block.getLocation();
            double length = cast.origin.distanceTo(cast.end);
            cue(caster, DarkCue.SLASH_WAVE, cast.origin, cast.end, 0, 0);
            spawn(level, cast, Form.TRAIL, cast.origin, cast.direction, 1, (int) Math.ceil(length / SLASH_SPEED) + 3)
                    .scroll((float) SLASH_SPEED, (float) length);
        }
        double length = cast.origin.distanceTo(cast.end);
        double from = (tick - 5) * SLASH_SPEED;
        double to = Math.min(length, from + SLASH_SPEED);
        Frame frame = Frame.of(cast.direction, caster);
        for (LivingEntity target : slab(level, caster, cast.origin, frame, from, to, 1.6, .6)) {
            if (cast.hit.size() >= 4) break;
            double along = Mth.clamp(target.getBoundingBox().getCenter().subtract(cast.origin).dot(cast.direction), 0, Math.max(0, length - .05));
            if (cast.hit.contains(target.getUUID())
                    || !visible(level, caster, cast.origin.add(cast.direction.scale(along)), target)) continue;
            cast.hit.add(target.getUUID());
            if (hurt(caster, target, cast, cast.damage)) {
                push(target, cast.direction, .7);
                impact(caster, target, cast.direction, 1);
            }
        }
        if (to < length) return true;
        // Le sillage ouvre le sol au niveau des pieds, puis la lame fend le mur qui l'arrete.
        horizontalGash(level, caster, cast.origin, cast.end, cast.direction);
        if (cast.wall) {
            cue(caster, DarkCue.WALL, cast.end, cast.end.add(cast.direction), 0, 1);
            crater(level, caster, cast.end.add(cast.direction.scale(.1)), 20, 4, 8);
            SpellUtil.screenFx(level, cast.end, 14, 1.4f, 6, .12f, 2);
        }
        cast.spent = true;
        return cast.age <= cast.engaged;
    }

    // ---------------------------------------------------------------- estoc

    private static boolean thrust(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) cue(caster, DarkCue.THRUST_WINDUP, Vec3.ZERO, Vec3.ZERO, 9, 0);
        if (tick < 6) {
            stop(caster);
            if (tick == 5) {
                cast.direction = look(level, caster, cast);
                cast.origin = caster.position();
                // Zone de mana : la pointe nait devant la cible, Yami n'a plus a se ruer sur elle.
                if (ManaZone.carries(caster, cast.technique.id)) {
                    Vec3 aimed = caster instanceof ServerPlayer player
                            ? ManaZone.aimed(player, ZONE_THRUST_RANGE, living -> touchable(caster, living)) : aim(level, cast);
                    Vec3 eyes = caster.getEyePosition();
                    Vec3 tip = ManaZone.origin(caster, cast.technique.id, eyes, aimed, THRUST_STANDOFF);
                    if (tip != eyes) cast.tip = tip;
                }
                cast.rushing = cast.tip == null && !caster.isPassenger() && !caster.isInWaterOrBubble() && !caster.isInLava();
            }
            return true;
        }
        if (tick < 9) {
            if (cast.rushing) rush(level, caster, cast);
            return true;
        }
        if (tick == 9) {
            if (cast.rushing) stop(caster);
            cast.engaged = pierce(level, caster, cast) ? 10 : 17;
        }
        return cast.age <= cast.engaged;
    }

    private static void rush(ServerLevel level, LivingEntity caster, Cast cast) {
        Vec3 heading = caster.onGround() ? cast.direction.multiply(1, 0, 1) : cast.direction;
        if (heading.lengthSqr() < 1e-4) return;
        heading = heading.normalize();
        double step = Math.min(RUSH_STEP, 3 * RUSH_STEP - caster.position().subtract(cast.origin).dot(heading));
        Vec3 center = caster.getBoundingBox().getCenter();
        Frame frame = Frame.of(heading, caster);
        for (LivingEntity target : slab(level, caster, center, frame, 0, step + THRUST_TIP, .9, .9)) {
            if (!visible(level, caster, center, target)) continue;
            double gap = target.getBoundingBox().getCenter().subtract(center).dot(heading)
                    - Frame.extent(target.getBoundingBox(), heading);
            step = Math.min(step, gap - 1.6);
        }
        Vec3 allowed = step <= .02 ? Vec3.ZERO : GroundMotion.clipStep(caster, heading.scale(step), caster.onGround());
        if (allowed.lengthSqr() < 4e-4) stop(caster);
        else move(caster, caster.onGround() ? allowed.add(0, caster.getDeltaMovement().y, 0) : allowed);
    }

    private static boolean pierce(ServerLevel level, LivingEntity caster, Cast cast) {
        Vec3 from = cast.tip != null ? cast.tip : caster.getEyePosition();
        Vec3 dir = cast.direction;
        if (!loaded(level, from, from.add(dir.scale(THRUST_BLAST)))) return false;
        LivingEntity first = null;
        for (LivingEntity target : capsule(level, caster, from, clip(level, caster, from, from.add(dir.scale(THRUST_TIP))).getLocation(), .9)) {
            if (visible(level, caster, from, target)) {
                first = target;
                break;
            }
        }
        if (first == null) {
            cue(caster, DarkCue.THRUST, from, clip(level, caster, from, from.add(dir.scale(THRUST_TIP))).getLocation(), 0, 0);
            return false;
        }
        BlockHitResult wall = clip(level, caster, from, from.add(dir.scale(THRUST_BLAST)));
        Vec3 end = wall.getLocation();
        cue(caster, DarkCue.THRUST, from, end, 0, 1);
        if (hurt(caster, first, cast, cast.damage)) {
            push(first, dir, 2.2);
            impact(caster, first, dir, 1.4f);
        }
        spawn(level, cast, Form.BURST, first.getBoundingBox().getCenter(), dir, 1.4f, 8);
        int left = 4;
        for (LivingEntity target : capsule(level, caster, from, end, 1.2)) {
            if (target == first || !visible(level, caster, from, target)) continue;
            if (hurt(caster, target, cast, cast.damage * .45f)) {
                push(target, dir, 1);
                impact(caster, target, dir, 1);
            }
            if (--left == 0) break;
        }
        if (wall.getType() != HitResult.Type.MISS) {
            cue(caster, DarkCue.WALL, end, end.add(dir), 0, 1.4f);
            crater(level, caster, end.add(dir.scale(.1)), 20, 6, 10);
        } else {
            // Sous le souffle, a hauteur des pieds : a hauteur des yeux la tranchee ne toucherait pas le sol.
            double drop = caster.getEyeHeight() - .1;
            trench(level, caster, from.add(0, -drop, 0), end.add(0, -drop, 0), 4, 3, 10);
        }
        return true;
    }

    // ---------------------------------------------------------------- perception du ki

    private static boolean ki(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        for (Riposte riposte : List.copyOf(cast.ripostes)) {
            if (riposte.due() > tick) continue;
            cast.ripostes.remove(riposte);
            if (level.getEntity(riposte.target()) instanceof LivingEntity target) riposte(level, caster, cast, target);
        }
        // La perception des etres alentour s'affiche a l'ecran du joueur : rien a envoyer pour un PNJ.
        if (tick < KI_TICKS && cast.charges > 0 && tick % 10 == 0 && caster instanceof ServerPlayer player) sense(level, player);
        return cast.stance() || !cast.ripostes.isEmpty();
    }

    private static void riposte(ServerLevel level, LivingEntity caster, Cast cast, LivingEntity target) {
        if (busy(caster) || CombatEngine.isStunned(caster) || !canRiposte(level, caster, target)) return;
        Vec3 hand = hand(caster);
        Vec3 dir = target.getBoundingBox().getCenter().subtract(hand).normalize();
        cue(caster, DarkCue.KI_RIPOSTE, hand, target.getBoundingBox().getCenter(), 0, 0);
        if (hurt(caster, target, cast, cast.damage)) push(target, dir, .9);
    }

    private static boolean canRiposte(ServerLevel level, LivingEntity caster, LivingEntity target) {
        return target.level() == level && TimeOffense.canHit(caster, target)
                && caster.distanceToSqr(target) <= KI_RIPOSTE_RANGE * KI_RIPOSTE_RANGE
                && visible(level, caster, caster.getEyePosition(), target);
    }

    private static void sense(ServerLevel level, ServerPlayer caster) {
        int[] ids = level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(KI_SENSE_RANGE),
                        target -> caster.distanceToSqr(target) <= KI_SENSE_RANGE * KI_SENSE_RANGE
                                && TimeOffense.canHit(caster, target)).stream()
                .sorted(Comparator.comparingDouble(caster::distanceToSqr)).limit(KI_SENSED)
                .mapToInt(LivingEntity::getId).toArray();
        BCNetwork.sendTo(caster, new KiSensePacket(ids));
    }

    /** Esquive, joueur ou PNJ. Apres la parade parfaite (HIGHEST), qui ne consomme donc pas de charge. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttack(LivingAttackEvent event) {
        LivingEntity player = event.getEntity();
        if (!(player.level() instanceof ServerLevel level) || event.getAmount() <= 0
                || com.blackclover.mod.combat.CombatEvasion.isUnavoidable() || player.invulnerableTime > 10 || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || !(event.getSource().getEntity() instanceof LivingEntity attacker) || !attacker.isAlive()) return;
        Cast cast = find(player, Cast::stance);
        long now = level.getGameTime();
        if (cast == null || now < cast.nextDodge || !sustained(player) || CombatEngine.isStunned(player)
                || !TimeOffense.isHostileTo(player, attacker)) return;
        event.setCanceled(true);
        cast.charges--;
        cast.nextDodge = now + KI_PAUSE;
        Vec3 before = player.position();
        Vec3 after = before;
        boolean busy = busy(player);
        boolean near = !busy && canRiposte(level, player, attacker);
        if (!busy) {
            after = before.add(sidestep(player, attacker));
            cast.ripostes.add(new Riposte(attacker.getUUID(), cast.age + KI_RIPOSTE_DELAY));
        }
        cue(player, DarkCue.KI_DODGE, before, after, busy ? DarkCue.POSE_NONE : near ? DarkCue.POSE_RIPOSTE : DarkCue.POSE_DODGE, cast.charges);
    }

    private static Vec3 sidestep(LivingEntity player, LivingEntity attacker) {
        if (player.isPassenger()) return Vec3.ZERO;
        Vec3 incoming = attacker.position().subtract(player.position()).multiply(1, 0, 1);
        if (incoming.lengthSqr() < 1e-4) incoming = player.getLookAngle().multiply(1, 0, 1);
        if (incoming.lengthSqr() < 1e-4) return Vec3.ZERO;
        Vec3 side = new Vec3(incoming.z, 0, -incoming.x).normalize().scale(KI_STEP);
        Vec3 allowed = GroundMotion.clipStep(player, side, true);
        if (allowed.horizontalDistance() <= .02) allowed = GroundMotion.clipStep(player, side.scale(-1), true);
        if (allowed.horizontalDistance() <= .02) return Vec3.ZERO;
        if (player instanceof ServerPlayer) move(player, allowed.add(0, player.getDeltaMovement().y, 0));
        else {
            // Une vitesse laissee a un PNJ glisserait sur plusieurs ticks (six blocs au lieu d'un pas) : il fait le pas
            // tout de suite, puis s'arrete.
            player.move(net.minecraft.world.entity.MoverType.SELF, allowed);
            stop(player);
        }
        return allowed;
    }

    private static boolean busy(LivingEntity caster) {
        return committed(caster) || caster instanceof ServerPlayer player
                && ManaCapability.get(player).map(ManaData::isCharging).orElse(false);
    }

    // ---------------------------------------------------------------- trou noir

    private static boolean hole(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        Vec3 center = cast.origin;
        if (!level.hasChunkAt(BlockPos.containing(center))) {
            discard(caster, cast);
            return false;
        }
        if (tick == 0) cue(caster, DarkCue.HOLE_OPEN, center, center, HOLE_IMPLODE, 0);
        if (tick == 4) spawn(level, cast, Form.RIFT, center, caster.getEyePosition().subtract(center), 1.35f, 8);
        if (tick == HOLE_OPEN) spawn(level, cast, Form.SPHERE, center, new Vec3(0, 0, 1), 2.5f, 34);
        if (tick == 42) spawn(level, cast, Form.BURST, center, new Vec3(0, 0, 1), 2.5f, 8);
        if (tick >= HOLE_OPEN && tick < HOLE_IMPLODE) {
            suck(level, caster, cast, center);
            pull(level, caster, center);
        }
        if (tick < HOLE_IMPLODE) return true;
        swallow(cast);
        cue(caster, DarkCue.HOLE_IMPLODE, center, center, 0, (float) HOLE_BLAST);
        int left = 8;
        for (LivingEntity target : around(level, caster, center, HOLE_BLAST)) {
            if (hurt(caster, target, cast, cast.damage)) push(target, target.getBoundingBox().getCenter().subtract(center), 1.3);
            if (--left == 0) break;
        }
        crater(level, caster, center, 34, 10, 9);
        spawn(level, cast, Form.BURST, center, new Vec3(0, 0, 1), 4f, 12);
        SpellUtil.screenFx(level, center, 26, 2.2f, 10, .25f, 3);
        return false;
    }

    /**
     * Vortex du trou noir : arrache des blocs pris au hasard dans la sphere, les fait leviter et les tire
     * chaque tick vers le centre en spirale. Un bloc qui atteint le centre est avale.
     */
    private static void suck(ServerLevel level, LivingEntity caster, Cast cast, Vec3 center) {
        // 1. Arrachage : quelques tirages aleatoires par tick dans toute la sphere.
        for (int i = 0; i < HOLE_SAMPLES_PER_TICK && cast.debris.size() < HOLE_MAX_DEBRIS; i++) {
            double r = 2 + level.random.nextDouble() * (HOLE_PULL - 2);
            Vec3 dir = new Vec3(level.random.nextGaussian(), level.random.nextGaussian(), level.random.nextGaussian());
            if (dir.lengthSqr() < 1e-4) continue;
            BlockPos pos = BlockPos.containing(center.add(dir.normalize().scale(r)));
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !state.getFluidState().isEmpty()) continue;
            if (!Destruction.removeBlock(level, caster, pos, HOLE_RESISTANCE)) continue;
            FallingBlockEntity fall = FallingBlockEntity.fall(level, pos, state);
            fall.setNoGravity(true);
            fall.noPhysics = true; // traverse le decor : jamais de depot en route
            fall.dropItem = false;
            fall.setHurtsEntities(0f, 0);
            cast.debris.add(fall);
        }
        // 2. Spirale : traction vers le centre plus une composante tangentielle.
        for (java.util.Iterator<FallingBlockEntity> it = cast.debris.iterator(); it.hasNext();) {
            FallingBlockEntity fall = it.next();
            if (fall.isRemoved()) { it.remove(); continue; }
            Vec3 to = center.subtract(fall.position().add(0, .5, 0));
            double distance = to.length();
            if (distance < 1.4) {
                fall.discard();
                it.remove();
                continue;
            }
            Vec3 inward = to.scale(1 / distance);
            Vec3 swirl = new Vec3(-inward.z, 0, inward.x).scale(.35);
            double speed = Mth.clamp(.25 + 6 / distance, .25, 1.4);
            fall.setDeltaMovement(fall.getDeltaMovement().scale(.6).add(inward.add(swirl).normalize().scale(speed * .4)));
            fall.time = 1; // jamais de chute de secours ni de depot
            fall.hurtMarked = true;
        }
        // 3. Objets au sol : aspires et avales aussi.
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(center, center).inflate(HOLE_PULL))) {
            Vec3 to = center.subtract(item.position());
            if (to.length() < 1.4) { item.discard(); continue; }
            item.setDeltaMovement(item.getDeltaMovement().scale(.7).add(to.normalize().scale(.35)));
            item.hurtMarked = true;
        }
    }

    /** Fin du trou noir : les debris encore en vol sont avales. */
    private static void swallow(Cast cast) {
        for (FallingBlockEntity fall : cast.debris) fall.discard();
        cast.debris.clear();
    }

    private static void pull(ServerLevel level, LivingEntity caster, Vec3 center) {
        for (LivingEntity target : around(level, caster, center, HOLE_PULL)) {
            Vec3 inward = center.subtract(target.getBoundingBox().getCenter());
            if (inward.length() < .6 || TimeStop.isFrozen(target)) continue;
            inward = inward.normalize();
            double hold = 1 - Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0, 1);
            if (target.getType().is(Tags.EntityTypes.BOSSES)) hold *= .5;
            double speed = target.getDeltaMovement().dot(inward);
            double near = 1 - Mth.clamp(inward.length() / HOLE_PULL, 0, 1);
            double gain = Math.min((.1 + .12 * near) * hold, .5 * hold - speed);
            if (gain <= 0) continue;
            target.setDeltaMovement(target.getDeltaMovement().add(inward.scale(gain)));
            target.hurtMarked = true;
        }
    }

    // ---------------------------------------------------------------- lune noire

    private static boolean moon(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) cue(caster, DarkCue.MOON_WINDUP, Vec3.ZERO, Vec3.ZERO, MOON_RISE, 0);
        if (tick < MOON_RISE) return true;
        if (tick >= MOON_RISE + MOON_TICKS) return false;
        if (tick == MOON_RISE) {
            cue(caster, DarkCue.MOON_RISE, Vec3.ZERO, Vec3.ZERO, 0, 0);
            spawn(level, cast, Form.MOON, caster.position(), new Vec3(0, 0, 1), 4, MOON_TICKS).anchor(caster);
        }
        absorb(level, caster);
        return true;
    }

    private static void absorb(ServerLevel level, LivingEntity caster) {
        int left = 8;
        Vec3 center = caster.getBoundingBox().getCenter();
        for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, caster.getBoundingBox().inflate(MOON_RADIUS), Projectile::isAlive)) {
            if (left == 0) return;
            if (projectile instanceof ThrownEnderpearl || projectile instanceof FishingHook || TimeStop.isFrozen(projectile)
                    || !(projectile.getOwner() instanceof LivingEntity owner) || !owner.isAlive()
                    || !TimeOffense.isHostileTo(caster, owner)) continue;
            Vec3 at = projectile.position();
            // Plante dans un bloc : un objet a ramasser, plus une attaque.
            if (projectile.tickCount > 1 && at.distanceToSqr(projectile.xOld, projectile.yOld, projectile.zOld) < 1e-6) continue;
            // Un projectile rapide franchirait les quatre blocs entre deux ticks : son prochain pas compte aussi.
            boolean reaching = caster.getBoundingBox().inflate(.6).clip(at, at.add(projectile.getDeltaMovement())).isPresent();
            if (at.distanceToSqr(center) > MOON_RADIUS * MOON_RADIUS
                    || at.distanceToSqr(center) > MOON_ABSORB * MOON_ABSORB && !reaching) continue;
            left--;
            if (projectile instanceof ThrownTrident) {
                projectile.setDeltaMovement(0, Math.min(0, projectile.getDeltaMovement().y), 0);
                projectile.hurtMarked = true;
                continue;
            }
            cue(caster, DarkCue.MOON_ABSORB, at, at, 0, 0);
            projectile.discard();
        }
    }

    @SubscribeEvent
    public static void dampen(LivingHurtEvent event) {
        LivingEntity player = event.getEntity();
        if (!(player.level() instanceof ServerLevel)
                || !event.getSource().is(DamageTypes.MAGIC) && !event.getSource().is(DamageTypes.INDIRECT_MAGIC)
                || !(event.getSource().getEntity() instanceof LivingEntity attacker) || !moonRisen(player)
                || attacker.level() != player.level() || attacker.distanceToSqr(player) > MOON_RADIUS * MOON_RADIUS
                || !TimeOffense.isHostileTo(player, attacker)) return;
        event.setAmount(event.getAmount() * MOON_DAMPEN);
    }

    @SubscribeEvent
    public static void smother(LightBeamEvent event) {
        if (!(event.caster().level() instanceof ServerLevel level)) return;
        for (Cast cast : ACTIVE.getOrDefault(level, List.of())) {
            if (cast.moon() && level.getEntity(cast.owner) instanceof LivingEntity player
                    && TimeOffense.isHostileTo(player, event.caster())
                    && player.position().distanceToSqr(event.origin()) <= MOON_RADIUS * MOON_RADIUS) {
                event.setCanceled(true);
                return;
            }
        }
    }

    /** Un degat reel interrompt la preparation de la Lune. La charge de l'ultime suit la regle commune. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void interrupt(LivingDamageEvent event) {
        LivingEntity player = event.getEntity();
        if (!(player.level() instanceof ServerLevel level) || event.getAmount() <= 0) return;
        Cast cast = find(player, moon -> moon.technique == Technique.MOON && moon.age <= MOON_RISE);
        if (cast == null) return;
        ACTIVE.get(level).remove(cast);
        cue(player, DarkCue.MOON_FAIL, Vec3.ZERO, Vec3.ZERO, 0, 0);
    }

    // ---------------------------------------------------------------- nettoyage

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level() instanceof ServerLevel && (dead instanceof ServerPlayer || owns(dead))) clear(dead);
    }

    /** Ce lanceur a-t-il un lancer en cours ? */
    private static boolean owns(LivingEntity caster) { return find(caster, cast -> true) != null; }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ACTIVE.remove(level);
        CHARGING.values().removeIf(player -> player.level() == level);
    }

    // ---------------------------------------------------------------- outils

    /** Repere d'une coupe : direction, normale horizontale de son plan, et montee. */
    private record Frame(Vec3 forward, Vec3 side, Vec3 rise) {
        static Frame of(Vec3 forward, LivingEntity caster) {
            // Presque a la verticale, l'orientation horizontale du lanceur donne le plan.
            Vec3 flat = forward.horizontalDistance() < .05 ? Vec3.directionFromRotation(0, caster.getYRot())
                    : forward.multiply(1, 0, 1).normalize();
            Vec3 side = new Vec3(-flat.z, 0, flat.x);
            return new Frame(forward, side, side.cross(forward).normalize());
        }

        static double extent(AABB box, Vec3 axis) {
            return (Math.abs(axis.x) * box.getXsize() + Math.abs(axis.y) * box.getYsize() + Math.abs(axis.z) * box.getZsize()) / 2;
        }
    }

    /** Etres touchables dans une tranche [from, to] du repere, du plus proche au plus loin. */
    private static List<LivingEntity> slab(ServerLevel level, LivingEntity caster, Vec3 origin, Frame frame,
                                           double from, double to, double halfSide, double halfRise) {
        double reach = halfSide + halfRise;
        AABB area = new AABB(origin.add(frame.forward.scale(from)), origin.add(frame.forward.scale(to))).inflate(reach);
        List<LivingEntity> found = level.getEntitiesOfClass(LivingEntity.class, area, target -> {
            if (!touchable(caster, target)) return false;
            AABB box = target.getBoundingBox();
            Vec3 at = box.getCenter().subtract(origin);
            double along = at.dot(frame.forward);
            double depth = Frame.extent(box, frame.forward);
            return along + depth >= from && along - depth <= to
                    && Math.abs(at.dot(frame.side)) <= halfSide + Frame.extent(box, frame.side)
                    && Math.abs(at.dot(frame.rise)) <= halfRise + Frame.extent(box, frame.rise);
        });
        found.sort(Comparator.comparingDouble(target -> target.getBoundingBox().getCenter().subtract(origin).dot(frame.forward)));
        return found;
    }

    private static List<LivingEntity> capsule(ServerLevel level, LivingEntity caster, Vec3 from, Vec3 to, double radius) {
        List<LivingEntity> found = level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(radius), target -> {
            AABB box = target.getBoundingBox().inflate(radius);
            return touchable(caster, target) && (box.contains(from) || box.clip(from, to).isPresent());
        });
        found.sort(Comparator.comparingDouble(target -> target.distanceToSqr(from)));
        return found;
    }

    /** Etres touchables dans une sphere et en vue de son centre, du plus proche au plus loin. */
    private static List<LivingEntity> around(ServerLevel level, LivingEntity caster, Vec3 center, double radius) {
        List<LivingEntity> found = level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                target -> touchable(caster, target) && target.getBoundingBox().distanceToSqr(center) <= radius * radius
                        && visible(level, caster, center, target));
        found.sort(Comparator.comparingDouble(target -> target.distanceToSqr(center)));
        return found;
    }

    private static boolean touchable(LivingEntity caster, LivingEntity target) {
        return target.isAttackable() && TimeOffense.canHit(caster, target);
    }

    private static boolean hurt(LivingEntity caster, LivingEntity target, Cast cast, float damage) {
        return hurt(caster, target, damage, cast.technique.id);
    }

    /**
     * Degat magique d'un sort de tenebres. Le joueur passe par {@link SpellUtil#hurt} (facteur d'attribut et
     * journal) ; le PNJ frappe en magie indirecte, renforce sous sa Lune comme le joueur.
     */
    static boolean hurt(LivingEntity caster, LivingEntity target, float damage, String spell) {
        if (caster instanceof ServerPlayer player) return SpellUtil.hurt(target, player, damage, spell);
        float power = (moonRisen(caster) ? MOON_POWER : 1f) * SpellUtil.powerFactor(caster);
        return target.hurt(caster.damageSources().indirectMagic(caster, caster), damage * power);
    }

    private static void push(LivingEntity target, Vec3 direction, double strength) {
        target.knockback(strength, -direction.x, -direction.z);
        target.hurtMarked = true;
    }

    private static void stop(LivingEntity caster) { move(caster, new Vec3(0, caster.getDeltaMovement().y, 0)); }

    private static void move(LivingEntity caster, Vec3 motion) {
        caster.setDeltaMovement(motion);
        caster.hurtMarked = true;
    }

    private static Vec3 hand(LivingEntity caster) { return hand(caster, caster.getLookAngle()); }

    private static Vec3 hand(LivingEntity caster, Vec3 look) {
        return caster.getEyePosition().add(0, -.36, 0).add(look.scale(.44));
    }

    /**
     * Direction de visee : le regard du joueur ; pour un PNJ, de ses yeux vers sa cible (son dernier point connu si
     * elle a disparu). Le regard d'un PNJ suit sa tete, en retard d'un tick et sans tangage fiable.
     */
    private static Vec3 look(ServerLevel level, LivingEntity caster, Cast cast) {
        if (caster instanceof ServerPlayer || cast.aim == null) return caster.getLookAngle();
        Vec3 to = aim(level, cast).subtract(caster.getEyePosition());
        return to.lengthSqr() < 1e-4 ? caster.getLookAngle() : to.normalize();
    }

    /** Point vise par un PNJ : le centre de sa cible tant qu'elle vit dans ce monde, sinon le dernier connu. */
    private static Vec3 aim(ServerLevel level, Cast cast) {
        if (cast.target != null && level.getEntity(cast.target) instanceof LivingEntity target && target.isAlive()) {
            cast.aim = target.getBoundingBox().getCenter();
        }
        return cast.aim;
    }

    private static boolean loaded(ServerLevel level, Vec3 from, Vec3 to) {
        BlockPos a = BlockPos.containing(from), b = BlockPos.containing(to);
        return level.hasChunksAt(Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()));
    }

    private static BlockHitResult clip(ServerLevel level, LivingEntity caster, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
    }

    private static boolean visible(ServerLevel level, LivingEntity caster, Vec3 from, LivingEntity target) {
        Vec3 to = target.getBoundingBox().getCenter();
        return loaded(level, from, to) && clip(level, caster, from, to).getType() == HitResult.Type.MISS;
    }

    private static void crater(ServerLevel level, LivingEntity caster, Vec3 at, double radius, double depth, double resistance) {
        double scale = BCConfig.DESTRUCTION_SCALE.get();
        Destruction.crater(level, caster, BlockPos.containing(at), radius * scale, depth * scale, resistance);
    }

    /** Coupe horizontale : trois sillons paralleles au ras du sol, espaces sur la largeur de la lame. */
    private static void horizontalGash(ServerLevel level, LivingEntity caster, Vec3 from, Vec3 to, Vec3 dir) {
        Vec3 side = lateral(dir);
        for (double offset = -4; offset <= 4; offset += 4) {
            Vec3 shift = side.scale(offset).add(0, -1.1, 0);
            trench(level, caster, from.add(shift), to.add(shift), 2.5, 2, 8);
        }
    }

    /** Direction horizontale perpendiculaire a la coupe ; zero si la coupe est verticale. */
    private static Vec3 lateral(Vec3 dir) {
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        double length = side.length();
        return length < 1e-4 ? new Vec3(1, 0, 0) : side.scale(1 / length);
    }

    private static void trench(ServerLevel level, LivingEntity caster, Vec3 from, Vec3 to, double radius, double depth, double resistance) {
        double scale = BCConfig.DESTRUCTION_SCALE.get();
        Destruction.trench(level, caster, from, to, radius * scale, depth * scale, resistance);
    }

    private static DarkEffectEntity spawn(ServerLevel level, Cast cast, Form form, Vec3 at, Vec3 heading, float scale, int lifetime) {
        DarkEffectEntity effect = DarkEffectEntity.spawn(level, form, at, heading, scale, lifetime);
        cast.effects.add(effect);
        return effect;
    }

    private static void impact(LivingEntity caster, LivingEntity target, Vec3 direction, float size) {
        Vec3 at = target.getBoundingBox().getCenter();
        cue(caster, DarkCue.HIT, at, at.add(direction), 0, size);
    }

    private static void cue(LivingEntity caster, DarkCue cue, Vec3 start, Vec3 end, int ticks, float value) {
        BCNetwork.sendNear(caster, new DarkFxPacket(cue, caster.getId(), start, end, ticks, value));
    }
}
