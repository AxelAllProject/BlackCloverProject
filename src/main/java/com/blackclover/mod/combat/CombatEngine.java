package com.blackclover.mod.combat;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatAction.Reaction;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.light.LightCombat;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.mobility.GroundDash;
import com.blackclover.mod.mobility.GroundMotion;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.CombatPosePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Séquence et impacts de mêlée. Tout état d'attaque est transitoire et appartient au serveur. */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class CombatEngine {
    private static final String STYLE_KEY = "BlackCloverCombatStyle";
    private static final int CHAIN_GRACE_TICKS = 5;
    private static final UUID GUARD_SLOW = UUID.fromString("5b9e2d41-7c3a-4f8e-a1d6-0e4c8b2f7a93");
    /** Distance a laquelle l'avancee d'un coup s'arrete devant sa cible, en blocs. */
    private static final double ADVANCE_STOP_DISTANCE = 1.35;
    /** Part de la portee du coup a laquelle son avancee s'arrete devant la cible. */
    private static final double ADVANCE_STOP_REACH = .5;
    private static final Map<LivingEntity, Combo> COMBOS = new WeakHashMap<>();
    private static final Map<LivingEntity, EnumMap<CombatAction, Long>> ACTION_READY = new WeakHashMap<>();
    private static final Map<LivingEntity, Projection> PROJECTIONS = new WeakHashMap<>();
    private static final Map<LivingEntity, Telegraph> TELEGRAPHS = new WeakHashMap<>();
    /** Garde d'esquive tenue, jusqu'a ce tick ; un joueur la tient jusqu'au relachement de C. */
    private static final Map<LivingEntity, Long> GUARD_HELD = new WeakHashMap<>();
    /**
     * Instant ou la parade parfaite se rearme. La garde d'esquive se reprend vite (recharge courte, elle se tient) ;
     * sa fenetre de parade, elle, ne revient qu'apres {@link #PARRY_REARM_TICKS} si la garde precedente n'a rien
     * pare : on ne pare pas en tapotant C. Une parade reussie la rearme aussitot (serie de parades).
     */
    private static final Map<LivingEntity, Long> PARRY_ARMED_AT = new WeakHashMap<>();
    /** Ancienne recharge de la garde, avant le GUIDE_04. */
    private static final int PARRY_REARM_TICKS = 42;
    private static final Map<LivingEntity, Long> STUNS = new WeakHashMap<>();
    /** Fenetre de riposte ouverte par une parade parfaite : premier coup du pareur sur son attaquant. */
    private static final Map<LivingEntity, Counter> COUNTERS = new WeakHashMap<>();
    /** Parades parfaites enchainees : chacune elargit la fenetre de la suivante. */
    private static final Map<LivingEntity, Streak> PARRY_STREAKS = new WeakHashMap<>();
    /** Ecart entre les deux corps quand le pareur reapparait dans le dos de l'attaquant, en blocs. */
    private static final double COUNTER_GAP = .55;
    /** Distance au-dela de laquelle le lanceur d'un sort pare ne perd pas l'equilibre. */
    private static final double SPELL_PARRY_REACH = 10;
    /** Ticks de mouvement de la pose de brise-garde avant qu'elle ne soit tenue. */
    private static final int GUARD_BREAK_MOTION = 12;
    private static final ThreadLocal<Impact> ACTIVE_IMPACT = new ThreadLocal<>();

    private CombatEngine() {}

    public static void press(ServerPlayer player) {
        press(player, selectedStyle(player));
    }

    /** X : l'Assaut ; en l'air, ou quand la cible vient d'etre projetee par le joueur, le Plongeon. */
    public static void technique(ServerPlayer player) {
        request(player, plunges(player) ? CombatAction.PLUNGE : CombatAction.ASSAULT);
    }

    /** Le Plongeon remplace l'Assaut : le joueur est en l'air, ou sa cible projetee l'est encore. */
    private static boolean plunges(ServerPlayer player) {
        if (!player.onGround()) return !player.isInWaterOrBubble();
        return launchedPrey(player) != null;
    }

    /** La victime que {@code attacker} vient de projeter et qui n'est pas encore retombee, a portee de Plongeon. */
    private static LivingEntity launchedPrey(LivingEntity attacker) {
        for (LivingEntity prey : attacker.level().getEntitiesOfClass(LivingEntity.class,
                attacker.getBoundingBox().inflate(PLUNGE_RANGE, 7, PLUNGE_RANGE), prey -> prey != attacker && launchedBy(prey, attacker))) {
            if (!prey.onGround() && attacker.hasLineOfSight(prey)) return prey;
        }
        return null;
    }

    /** W : la Projection. */
    public static void projection(ServerPlayer player) {
        request(player, CombatAction.PROJECTION);
    }

    /** Une technique demandee avant la fenetre d'annulation attend son ouverture, puis coupe la sortie. */
    private static void request(ServerPlayer player, CombatAction action) {
        CombatStyle style = selectedStyle(player);
        Combo combo = COMBOS.get(player);
        long now = player.level().getGameTime();
        if (combo != null && now < combo.ends && combo.action != CombatAction.GUARD && !canCancelRecovery(player)
                && combo.matches(player, style) && canAttack(player)
                && (combo.remainingContacts() || combo.ends - now <= 4)) {
            combo.bufferedAction = action;
            return;
        }
        startAction(player, style, action);
    }

    /** C enfonce : garde d'esquive tenue jusqu'au relachement. */
    public static void guard(ServerPlayer player) {
        holdGuard(player, Long.MAX_VALUE);
    }

    /** C relache : la main revient aussitot. */
    public static void releaseGuard(LivingEntity entity) {
        if (GUARD_HELD.remove(entity) == null) return;
        slowForGuard(entity, false);
        Combo combo = COMBOS.get(entity);
        if (combo != null && combo.action == CombatAction.GUARD) clear(entity);
    }

    /** Garde d'esquive tenue par un PNJ pendant {@code ticks}. */
    public static boolean holdNpcGuard(RpgNpcEntity npc, int ticks) {
        return holdGuard(npc, npc.level().getGameTime() + Math.max(1, ticks));
    }

    private static boolean holdGuard(LivingEntity entity, long until) {
        CombatStyle style = entity instanceof ServerPlayer player ? selectedStyle(player)
                : entity instanceof RpgNpcEntity npc ? npcStyle(npc) : null;
        if (style == null) return false;
        Combo combo = COMBOS.get(entity);
        boolean guarding = combo != null && combo.action == CombatAction.GUARD;
        if (!guarding && !startAction(entity, style, CombatAction.GUARD)) return false;
        GUARD_HELD.put(entity, until);
        slowForGuard(entity, true);
        return true;
    }

    /** La garde d'esquive est-elle tenue ? On ne frappe ni ne lance de sort tant qu'on la tient. */
    public static boolean isGuardHeld(LivingEntity entity) {
        Long until = GUARD_HELD.get(entity);
        return until != null && entity.level().getGameTime() < until;
    }

    private static void slowForGuard(LivingEntity entity, boolean slow) {
        var speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(GUARD_SLOW);
        if (slow) speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(GUARD_SLOW,
                "Black Clover evade guard", BCConfig.GUARD_MOVE_SPEED.get() - 1,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    public static boolean startNpcAction(RpgNpcEntity npc, CombatAction action) {
        return startAction(npc, npcStyle(npc), action);
    }

    private static boolean startAction(LivingEntity entity, CombatStyle style, CombatAction action) {
        return startAction(entity, style, action, false);
    }

    private static boolean startAction(LivingEntity entity, CombatStyle style, CombatAction action, boolean charged) {
        if (entity.level().isClientSide || !canAttack(entity) || !wields(entity, style)
                || !action.availableIn(entity) || action != CombatAction.GUARD && isGuardHeld(entity)) return false;
        if (!charged && hasActiveStrike(entity) && !cancelsInto(entity, action)) return false;
        long now = entity.level().getGameTime();
        var ready = ACTION_READY.computeIfAbsent(entity, unused -> new EnumMap<>(CombatAction.class));
        if (!charged) {
            if (now < ready.getOrDefault(action, 0L)) return false;
            ready.put(action, now + Math.round(action.cooldown() * rankCooldown(entity)));
            int charge = telegraphTicks(entity, action);
            if (charge > 0) {
                TELEGRAPHS.put(entity, new Telegraph(action, now, now + charge));
                CombatEffects.telegraph(entity, action, 0, charge);
                return true;
            }
        }
        Combo previous = COMBOS.get(entity);
        Combo combo = previous != null && previous.matches(entity, style) && now <= previous.expires(entity)
                ? previous : new Combo(style, entity.getMainHandItem().getItem());
        combo.action = action;
        begin(entity, combo, action.slot(), now);
        if (action == CombatAction.GUARD) {
            combo.parried = now < PARRY_ARMED_AT.getOrDefault(entity, 0L);
            PARRY_ARMED_AT.put(entity, now + PARRY_REARM_TICKS);
        }
        return true;
    }

    /** Portee d'approche de l'Assaut pour ce grade, en blocs. */
    public static double assaultRange(LivingEntity entity) {
        List<? extends Double> table = BCConfig.ASSAULT_RANGE_BY_RANK.get();
        return com.blackclover.mod.rpg.RpgRank.byPower(table, rank(entity), 3);
    }

    /** Puissance du grade : 0 (Civil), 7 (Capitaine), 8 (Empereur-Mage), 9 (Demon supreme). */
    private static double rank(LivingEntity entity) {
        return com.blackclover.mod.rpg.RpgStats.rank(entity).power();
    }

    /** Part de la recharge gardee : -3 % par echelon de grade par defaut. */
    public static double rankCooldown(LivingEntity entity) {
        return Math.max(.2, 1 - rank(entity) * BCConfig.RANK_COOLDOWN.get());
    }

    /** Cadence des coups : -3 % de duree par echelon de grade par defaut. */
    /**
     * Cadence commune de tous les coups, joueurs et PNJ, par rapport aux durees de {@link CombatStyle} et de
     * {@link CombatAction} : a 1, les enchainements paraissaient lents (retour du 27 decembre 2026). Le clip suit.
     */
    public static final double PACE = 1.4;

    /** Instant reel d'un tick de la table, pour un combattant sans rang ni Tempo. */
    public static int paced(int tick) { return (int) Math.round(tick / PACE); }

    private static double rankSpeed(LivingEntity entity) {
        return 1 / Math.max(.2, 1 - rank(entity) * BCConfig.RANK_STRIKE_SPEED.get());
    }

    public static boolean isWindingUp(LivingEntity entity) {
        if (TELEGRAPHS.containsKey(entity)) return true;
        Combo combo = COMBOS.get(entity);
        return combo != null && combo.remainingContacts() && entity.level().getGameTime() < combo.impactAt;
    }

    public static boolean hasActiveStrike(LivingEntity entity) {
        if (TELEGRAPHS.containsKey(entity)) return true;
        Combo combo = COMBOS.get(entity);
        return combo != null && entity.level().getGameTime() < combo.ends;
    }

    /**
     * Une action coupe la recuperation du coup en cours une fois sa fenetre d'annulation ouverte. La garde
     * ne se quitte qu'en la relachant, par le dash ou une nouvelle garde : elle ne se change pas en attaque.
     */
    private static boolean cancelsInto(LivingEntity entity, CombatAction action) {
        if (!canCancelRecovery(entity)) return false;
        Combo combo = COMBOS.get(entity);
        return action == CombatAction.GUARD || combo.action != CombatAction.GUARD;
    }

    /** Un coup de combo en attente part des que la fenetre d'annulation s'ouvre : sortie et pose tenue coupees. */
    private static boolean chains(LivingEntity entity, Combo combo, long now) {
        return combo.action != CombatAction.GUARD && canCancelRecovery(entity)
                && now >= combo.lastContact + BCConfig.COMBAT_RECOVERY_CANCEL.get();
    }

    /** L'Assaut et la Projection des PNJ se chargent visiblement avant de partir. Le joueur garde ses timings. */
    private static int telegraphTicks(LivingEntity entity, CombatAction action) {
        if (!(entity instanceof RpgNpcEntity) || !action.telegraphed()) return 0;
        return BCConfig.COMBAT_TELEGRAPH.get();
    }

    /**
     * Fenetre d'annulation en recuperation : les contacts du coup sont resolus et le delai de la config
     * est ecoule. Les degats restent decides par le serveur ; seule la fin du coup est abandonnee.
     */
    public static boolean canCancelRecovery(LivingEntity entity) {
        if (TELEGRAPHS.containsKey(entity)) return false;
        Combo combo = COMBOS.get(entity);
        if (combo == null || combo.remainingContacts()) return false;
        long now = entity.level().getGameTime();
        return now < combo.ends && now >= combo.lastContact + BCConfig.COMBAT_RECOVERY_CANCEL.get();
    }

    public static boolean canPursueDuringRecovery(RpgNpcEntity npc) {
        Combo combo = COMBOS.get(npc);
        return combo != null && !combo.remainingContacts() && combo.action != CombatAction.GUARD
                && !combo.buffered && combo.ends - npc.level().getGameTime() <= 4 + combo.hold;
    }

    public static boolean launchedBy(LivingEntity target, LivingEntity attacker) {
        Projection projection = PROJECTIONS.get(target);
        return projection != null && target.level().getGameTime() < projection.expires
                && attacker.getUUID().equals(projection.attacker);
    }

    public static void onDashStart(ServerPlayer player, int dashTicks) {
        Combo combo = COMBOS.get(player);
        long now = player.level().getGameTime();
        if (combo == null || now > combo.expires(player)) return;
        if (now < combo.ends) {
            // Annulation en recuperation : la fin du coup est abandonnee, la chaine survit par resumeUntil.
            combo.ends = now;
            combo.buffered = false;
            combo.bufferedAction = null;
        }
        combo.resumeUntil = now + dashTicks + CHAIN_GRACE_TICKS;
        broadcast(player, new CombatPosePacket(player.getId(), combo.style, -1, 0, 0, 0, false));
    }

    public static boolean pressNpc(RpgNpcEntity npc) {
        Combo combo = COMBOS.get(npc);
        // Apres le troisieme coup, un PNJ souffle : sans cette pause, les coups de base bouclent sans fin et son IA
        // ne repasse jamais par la decision (sort, garde, Assaut).
        if (combo != null && combo.action == null && combo.step == CombatStyle.COMBO_LENGTH - 1
                && npc.level().getGameTime() < combo.ends + NPC_SEQUENCE_PAUSE_TICKS) return false;
        npc.setYRot(npc.getYHeadRot());
        press(npc, npcStyle(npc));
        return hasActiveStrike(npc);
    }

    /** Un PNJ enchaine ses trois coups de base, pas davantage : le troisieme clot la sequence. */
    public static boolean canBufferNpcStrike(RpgNpcEntity npc) {
        if (TELEGRAPHS.containsKey(npc)) return false;
        Combo combo = COMBOS.get(npc);
        return combo != null && combo.action == null && !combo.buffered && combo.step < CombatStyle.COMBO_LENGTH - 1;
    }

    public static double npcReach(RpgNpcEntity npc) {
        CombatStyle style = npcStyle(npc);
        Combo combo = COMBOS.get(npc);
        int step = combo != null && combo.action == null && combo.matches(npc, style)
                ? (combo.step + 1) % CombatStyle.COMBO_LENGTH : 0;
        return reach(style.strike(step));
    }

    private static void press(LivingEntity player, CombatStyle style) {
        if (!canAttack(player) || !wields(player, style)
                || TELEGRAPHS.containsKey(player) || isGuardHeld(player)) return;
        long now = player.level().getGameTime();
        Combo combo = COMBOS.get(player);
        if (combo == null || !combo.matches(player, style) || now > combo.expires(player)) {
            begin(player, new Combo(style, player.getMainHandItem().getItem()), 0, now);
        } else if (now < combo.ends) {
            if (chains(player, combo, now)) beginNext(player, combo, now);
            else if (combo.action != CombatAction.GUARD) combo.buffered = true;
        } else {
            beginNext(player, combo, now);
        }
    }

    /** Les coups de base s'alternent sans fin : le troisieme repart sur le premier. */
    private static void beginNext(LivingEntity entity, Combo combo, long now) {
        int step = combo.action != null ? 0 : (combo.step + 1) % CombatStyle.COMBO_LENGTH;
        combo.action = null;
        begin(entity, combo, step, now);
    }

    /** L'etourdissement d'une parade parfaite ferme les attaques et le dash, pas le deplacement. */
    public static boolean isStunned(LivingEntity entity) {
        Long until = STUNS.get(entity);
        return until != null && entity.level().getGameTime() < until;
    }

    private static boolean canAttack(LivingEntity player) {
        return player.isAlive() && !player.isSpectator() && !player.isUsingItem() && !player.isSleeping()
                && !isStunned(player) && !com.blackclover.mod.magic.gravity.DevilPresence.pinned(player)
                && !TimeStop.isFrozen(player) && !com.blackclover.mod.magic.light.LightCombat.committed(player)
                && !com.blackclover.mod.magic.dark.DarkCombat.committed(player)
                && !com.blackclover.mod.magic.shadow.ShadowCombat.busy(player)
                && (!(player instanceof Player p) || !ManaCapability.get(p).map(ManaData::isCharging).orElse(false))
                && (!(player instanceof RpgNpcEntity npc) || npc.getTarget() != null && npc.mayFight(npc.getTarget()));
    }

    private static void begin(LivingEntity player, Combo combo, int step, long now) {
        combo.lastHits.keySet().removeIf(id -> !(((ServerLevel) player.level()).getEntity(id) instanceof LivingEntity target)
                || target.invulnerableTime <= 10 || target.getLastDamageSource() != combo.lastHits.get(id));
        CombatAction action = combo.action;
        Technique strike = action == null ? combo.style.strike(step) : action.technique(combo.style);
        // Le Tempo et le grade raccourcissent le coup. La cadence est figee au depart pour que le contact reste aligne.
        double speed = PACE * BCConfig.COMBAT_SPEED.get() * CombatTempo.speed(player) * rankSpeed(player);
        combo.speed = speed;
        int contacts = action == null ? 1 : action.contactCount();
        int motion = Math.max(Math.max(3, contacts + 2), (int) Math.round(strike.ticks() / speed));
        int impact = Mth.clamp(scaledContact(strike.impactTick(), speed), 1, motion - Math.max(1, contacts));
        // La pose tenue s'ajoute au mouvement : elle ne retarde pas le contact.
        int hold = (int) Math.round(strike.hold() * BCConfig.COMBAT_HOLD.get() / speed);
        int ticks = motion + hold;
        combo.step = step;
        combo.ends = now + ticks;
        combo.hold = hold;
        combo.advance = 0;
        combo.advanced = 0;
        combo.resumeUntil = 0;
        combo.start = now;
        combo.poseAt = now;
        combo.impactAt = now + impact;
        combo.lastContact = now + impact;
        combo.ticks = ticks;
        combo.impactTick = impact;
        combo.contactIndex = 0;
        combo.buffered = false;
        combo.bufferedAction = null;
        combo.weaponWorn = false;
        combo.clashed = false;
        combo.parried = false;
        combo.decisive = false;
        combo.focus = -1;
        combo.origin = combo.planned = null;
        combo.landed = false;
        combo.lastContactTarget = -1;
        COMBOS.put(player, combo);
        boolean fromDash = player instanceof ServerPlayer serverPlayer && GroundDash.yieldToStrike(serverPlayer);
        if (action == CombatAction.ASSAULT) approach(player, combo, strike);
        if (action == CombatAction.GUARD) {
            // La garde d'esquive ne joue aucun clip : seule la teleportation se voit. Le coup en cours s'arrete.
            broadcast(player, new CombatPosePacket(player.getId(), combo.style, -1, 0, 0, 0, false));
            SpellUtil.sound((ServerLevel) player.level(), player.position(), SoundEvents.ARMOR_EQUIP_IRON, .55f, 1.35f);
            return;
        }
        pose(player, combo, false);
        if (player instanceof RpgNpcEntity npc) npc.onCombatSwing();
        CombatEffects.swing(player, combo.style, action == null ? step : action.arc());
        if (action == CombatAction.ASSAULT) {
            advance(player, combo, now);
            return;
        }
        if (action == CombatAction.PLUNGE) {
            planPlunge(player, combo, strike);
            plunge(player, combo, now);
            return;
        }
        if (fromDash || !player.onGround() || player.isPassenger() || player.isInWater()) return;
        planAdvance(player, combo, strike);
        advance(player, combo, now);
    }

    /**
     * Approche de l'Assaut selon le grade (GUIDE_04, section 4.1) : la cible visee dans un cone de 30 degres,
     * a portee d'approche, est rejointe par un bond ou un dash aux bas grades, par une teleportation face a
     * elle a partir du Grand chevalier. Sans cible, l'Assaut part droit devant sur la distance du bond.
     */
    private static void approach(LivingEntity entity, Combo combo, Technique strike) {
        double rank = rank(entity);
        List<? extends Double> table = BCConfig.ASSAULT_RANGE_BY_RANK.get();
        double range = assaultRange(entity);
        Vec3 heading = forward(entity);
        double stop = Math.max(ADVANCE_STOP_DISTANCE, reach(strike) * ADVANCE_STOP_REACH);
        LivingEntity target;
        if (entity instanceof Mob mob) {
            // Un PNJ ne fond que sur sa propre cible : jamais sur un tiers croise dans le cone.
            LivingEntity own = mob.getTarget();
            target = own != null && own.isAlive() && entity.distanceTo(own) <= range + stop
                    && mob.getSensing().hasLineOfSight(own) ? own : null;
        } else {
            List<LivingEntity> found = targets(entity, heading, range + stop, 30, 3);
            target = found.isEmpty() ? null : found.get(0);
        }
        if (target == null) {
            if (!entity.onGround()) return;
            combo.advance = table.isEmpty() ? 3 : table.get(0);
            combo.heading = heading;
            return;
        }
        combo.focus = target.getId();
        Vec3 delta = target.position().subtract(entity.position()).multiply(1, 0, 1);
        double distance = delta.horizontalDistance();
        if (distance > 1.0e-3) heading = delta.scale(1 / distance);
        face(entity, heading);
        if (distance <= stop + .3) return;
        if (rank >= BCConfig.ASSAULT_TELEPORT_RANK.get() && FlashStep.blinkFacing(entity, target, stop)) return;
        if (!entity.onGround()) return;
        combo.advance = Math.min(range, distance - stop);
        combo.heading = heading;
        // Bond des bas grades : le corps decolle un peu au depart.
        if (rank <= 1) {
            entity.setDeltaMovement(entity.getDeltaMovement().x, Math.max(.32, entity.getDeltaMovement().y),
                    entity.getDeltaMovement().z);
            entity.hurtMarked = true;
        }
    }

    /** Distance horizontale couverte par un Plongeon, et hauteur gagnee pendant la suspension. */
    public static final double PLUNGE_RANGE = 9;
    private static final double PLUNGE_HANG = 1.1, PLUNGE_ABOVE = 2.1;

    /**
     * Prepare la chute du Plongeon : cible la plus proche dans le cone large, celle du PNJ, ou la victime qu'on vient de
     * projeter. Sans cible, on tombe droit devant.
     */
    private static void planPlunge(LivingEntity entity, Combo combo, Technique technique) {
        Vec3 heading = forward(entity);
        LivingEntity target = entity instanceof Mob mob ? mob.getTarget() : launchedPrey(entity);
        if (target == null) {
            List<LivingEntity> found = targets(entity, heading, PLUNGE_RANGE, 50, 9);
            target = found.isEmpty() ? null : found.get(0);
        }
        if (target != null && target.isAlive()
                && target.position().subtract(entity.position()).horizontalDistance() <= PLUNGE_RANGE + 1) {
            combo.focus = target.getId();
        }
        combo.origin = entity.position();
        combo.heading = heading;
    }

    /**
     * Mouvement du Plongeon, tick par tick jusqu'au contact : une suspension qui gagne un peu de hauteur, puis une chute
     * acceleree sur la cible, suivie dans son deplacement. Le corps s'arrete a portee de frappe, sans la traverser.
     */
    private static void plunge(LivingEntity entity, Combo combo, long now) {
        if (combo.origin == null) return;
        entity.resetFallDistance();
        int step = (int) (now - combo.start) + 1;
        if (step > combo.impactTick) {
            combo.origin = null;
            entity.setDeltaMovement(0, Math.min(0, entity.getDeltaMovement().y), 0);
            entity.hurtMarked = true;
            return;
        }
        Vec3 landing, apex;
        if (combo.focus >= 0 && entity.level().getEntity(combo.focus) instanceof LivingEntity target && target.isAlive()) {
            Vec3 delta = target.position().subtract(combo.origin).multiply(1, 0, 1);
            if (delta.lengthSqr() > 1.0e-3) combo.heading = delta.normalize();
            double stop = Math.max(ADVANCE_STOP_DISTANCE, reach(combo.technique()) * ADVANCE_STOP_REACH);
            landing = target.position().subtract(combo.heading.scale(Math.min(stop, Math.max(.2, delta.horizontalDistance()))));
            face(entity, combo.heading);
        } else {
            landing = combo.origin.add(combo.heading.scale(3)).add(0, -8, 0);
        }
        double rise = Math.max(combo.origin.y + PLUNGE_HANG, landing.y + PLUNGE_ABOVE);
        apex = combo.origin.lerp(landing, .3);
        apex = new Vec3(apex.x, rise, apex.z);
        double t = step / (double) combo.impactTick;
        // Moitie du temps en suspension (depart vif, arret en haut), l'autre en chute de plus en plus rapide.
        double up = Math.min(1, t * 2), down = Math.max(0, t * 2 - 1);
        Vec3 wanted = combo.origin.lerp(apex, 1 - (1 - up) * (1 - up)).lerp(landing, down * down);
        // Un joueur est deplace par son propre client, en retard d'un aller-retour : il recoit l'ecart prevu entre deux
        // ticks. Un PNJ se recale sur la courbe.
        Vec3 before = entity instanceof ServerPlayer && combo.planned != null ? combo.planned : entity.position();
        combo.planned = wanted;
        entity.setDeltaMovement(GroundMotion.clipStep(entity, wanted.subtract(before), false));
        entity.hurtMarked = true;
    }

    /** Tourne le corps vers {@code heading} ; la camera d'un joueur suit au prochain paquet de position. */
    private static void face(LivingEntity entity, Vec3 heading) {
        float yaw = (float) Math.toDegrees(Math.atan2(-heading.x, heading.z));
        entity.setYRot(yaw);
        entity.setYHeadRot(yaw);
        entity.yBodyRot = yaw;
    }

    /**
     * Avancee integree au coup : le corps part avec le geste au lieu de frapper sur place. La distance de la
     * technique est parcourue entre le depart et le contact, sur la courbe du dash. Face a une cible, elle
     * s'arrete a portee de frappe : on ne traverse jamais l'adversaire.
     */
    private static void planAdvance(LivingEntity entity, Combo combo, Technique technique) {
        double distance = technique.advance() * BCConfig.COMBAT_ADVANCE.get();
        if (distance <= .02 || !entity.onGround() || entity.isPassenger() || entity.isInWater()) return;
        Vec3 heading = forward(entity);
        List<LivingEntity> targets = targets(entity, heading, reach(technique) + distance + .45,
                technique.halfAngle(), technique.verticalReach());
        if (!targets.isEmpty()) {
            Vec3 delta = targets.get(0).position().subtract(entity.position()).multiply(1, 0, 1);
            // Une lame s'arrete plus loin qu'un poing : la frappe se lit a portee, sans traverser la cible.
            double stop = Math.max(ADVANCE_STOP_DISTANCE, reach(technique) * ADVANCE_STOP_REACH);
            distance = Mth.clamp(delta.horizontalDistance() - stop, 0, distance);
            if (delta.lengthSqr() > 1.0e-4) heading = delta.normalize();
        }
        combo.advance = distance;
        combo.heading = heading;
    }

    /** Applique la part d'avancee du tick, bornee par le terrain. Idempotent dans un meme tick. */
    private static void advance(LivingEntity entity, Combo combo, long now) {
        if (combo.advance <= 0) return;
        int duration = Math.max(1, combo.impactTick);
        int step = (int) (now - combo.start);
        if (step >= duration || !entity.onGround()) {
            combo.advance = 0;
            return;
        }
        if (step < 0) return;
        double reached = GroundMotion.distanceAt(combo.advance, step, duration);
        double delta = reached - combo.advanced;
        if (delta <= 1.0e-3) return;
        combo.advanced = reached;
        Vec3 allowed = GroundMotion.clipStep(entity, combo.heading.scale(delta), true);
        if (allowed.horizontalDistance() <= .01) {
            combo.advance = 0;
            return;
        }
        entity.setDeltaMovement(allowed.x, entity.getDeltaMovement().y, allowed.z);
        entity.hurtMarked = true;
    }

    private static int scaledContact(int tick, double speed) {
        return (int) Math.round(tick * BCConfig.COMBAT_IMPACT_TIMING.get() / speed);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        tick(player, selectedStyle(player));
    }

    public static void tickNpc(RpgNpcEntity npc) {
        ManaZone.tickNpc(npc);
        tick(npc, npcStyle(npc));
    }

    private static void tick(LivingEntity player, CombatStyle style) {
        CombatTempo.tick(player);
        tickProjection(player);
        if (tickTelegraph(player, style)) return;
        Combo combo = COMBOS.get(player);
        Long held = GUARD_HELD.get(player);
        if (held != null) {
            long now = player.level().getGameTime();
            if (now >= held || !player.isAlive()) {
                releaseGuard(player);
                combo = COMBOS.get(player);
            }
            // Une parade finit la garde : tant que C est tenu, elle se reprend aussitot.
            else if ((combo == null || combo.action != CombatAction.GUARD) && !hasActiveStrike(player)) {
                startAction(player, style, CombatAction.GUARD);
                combo = COMBOS.get(player);
            }
        }
        if (combo == null) return;
        long now = player.level().getGameTime();
        if (!canAttack(player) || !combo.matches(player, style)) {
            clear(player);
            return;
        }
        advance(player, combo, now);
        if (combo.action == CombatAction.GUARD) {
            tickGuard(player, style, combo, now);
            return;
        }
        if (combo.action == CombatAction.ASSAULT) follow(player, combo);
        if (combo.action == CombatAction.PLUNGE) plunge(player, combo, now);
        if (combo.remainingContacts() && now >= combo.impactAt && now < combo.ends) {
            strike(player, combo);
            if (COMBOS.get(player) != combo) return;
            combo.lastContact = now;
            combo.contactIndex++;
            if (combo.remainingContacts()) {
                int remaining = combo.action.contactCount() - combo.contactIndex;
                int offset = scaledContact(combo.action.technique(combo.style).contact(combo.contactIndex), combo.speed);
                combo.impactAt = Math.min(combo.ends - combo.hold - remaining, Math.max(now + 1, combo.start + offset));
            }
        }
        if (combo.bufferedAction != null && (now >= combo.ends || canCancelRecovery(player))) {
            CombatAction next = combo.bufferedAction;
            combo.bufferedAction = null;
            if (startAction(player, style, next)) return;
        }
        if (combo.buffered && (now >= combo.ends || chains(player, combo, now))) {
            beginNext(player, combo, now);
        }
        else if (now > combo.expires(player)) {
            COMBOS.remove(player);
        }
    }

    /**
     * Garde d'esquive tenue : la fenetre de protection est prolongee tick par tick, sans posture affichee.
     * Relachee, la garde finit a sa duree normale.
     */
    private static void tickGuard(LivingEntity entity, CombatStyle style, Combo combo, long now) {
        if (!isGuardHeld(entity)) {
            if (now > combo.expires(entity)) COMBOS.remove(entity);
            return;
        }
        combo.ends = Math.max(combo.ends, now + 4);
    }

    /**
     * Pendant l'Assaut, le corps reste sur sa cible : il se tourne vers elle et regagne le terrain perdu entre
     * deux coups, sans jamais la traverser.
     */
    private static void follow(LivingEntity entity, Combo combo) {
        if (combo.focus < 0 || !(entity.level().getEntity(combo.focus) instanceof LivingEntity target)
                || !target.isAlive()) return;
        Vec3 delta = target.position().subtract(entity.position()).multiply(1, 0, 1);
        double distance = delta.horizontalDistance();
        if (distance < 1.0e-3) return;
        Vec3 heading = delta.scale(1 / distance);
        if (!(entity instanceof ServerPlayer)) face(entity, heading);
        double stop = Math.max(ADVANCE_STOP_DISTANCE, reach(combo.technique()) * ADVANCE_STOP_REACH);
        if (combo.advance > 0 || !entity.onGround() || distance <= stop + .35 || distance > reach(combo.technique()) + 4) return;
        Vec3 step = GroundMotion.clipStep(entity, heading.scale(Math.min(.55, distance - stop)), true);
        if (step.horizontalDistance() <= .01) return;
        entity.setDeltaMovement(step.x, entity.getDeltaMovement().y, step.z);
        entity.hurtMarked = true;
    }

    /**
     * Charge visible d'une attaque lourde de PNJ. Rien n'est ajoute au protocole : particules et son
     * serveur suffisent, et le coup lui-meme part avec ses timings habituels a la fin de la charge.
     */
    private static boolean tickTelegraph(LivingEntity entity, CombatStyle style) {
        Telegraph telegraph = TELEGRAPHS.get(entity);
        if (telegraph == null) return false;
        long now = entity.level().getGameTime();
        if (!canAttack(entity) || !wields(entity, style)
                || !telegraph.action.availableIn(entity)) {
            TELEGRAPHS.remove(entity);
            return false;
        }
        if (now < telegraph.ready) {
            CombatEffects.telegraph(entity, telegraph.action, (int) (now - telegraph.start),
                    (int) (telegraph.ready - telegraph.start));
            return true;
        }
        TELEGRAPHS.remove(entity);
        startAction(entity, style, telegraph.action, true);
        return true;
    }

    private static void strike(LivingEntity player, Combo combo) {
        CombatAction action = combo.action;
        Technique strike = combo.technique();
        // Coup final de l'Assaut : plus de degats, une projection et une fissure au sol.
        boolean finale = action == CombatAction.ASSAULT && combo.contactIndex == action.contactCount() - 1;
        Vec3 forward = forward(player);
        if (combo.focus >= 0 && player.level().getEntity(combo.focus) instanceof LivingEntity focus && focus.isAlive()) {
            Vec3 delta = focus.position().subtract(player.position()).multiply(1, 0, 1);
            if (delta.lengthSqr() > 1.0e-4) forward = delta.normalize();
        }
        List<LivingEntity> targets = targets(player, forward, reach(strike), strike.halfAngle(), strike.verticalReach());
        ItemStack weapon = player.getMainHandItem();
        LivingEntity primary = null;
        int limit = strike.targets();
        boolean plunge = action == CombatAction.PLUNGE;
        boolean heavy = finale || plunge || action == CombatAction.PROJECTION;
        float weight = finale ? 1 : CombatAction.impactWeight(combo.style, combo.slot());
        double lift = finale ? BCConfig.ASSAULT_FINAL_LIFT.get() : strike.lift();
        double knockback = finale ? BCConfig.ASSAULT_FINAL_KNOCKBACK.get() : strike.knockback();
        double multiplier = finale ? BCConfig.ASSAULT_FINAL_DAMAGE.get() : 1;
        Counter counter = COUNTERS.get(player);
        long now = player.level().getGameTime();
        for (LivingEntity target : targets) {
            if (clash(player, target, combo, weight, now)) return;
            boolean riposte = counter != null && counter.target == target.getId() && now <= counter.until;
            boolean guarded = guardingAgainst(target, player.position());
            if (!hurt(player, target, combo, strike, weapon, knockback,
                    multiplier * (riposte ? BCConfig.COUNTER_DAMAGE.get() : 1))) continue;
            // Posture de la technique : une garde ordinaire protege les PV mais en encaisse davantage.
            double posture = strike.posture() * (finale ? 2.5 : 1) * (riposte ? BCConfig.POSTURE_RIPOSTE.get() : 1)
                    * (guarded ? BCConfig.POSTURE_GUARD.get() : 1);
            if (CombatPosture.add(target, posture)) {
                heavy = true;
                weight = 1;
                combo.decisive = true;
            }
            if (riposte) {
                // La riposte se lit comme un coup lourd : pause, secousse et zoom des impacts decisifs.
                COUNTERS.remove(player);
                counter = null;
                heavy = true;
                weight = Math.max(weight, .85f);
                combo.decisive = true;
            }
            // Plongeon sur une cible en l'air : elle est rabattue au sol, qu'elle fend en y arrivant.
            if (plunge && !target.onGround()) smash(player, target);
            else react(player, target, lift, knockback * BCConfig.COMBAT_KNOCKBACK.get());
            int chain = action == CombatAction.ASSAULT && !finale ? combo.contactIndex : -1;
            CombatEffects.hit(player, target, combo.style, heavy, chain, weight, finale || plunge || combo.decisive);
            if (primary == null) primary = target;
            if (--limit == 0) break;
        }
        if (plunge && (primary == null ? player.onGround() : primary.onGround())) crack(player, primary == null ? player : primary);
        if (primary == null) {
            // Cible esquivee ou partie trop tot : l'Assaut s'arrete proprement au lieu de frapper le vide.
            if (action == CombatAction.ASSAULT && combo.landed) end(player, combo, now);
            return;
        }
        combo.landed = true;
        if (!combo.weaponWorn && combo.style == CombatStyle.SWORD && player instanceof Player p) {
            weapon.hurtEnemy(primary, p);
            combo.weaponWorn = true;
        }
        pose(player, combo, true);
        combo.lastContactTarget = primary.getId();
        CombatTempo.gain(player);
        if (finale) crack(player, primary);
        if (player instanceof ServerPlayer p) {
            // Secousse indexee sur les degats du coup ; zoom bref reserve aux impacts lourds.
            SpellUtil.screenFx(p, CombatEffects.shake(weight), 3 + Math.round(weight * 4), 0,
                    heavy ? BCConfig.COMBAT_IMPACT_ZOOM.get() : 0);
        }
    }

    /**
     * Le coup final de l'Assaut fissure le sol autour de l'impact, sur un rayon qui grandit avec le grade, par le
     * service d'impact partage : meme file, meme budget et meme historique que les sorts, donc Anastasis les
     * restaure aussi.
     */
    private static void crack(LivingEntity attacker, LivingEntity target) {
        if (!(attacker.level() instanceof ServerLevel level)) return;
        double radius = Mth.lerp(Math.min(1, rank(attacker) / 8.0), BCConfig.ASSAULT_CRATER_MIN.get(), BCConfig.ASSAULT_CRATER_MAX.get());
        if (radius < 1) return;
        BlockPos center = BlockPos.containing(target.getX(), target.getY() - .1, target.getZ());
        Destruction.crater(level, attacker, center, radius, Math.max(1, radius * .5), BCConfig.MELEE_RESISTANCE.get());
    }

    /**
     * Clash : deux impacts adverses dans la meme fenetre. A poids comparable les deux coups s'annulent
     * et les corps se repoussent ; au-dela de l'ecart de config le coup le plus lourd passe et annule
     * celui de l'adversaire. Renvoie vrai quand le coup en cours ne doit infliger aucun degat.
     *
     * <p>Le clash se resout au premier des deux impacts. Un coup adverse deja porte au meme tick, quand
     * l'ordre de tick l'a fait passer avant, conserve ses degats : seul le coup en cours est annule.</p>
     */
    private static boolean clash(LivingEntity attacker, LivingEntity target, Combo combo, float weight, long now) {
        int window = BCConfig.CLASH_WINDOW.get();
        if (window <= 0 || combo.clashed) return false;
        Combo other = COMBOS.get(target);
        if (other == null || other.action == CombatAction.GUARD) return false;
        boolean pending = other.remainingContacts() && Math.abs(other.impactAt - now) <= window
                && now < other.ends && aimsAt(target, attacker, other);
        boolean landed = !other.remainingContacts() && other.lastContactTarget == attacker.getId()
                && now - other.lastContact <= window;
        if (!pending && !landed) return false;
        double gap = BCConfig.CLASH_GAP.get();
        float otherWeight = CombatAction.impactWeight(other.style, other.slot());
        if (weight - otherWeight > gap) {
            if (pending) end(target, other, now);
            return false;
        }
        if (otherWeight - weight > gap) return true;
        combo.clashed = true;
        other.clashed = true;
        // Un clash ebranle les deux corps, chacun de la moitie de la posture du coup adverse.
        CombatPosture.add(attacker, other.technique().posture() * .5);
        CombatPosture.add(target, combo.technique().posture() * .5);
        CombatEffects.clash(attacker, target, Math.max(weight, otherWeight));
        repel(attacker, target);
        if (pending) end(target, other, now);
        end(attacker, combo, now);
        reaction(attacker, Reaction.CLASH);
        reaction(target, Reaction.CLASH);
        return true;
    }

    /** Le coup adverse peut-il atteindre cette cible, portee et angle compris ? */
    private static boolean aimsAt(LivingEntity striker, LivingEntity victim, Combo combo) {
        Technique strike = combo.technique();
        Vec3 delta = victim.position().subtract(striker.position()).multiply(1, 0, 1);
        double distance = delta.horizontalDistance();
        if (distance > reach(strike) + 1) return false;
        if (distance < 1.0e-4) return true;
        return delta.normalize().dot(forward(striker)) > Math.cos(Math.toRadians(strike.halfAngle()));
    }

    /** Termine un coup et consomme ses contacts restants, sans toucher a la chaine du combo. */
    private static void end(LivingEntity entity, Combo combo, long now) {
        combo.contactIndex = combo.action == null ? 1 : combo.action.contactCount();
        combo.ends = now;
        combo.buffered = false;
        combo.bufferedAction = null;
    }

    private static void repel(LivingEntity a, LivingEntity b) {
        Vec3 delta = b.position().subtract(a.position()).multiply(1, 0, 1);
        Vec3 direction = delta.lengthSqr() < 1.0e-4 ? forward(a) : delta.normalize();
        push(b, direction, BCConfig.CLASH_RECOIL.get());
        push(a, direction.scale(-1), BCConfig.CLASH_RECOIL.get());
    }

    private static void push(LivingEntity entity, Vec3 direction, double strength) {
        double scaled = strength * (1 - entity.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        if (scaled <= .02) return;
        entity.addDeltaMovement(direction.scale(scaled).add(0, .18 * scaled, 0));
        entity.hurtMarked = true;
    }

    private static void react(LivingEntity attacker, LivingEntity target, double techniqueLift, double knockback) {
        if (!target.isAlive() || TimeStop.isFrozen(target) || guardingAgainst(target, attacker.position())) return;
        double resistance = 1 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        double lift = techniqueLift * BCConfig.COMBAT_KNOCKBACK.get() * resistance;
        int window = BCConfig.JUGGLE_WINDOW.get();
        // Juggle : une cible deja en l'air y reste. Chaque contact la relance un peu et prolonge la fenetre,
        // meme venant d'un coup qui ne projette pas au sol.
        Projection ongoing = PROJECTIONS.get(target);
        if (window > 0 && ongoing != null && ongoing.airborne && lift <= .05) {
            lift = .22 * BCConfig.COMBAT_KNOCKBACK.get() * resistance;
        }
        if (lift > .05) {
            target.addDeltaMovement(new Vec3(0, lift, 0));
            target.hurtMarked = true;
            if (target instanceof ServerPlayer || target instanceof RpgNpcEntity) {
                clear(target);
                long now = target.level().getGameTime();
                PROJECTIONS.put(target, new Projection(now, now + Math.max(1, window), attacker.getUUID(), knockback));
                reaction(target, Reaction.LAUNCHED);
            }
        } else if (!hasActiveStrike(target)) {
            reaction(target, Reaction.RECOIL);
        }
    }

    /** Rabat une cible en l'air vers le sol ; {@link #tickProjection} fend le sol a son arrivee. */
    private static void smash(LivingEntity attacker, LivingEntity target) {
        if (!target.isAlive() || TimeStop.isFrozen(target) || guardingAgainst(target, attacker.position())) return;
        double weight = 1 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        Vec3 motion = target.getDeltaMovement();
        target.setDeltaMovement(motion.x * .35, -1.25 * Math.max(.35, weight), motion.z * .35);
        target.hurtMarked = true;
        if (!(target instanceof ServerPlayer) && !(target instanceof RpgNpcEntity)) return;
        clear(target);
        long now = target.level().getGameTime();
        Projection projection = new Projection(now, now + Math.max(12, BCConfig.JUGGLE_WINDOW.get()), attacker.getUUID(), 0);
        projection.airborne = projection.smashed = true;
        PROJECTIONS.put(target, projection);
        reaction(target, Reaction.LAUNCHED);
    }

    /** Reprise apres projection : un dash dans la fenetre annule la projection au lieu de la subir. */
    public static boolean canEscapeProjection(LivingEntity entity) {
        int window = BCConfig.JUGGLE_ESCAPE.get();
        if (window <= 0) return false;
        Projection projection = PROJECTIONS.get(entity);
        return projection != null && entity.level().getGameTime() < projection.start + window;
    }

    public static void escapeProjection(LivingEntity entity) {
        PROJECTIONS.remove(entity);
    }

    private static void tickProjection(LivingEntity entity) {
        Projection projection = PROJECTIONS.get(entity);
        if (projection == null) return;
        if (entity.level().getGameTime() >= projection.expires || !entity.isAlive() || entity.isInWaterOrBubble()) {
            PROJECTIONS.remove(entity);
        } else if (!entity.onGround()) {
            projection.airborne = true;
            if (!projection.crashed && entity.horizontalCollision) {
                projection.crashed = true;
                crash(entity, projection);
            }
        } else if (projection.airborne) {
            PROJECTIONS.remove(entity);
            if (projection.smashed && entity.level() instanceof ServerLevel level
                    && level.getEntity(projection.attacker) instanceof LivingEntity thrower) {
                crack(thrower, entity);
                CombatEffects.slam(entity);
            }
            if (!hasActiveStrike(entity)) reaction(entity, Reaction.LAND);
        }
    }

    /**
     * Un corps projete assez fort qui percute un mur en arrache la surface et encaisse l'impact. La
     * surface part par le meme service que les sorts, donc sans butin et restaurable.
     */
    private static void crash(LivingEntity entity, Projection projection) {
        if (projection.knockback < BCConfig.PROJECTION_MIN_KNOCKBACK.get()) return;
        if (!(entity.level() instanceof ServerLevel level)) return;
        Vec3 heading = entity.getDeltaMovement().multiply(1, 0, 1);
        if (heading.lengthSqr() < 1.0e-4) return;
        double radius = BCConfig.PROJECTION_RADIUS.get();
        if (radius > 0 && level.getEntity(projection.attacker) instanceof LivingEntity thrower) {
            Vec3 wall = entity.position().add(0, entity.getBbHeight() * .5, 0).add(heading.normalize().scale(.8));
            Destruction.crater(level, thrower, BlockPos.containing(wall.x, wall.y, wall.z),
                    radius, Math.max(1, radius * .7), BCConfig.MELEE_RESISTANCE.get());
        }
        float damage = (float) (BCConfig.PROJECTION_DAMAGE.get() * BCConfig.COMBAT_DAMAGE.get());
        if (damage > 0) entity.hurt(entity.damageSources().flyIntoWall(), damage);
        SpellUtil.sound(level, entity.position(), SoundEvents.NETHERITE_BLOCK_BREAK, .9f, .7f);
    }

    /** Pose d'un bond de PNJ, tenue {@code ticks} : le corps se ramasse, ou part en salto arriere. */
    public static void leapPose(RpgNpcEntity npc, boolean back, int ticks) {
        Reaction reaction = back ? Reaction.BACKFLIP : Reaction.LEAP;
        broadcast(npc, new CombatPosePacket(npc.getId(), npcStyle(npc), reaction.slot(), Math.max(4, ticks), Math.max(1, ticks / 2), 0, false));
    }

    private static void reaction(LivingEntity entity, Reaction reaction) {
        CombatStyle style;
        if (entity instanceof ServerPlayer player) style = selectedStyle(player);
        else if (entity instanceof RpgNpcEntity npc) style = npcStyle(npc);
        else return;
        broadcast(entity, new CombatPosePacket(entity.getId(), style, reaction.slot(), reaction.ticks, 1, 0, false));
    }

    private static boolean hurt(LivingEntity player, LivingEntity target, Combo combo, Technique strike, ItemStack weapon,
                                double knockback, double multiplier) {
        Player attacker = player instanceof Player p ? p : null;
        if (attacker != null && !ForgeHooks.onPlayerAttackTarget(attacker, target)) return false;
        DamageSource source = attacker == null ? player.damageSources().mobAttack(player) : player.damageSources().playerAttack(attacker);
        DamageSource previous = combo.lastHits.get(target.getId());
        int originalInvulnerability = target.invulnerableTime;
        // Seul un coup précédent de ce combo ouvre la fenêtre. Un autre dégât conserve sa protection vanilla.
        if (previous != null && target.getLastDamageSource() == previous) target.invulnerableTime = Math.min(10, originalInvulnerability);
        double baseDamage = strike.damage();
        if (combo.style == CombatStyle.SWORD) {
            baseDamage += Math.max(0, player.getAttributeValue(Attributes.ATTACK_DAMAGE) - 1) * .55;
            baseDamage += EnchantmentHelper.getDamageBonus(weapon, target.getMobType());
        }
        if (attacker == null) baseDamage *= player.getAttributeValue(Attributes.ATTACK_DAMAGE) / 6;
        float damage = (float) (baseDamage * BCConfig.COMBAT_DAMAGE.get() * multiplier);
        if (damage <= 0) {
            target.invulnerableTime = originalInvulnerability;
            return false;
        }
        Vec3 direction = target.position().subtract(player.position()).multiply(1, 0, 1).normalize();
        if (direction.lengthSqr() < 1.0e-4) direction = forward(player);
        Impact prior = ACTIVE_IMPACT.get();
        boolean landed = false;
        double guardFactor = guardingAgainst(target, player.position()) ? .28 : 1;
        ACTIVE_IMPACT.set(new Impact(target, direction,
                (float) (guardFactor * knockback * BCConfig.COMBAT_KNOCKBACK.get())));
        try {
            landed = target.hurt(source, damage);
        } finally {
            if (prior == null) ACTIVE_IMPACT.remove();
            else ACTIVE_IMPACT.set(prior);
            if (!landed) target.invulnerableTime = originalInvulnerability;
        }
        if (landed) {
            combo.lastHits.put(target.getId(), source);
            if (combo.style == CombatStyle.SWORD) {
                int fire = EnchantmentHelper.getFireAspect(player);
                if (fire > 0) target.setSecondsOnFire(4 * fire);
                EnchantmentHelper.doPostHurtEffects(target, player);
                EnchantmentHelper.doPostDamageEffects(player, target);
            }
        }
        return landed;
    }

    @SubscribeEvent
    public static void onKnockback(LivingKnockBackEvent event) {
        Impact impact = ACTIVE_IMPACT.get();
        if (impact == null || impact.target() != event.getEntity()) return;
        event.setStrength(impact.strength());
        event.setRatioX(-impact.direction().x);
        event.setRatioZ(-impact.direction().z);
    }

    /**
     * Parade parfaite : les premiers ticks de la garde annulent l'attaque avant qu'elle ne touche, donc
     * sans son de degat, sans fenetre d'invulnerabilite consommee et sans recul. Un contact physique
     * ouvre son auteur ; une fleche ou un sort est seulement annule, il n'y a personne a etourdir.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onParry(LivingAttackEvent event) {
        LivingEntity defender = event.getEntity();
        DamageSource source = event.getSource();
        if (defender.level().isClientSide || CombatEvasion.isUnavoidable() || !parryable(source)
                || !perfectParry(defender, source, event.getAmount())) return;
        event.setCanceled(true);
        CombatEffects.parry(defender, source.getSourcePosition());
        streak(defender);
        // L'auteur d'un coup ou d'un sort pare perd l'equilibre : son propre coup se retourne contre lui.
        if (source.getEntity() instanceof LivingEntity origin && origin != defender) {
            Combo theirs = COMBOS.get(origin);
            double posture = physical(source) && theirs != null ? theirs.technique().posture()
                    : event.getAmount() * BCConfig.POSTURE_SPELL.get();
            if (physical(source) || origin.distanceToSqr(defender) < SPELL_PARRY_REACH * SPELL_PARRY_REACH) {
                CombatPosture.add(origin, posture * BCConfig.POSTURE_PARRIED.get());
            }
        }
        LivingEntity attacker = physical(source) && source.getEntity() instanceof LivingEntity living
                && living != defender ? living : null;
        // La parade est une teleportation, sans clip : dans le dos d'un attaquant au corps a corps
        // (parryCounterTeleport), sinon un saut de cote hors de la ligne du coup, ou un vacillement sur place.
        boolean moved = attacker != null && BCConfig.PARRY_COUNTER.get()
                && FlashStep.blinkBehind(defender, attacker, COUNTER_GAP);
        if (!moved && source.getEntity() instanceof LivingEntity origin && origin != defender) {
            moved = FlashStep.dodge(defender, origin);
        }
        if (!moved) FlashStep.flicker(defender);
        CombatTempo.gain(defender);
        if (attacker != null) {
            stun(attacker);
            openCounter(defender, attacker);
        }
    }

    /**
     * La garde s'acheve sur la parade : le pareur peut frapper aussitot, et son premier coup sur l'attaquant
     * pendant {@code counterWindowTicks} est une riposte.
     */
    private static void openCounter(LivingEntity defender, LivingEntity attacker) {
        openCounter(defender, attacker, BCConfig.COUNTER_WINDOW.get());
    }

    /**
     * Ouvre une riposte de {@code ticks} : le premier coup de {@code defender} sur {@code target} en profite (degats,
     * posture, image d'impact). Commun : parade parfaite, esquive des PNJ {@code counterOnEvade}, cible figee.
     */
    public static void openCounter(LivingEntity defender, LivingEntity target, int ticks) {
        if (ticks <= 0 || BCConfig.COUNTER_WINDOW.get() <= 0) return;
        COUNTERS.put(defender, new Counter(target.getId(), defender.level().getGameTime() + ticks));
    }

    /** Une riposte est-elle ouverte contre cette cible ? Lu par l'IA pour punir l'ouverture. */
    public static boolean hasCounterOn(LivingEntity entity, LivingEntity target) {
        Counter counter = COUNTERS.get(entity);
        return counter != null && counter.target == target.getId() && entity.level().getGameTime() <= counter.until;
    }

    /**
     * Coups, projectiles et sorts se parent tous, competences et ultimes compris. Un ultime se pare seulement
     * plus difficilement : fenetre deux fois plus courte et sans bonus de serie ({@link #perfectParry}), et la
     * garde ne l'attenue qu'a moitie ({@link #onGuardHit}).
     */
    private static boolean parryable(DamageSource source) {
        return physical(source) || source.is(DamageTypeTags.IS_PROJECTILE) || magic(source);
    }

    /** Ce coup vient-il d'un ultime en cours ? Il se pare et se garde, mais moins bien qu'un coup ordinaire. */
    private static boolean ultimate(DamageSource source) {
        return source.getEntity() instanceof LivingEntity caster && LightCombat.ultimate(caster);
    }

    private static boolean magic(DamageSource source) {
        return source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC);
    }

    /**
     * Une parade parfaite de plus dans la serie : la fenetre de la suivante s'elargit et la garde se reprend
     * aussitot, pour parer l'enchainement adverse. Plus on pare, plus on pare.
     */
    private static void streak(LivingEntity defender) {
        long now = defender.level().getGameTime();
        int max = BCConfig.PARRY_STREAK_MAX.get();
        Streak previous = PARRY_STREAKS.get(defender);
        int count = Math.min(max, parryStreak(defender) + 1);
        if (max > 0) PARRY_STREAKS.put(defender, new Streak(count, now));
        // La garde s'acheve sur la parade et se reprend aussitot : sa fenetre parfaite repart a zero.
        Combo guard = COMBOS.get(defender);
        if (guard != null && guard.action == CombatAction.GUARD) end(defender, guard, now);
        ACTION_READY.computeIfAbsent(defender, unused -> new EnumMap<>(CombatAction.class)).put(CombatAction.GUARD, now);
        if (previous == null || previous.count != count) CombatPosture.syncStreak(defender);
    }

    /** Parades parfaites enchainees encore actives. Lu par l'IA, dont les chances de parer montent avec. */
    public static int parryStreak(LivingEntity entity) {
        Streak streak = PARRY_STREAKS.get(entity);
        if (streak == null || entity.level().getGameTime() - streak.last > BCConfig.PARRY_STREAK_DECAY.get()) return 0;
        return streak.count;
    }

    /** Un coup encaisse remet la serie a zero. */
    static void breakStreak(LivingEntity entity) {
        if (PARRY_STREAKS.remove(entity) != null) CombatPosture.syncStreak(entity);
    }

    /** Le coup du moteur en cours vise-t-il cette entite ? La posture de la mêlee est alors deja comptee. */
    static boolean inEngineHit(LivingEntity target) {
        Impact impact = ACTIVE_IMPACT.get();
        return impact != null && impact.target() == target;
    }

    /**
     * Brise-garde : plus d'attaque, de garde ni de dash pendant {@code ticks}, et la pose d'encaissement
     * tenue. Le deplacement reste libre, comme pour l'etourdissement d'une parade.
     */
    static void guardBreak(LivingEntity entity, int ticks) {
        long until = entity.level().getGameTime() + ticks;
        STUNS.merge(entity, until, Math::max);
        TELEGRAPHS.remove(entity);
        COUNTERS.remove(entity);
        clear(entity);
        var ready = ACTION_READY.computeIfAbsent(entity, unused -> new EnumMap<>(CombatAction.class));
        for (CombatAction action : CombatAction.values()) ready.merge(action, until, Math::max);
        CombatStyle style = entity instanceof ServerPlayer player ? selectedStyle(player)
                : entity instanceof RpgNpcEntity npc ? npcStyle(npc) : null;
        if (style == null) return;
        int hold = Math.max(0, ticks - GUARD_BREAK_MOTION);
        broadcast(entity, new CombatPosePacket(entity.getId(), style, CombatAction.guardBreakSlot(), ticks, 2, hold, false));
    }

    private static boolean physical(DamageSource source) {
        return source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO);
    }

    /**
     * Fenetre de parade tenue, face au coup, puis tirage selon le grade (GUIDE_04, section 3.2) : la parade
     * coute la reserve d'esquive comme une esquive. Un tirage rate laisse la garde bloquer le coup.
     */
    private static boolean perfectParry(LivingEntity defender, DamageSource source, float amount) {
        int window = BCConfig.PARRY_WINDOW.get();
        if (window <= 0) return false;
        // Un ultime se pare sur une fenetre deux fois plus courte, et la serie n'y donne aucun bonus :
        // « plus on pare, plus on pare » ne doit pas rendre un ultime facile.
        window = ultimate(source) ? Math.max(1, window / 2)
                : window + parryStreak(defender) * BCConfig.PARRY_STREAK_WINDOW.get();
        Combo combo = COMBOS.get(defender);
        if (combo == null || combo.action != CombatAction.GUARD || combo.parried || !canAttack(defender)
                || !combo.matches(defender, combo.style)) return false;
        if (defender.level().getGameTime() - combo.start >= window) return false;
        Vec3 from = source.getSourcePosition();
        if (from == null || !facing(defender, from)) return false;
        LivingEntity attacker = source.getEntity() instanceof LivingEntity living && living != defender ? living : null;
        if (!CombatEvasion.tryParry(defender, attacker, amount)) return false;
        combo.parried = true;
        PARRY_ARMED_AT.remove(defender);
        return true;
    }

    private static void stun(LivingEntity attacker) {
        int ticks = BCConfig.PARRY_STUN.get();
        if (ticks <= 0) return;
        long until = attacker.level().getGameTime() + ticks;
        STUNS.put(attacker, until);
        TELEGRAPHS.remove(attacker);
        clear(attacker);
        var ready = ACTION_READY.computeIfAbsent(attacker, unused -> new EnumMap<>(CombatAction.class));
        for (CombatAction action : CombatAction.values()) ready.merge(action, until, Math::max);
        reaction(attacker, Reaction.STAGGER);
    }

    /** Part du coup qui passe la garde : un tiers pour un coup ou un sort ordinaire. */
    private static final float GUARD_BLOW = .35f;
    /** Part du coup d'un ultime qui passe la garde : se garder aide, mais deux fois moins. */
    private static final float GUARD_ULTIMATE = .70f;

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onGuardHit(LivingHurtEvent event) {
        LivingEntity defender = event.getEntity();
        DamageSource source = event.getSource();
        // La garde arrete aussi les sorts venus de face, ultimes compris ; elle attenue juste moins un ultime.
        boolean spell = magic(source);
        boolean blow = !source.is(DamageTypeTags.BYPASSES_ARMOR) && (source.is(DamageTypes.PLAYER_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)
                || source.is(DamageTypeTags.IS_PROJECTILE));
        if (defender.level().isClientSide || !(spell || blow) || !guardingAgainst(defender, source.getSourcePosition())) return;
        event.setAmount(event.getAmount() * (ultimate(source) ? GUARD_ULTIMATE : GUARD_BLOW));
        SpellUtil.sound((ServerLevel) defender.level(), defender.position(), SoundEvents.SHIELD_BLOCK, .85f, 1.18f);
    }

    public static boolean guardingAgainst(LivingEntity defender, Vec3 source) {
        Combo combo = COMBOS.get(defender);
        if (source == null || combo == null || combo.action != CombatAction.GUARD || !canAttack(defender)
                || !combo.matches(defender, combo.style)) return false;
        long now = defender.level().getGameTime();
        if (now < combo.impactAt || now >= combo.ends - 2) return false;
        return facing(defender, source);
    }

    private static boolean facing(LivingEntity defender, Vec3 source) {
        Vec3 incoming = source.subtract(defender.position()).multiply(1, 0, 1);
        if (incoming.lengthSqr() < 1.0e-4) return true;
        return incoming.normalize().dot(forward(defender)) > .30;
    }

    private static double reach(Technique strike) { return strike.reach() * BCConfig.COMBAT_REACH.get(); }

    private static Vec3 forward(LivingEntity player) {
        return Vec3.directionFromRotation(0, player.getYRot());
    }

    private static List<LivingEntity> targets(LivingEntity player, Vec3 forward, double reach, double halfAngle,
                                               double verticalReach) {
        Vec3 eye = player.getEyePosition();
        double angleLimit = Math.cos(Math.toRadians(halfAngle));
        return player.level().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(reach, Math.max(1.25, verticalReach), reach),
                target -> target != player && target.isAlive() && target.isAttackable() && !target.isSpectator()
                        && !player.isAlliedTo(target)
                        && (!(player instanceof RpgNpcEntity npc) || npc.mayFight(target))
                        && (!(player instanceof Player p) || !(target instanceof Player other) || p.canHarmPlayer(other)))
                .stream().filter(target -> {
                    AABB box = target.getBoundingBox();
                    Vec3 closest = new Vec3(Mth.clamp(eye.x, box.minX, box.maxX), Mth.clamp(eye.y, box.minY, box.maxY),
                            Mth.clamp(eye.z, box.minZ, box.maxZ));
                    if (eye.distanceToSqr(closest) > reach * reach || Math.abs(eye.y - closest.y) > verticalReach) return false;
                    Vec3 horizontal = closest.subtract(eye).multiply(1, 0, 1);
                    if (horizontal.lengthSqr() > 1.0e-4 && horizontal.normalize().dot(forward) < angleLimit) return false;
                    Vec3 aim = new Vec3(target.getX(), Mth.clamp(eye.y, box.minY + box.getYsize() * .15,
                            box.maxY - box.getYsize() * .1), target.getZ());
                    return player.level().clip(new ClipContext(eye, aim, ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
                }).sorted(Comparator.comparingDouble(target -> targetScore(player, target, forward))).toList();
    }

    private static double targetScore(LivingEntity player, LivingEntity target, Vec3 forward) {
        Vec3 delta = target.position().subtract(player.position()).multiply(1, 0, 1);
        return delta.lengthSqr() * (2 - delta.normalize().dot(forward));
    }

    /** Style de melee d'un PNJ : celui de sa forme, sinon celui de sa fiche. */
    private static CombatStyle npcStyle(RpgNpcEntity npc) {
        CombatStyle formed = Forms.style(npc);
        return formed == null ? npc.definition().style() : formed;
    }

    /** Porte-t-il l'arme de ce style ? Une forme armee (epee d'ombre) n'a besoin d'aucun objet. */
    private static boolean wields(LivingEntity entity, CombatStyle style) {
        return Forms.style(entity) == style || style.matches(entity.getMainHandItem());
    }

    /** Une forme armee commence ou finit : le coup en cours s'arrete et le joueur recoit son style. */
    public static void formChanged(LivingEntity entity) {
        clear(entity);
        if (entity instanceof ServerPlayer player) sendStyle(player);
    }

    public static CombatStyle selectedStyle(Player player) {
        CombatStyle formed = Forms.style(player);
        if (formed != null) return formed;
        String saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getString(STYLE_KEY);
        for (CombatStyle style : CombatStyle.values()) if (style.id().equals(saved)) return style;
        return CombatStyle.FISTS;
    }

    public static void changeStyle(ServerPlayer player) {
        if (Forms.style(player) != null) return;
        CombatStyle[] styles = CombatStyle.values();
        CombatStyle style = styles[(selectedStyle(player).ordinal() + 1) % styles.length];
        selectStyle(player, style);
        player.displayClientMessage(Component.translatable("combat.blackclover.selected",
                Component.translatable("combat.blackclover." + style.id())), true);
    }

    public static void selectStyle(ServerPlayer player, CombatStyle style) {
        if (style == selectedStyle(player)) return;
        CombatTempo.clear(player);
        clear(player);
        var persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putString(STYLE_KEY, style.id());
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        ManaCapability.get(player).ifPresent(data -> data.rpg().markDirty());
        sendStyle(player);
    }

    private static void sendStyle(ServerPlayer player) {
        BCNetwork.sendTo(player, new CombatPosePacket(player.getId(), selectedStyle(player), -2, 0, 0, 0, false));
    }

    private static void pose(LivingEntity player, Combo combo, boolean hit) {
        int slot = combo.step;
        broadcast(player, new CombatPosePacket(player.getId(), combo.style, slot, combo.ticks, combo.impactTick,
                combo.hold, hit));
    }

    /** Geste de sort, affiche par tous les corps ; aucune incidence sur le combat. {@code null} : rien a jouer. */
    public static void gesture(LivingEntity caster, CastGesture gesture) {
        if (gesture == null) return;
        CombatStyle style = CombatStyle.SWORD.matches(caster.getMainHandItem()) ? CombatStyle.SWORD : CombatStyle.FISTS;
        broadcast(caster, new CombatPosePacket(caster.getId(), style, gesture.slot(), gesture.ticks, gesture.contact,
                gesture.hold, false));
    }

    private static void broadcast(LivingEntity entity, CombatPosePacket packet) {
        if (entity instanceof ServerPlayer player) {
            if (player.connection == null || player.connection.connection == null || player.connection.connection.channel() == null) return;
            BCNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
        } else {
            BCNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), packet);
        }
    }

    private static void clear(LivingEntity player) {
        TELEGRAPHS.remove(player);
        Combo old = COMBOS.remove(player);
        if (old != null) broadcast(player, new CombatPosePacket(player.getId(), old.style, -1, 0, 0, 0, false));
    }

    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sendStyle(player);
    }

    @SubscribeEvent public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            COMBOS.remove(player);
            GUARD_HELD.remove(player);
            ACTION_READY.remove(player);
            PROJECTIONS.remove(player);
            TELEGRAPHS.remove(player);
            STUNS.remove(player);
            COUNTERS.remove(player);
            PARRY_STREAKS.remove(player);
            CombatPosture.clear(player);
            CombatEvasion.clear(player);
            CombatTempo.clear(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;
        clear(event.getEntity());
        GUARD_HELD.remove(event.getEntity());
        ACTION_READY.remove(event.getEntity());
        PROJECTIONS.remove(event.getEntity());
        TELEGRAPHS.remove(event.getEntity());
        STUNS.remove(event.getEntity());
        COUNTERS.remove(event.getEntity());
        PARRY_STREAKS.remove(event.getEntity());
        CombatPosture.clear(event.getEntity());
        CombatEvasion.clear(event.getEntity());
        CombatTempo.clear(event.getEntity());
    }

    @SubscribeEvent public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PROJECTIONS.remove(player);
            STUNS.remove(player);
            COUNTERS.remove(player);
            PARRY_STREAKS.remove(player);
            CombatPosture.clear(player);
            CombatEvasion.clear(player);
            CombatTempo.clear(player);
            releaseGuard(player);
            clear(player);
            sendStyle(player);
        }
    }

    @SubscribeEvent public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sendStyle(player);
    }

    private record Impact(LivingEntity target, Vec3 direction, float strength) {}

    private record Counter(int target, long until) {}

    private record Streak(int count, long last) {}

    /** Charge visible d'un PNJ avant une attaque lourde, entre {@code start} et {@code ready}. */
    private record Telegraph(CombatAction action, long start, long ready) {}

    private static final class Projection {
        final long start;
        final long expires;
        final UUID attacker;
        /** Force de la projection : sert de seuil a l'impact mural. */
        final double knockback;
        boolean airborne;
        boolean crashed;
        /** Rabattue par un Plongeon : le sol se fend a l'arrivee. */
        boolean smashed;

        Projection(long start, long expires, UUID attacker, double knockback) {
            this.start = start;
            this.expires = expires;
            this.attacker = attacker;
            this.knockback = knockback;
        }
    }

    /** Pause d'un PNJ entre deux sequences de trois coups de base. */
    private static final int NPC_SEQUENCE_PAUSE_TICKS = 6;

    private static final class Combo {
        private final CombatStyle style;
        private final Item item;
        private final Map<Integer, DamageSource> lastHits = new HashMap<>();
        private int step;
        private CombatAction action;
        private long start;
        private long ends;
        private long resumeUntil;

        /** Dernier envoi de la pose : la posture d'esquive tenue est relancee a chaque tour de son clip. */
        private long poseAt;

        private long expires(LivingEntity entity) {
            return Math.max(ends + CHAIN_GRACE_TICKS, resumeUntil);
        }
        private long impactAt;
        /** Tick du dernier contact resolu : origine de la fenetre d'annulation en recuperation. */
        private long lastContact;
        /** Cible du dernier contact resolu, pour reconnaitre un echange mutuel. */
        private int lastContactTarget = -1;
        private int ticks;
        private int impactTick;
        /** Ticks de pose tenue a la fin du coup, deja compris dans {@code ends}. */
        private int hold;
        /** Avancee prevue pendant l'anticipation, et part deja parcourue. */
        private double advance;
        private double advanced;
        private Vec3 heading = Vec3.ZERO;
        /** Point de depart du Plongeon, le temps de sa chute. */
        private Vec3 origin, planned;
        private int contactIndex;
        private double speed = 1;
        private boolean buffered;
        /** Technique demandee pendant le coup en cours, lancee des que la sortie peut etre coupee. */
        private CombatAction bufferedAction;
        private boolean weaponWorn;
        /** Cible de l'Assaut, suivie pendant ses quatre coups ; -1 sans cible. */
        private int focus = -1;
        /** Un contact de ce coup a deja porte. */
        private boolean landed;
        private boolean clashed;
        private boolean parried;
        /** Le coup en cours a porte une riposte : image d'impact chez les observateurs. */
        private boolean decisive;

        private Combo(CombatStyle style, Item item) { this.style = style; this.item = item; }
        private int slot() { return action == null ? step : action.slot(); }
        private Technique technique() { return action == null ? style.strike(step) : action.technique(style); }
        private boolean remainingContacts() { return contactIndex < (action == null ? 1 : action.contactCount()); }
        private boolean matches(LivingEntity player, CombatStyle selected) {
            return style == selected && item == player.getMainHandItem().getItem() && wields(player, style);
        }
    }
}
