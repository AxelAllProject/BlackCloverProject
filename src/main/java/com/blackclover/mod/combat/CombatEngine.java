package com.blackclover.mod.combat;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.mobility.GroundDash;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.CombatPosePacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Séquence et impacts de mêlée. Tout état d'attaque est transitoire et appartient au serveur. */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class CombatEngine {
    private static final String STYLE_KEY = "BlackCloverCombatStyle";
    private static final int CHAIN_GRACE_TICKS = 5;
    private static final Map<LivingEntity, Combo> COMBOS = new WeakHashMap<>();
    private static final ThreadLocal<Impact> ACTIVE_IMPACT = new ThreadLocal<>();

    private CombatEngine() {}

    public static void press(ServerPlayer player) {
        press(player, selectedStyle(player));
    }

    public static boolean hasActiveStrike(LivingEntity entity) {
        Combo combo = COMBOS.get(entity);
        return combo != null && entity.level().getGameTime() < combo.ends;
    }

    public static void onDashStart(ServerPlayer player, int dashTicks) {
        Combo combo = COMBOS.get(player);
        long now = player.level().getGameTime();
        if (combo == null || now > combo.expires(player)) return;
        combo.resumeUntil = now + dashTicks + CHAIN_GRACE_TICKS;
        broadcast(player, new CombatPosePacket(player.getId(), combo.style, -1, 0, 0, false));
    }

    public static void pressNpc(RpgNpcEntity npc) {
        CombatStyle style = npc.definition().style();
        Combo previous = COMBOS.get(npc);
        if (previous != null && previous.finisher()) return;
        npc.setYRot(npc.getYHeadRot());
        press(npc, style);
    }

    public static boolean hasActiveStrike(LivingEntity entity) {
        Combo combo = COMBOS.get(entity);
        return combo != null && entity.level().getGameTime() < combo.ends;
    }

    public static boolean canBufferNpcStrike(RpgNpcEntity npc) {
        Combo combo = COMBOS.get(npc);
        return combo != null && !combo.finisher() && !combo.buffered;
    }

    public static double npcReach(RpgNpcEntity npc) {
        CombatStyle style = npc.definition().style();
        Combo combo = COMBOS.get(npc);
        int step = combo != null && !combo.finisher() && combo.matches(npc, style) ? combo.step + 1 : 0;
        return reach(style.strike(step));
    }

    private static void press(LivingEntity player, CombatStyle style) {
        if (!canAttack(player) || !style.matches(player.getMainHandItem())) return;
        long now = player.level().getGameTime();
        Combo combo = COMBOS.get(player);
        if (combo == null || !combo.matches(player, style) || now > combo.expires(player)) {
            begin(player, new Combo(style, player.getMainHandItem().getItem()), 0, now);
        } else if (now < combo.ends) {
            if (!combo.finisher()) combo.buffered = true;
        } else {
            begin(player, combo, combo.finisher() ? 0 : combo.step + 1, now);
        }
    }

    private static boolean canAttack(LivingEntity player) {
        return player.isAlive() && !player.isSpectator() && !player.isUsingItem() && !player.isSleeping()
                && !TimeStop.isFrozen(player)
                && (!(player instanceof Player p) || !ManaCapability.get(p).map(ManaData::isCharging).orElse(false))
                && (!(player instanceof RpgNpcEntity npc) || npc.getTarget() != null && npc.mayFight(npc.getTarget()));
    }

    private static void begin(LivingEntity player, Combo combo, int step, long now) {
        combo.lastHits.keySet().removeIf(id -> !(((ServerLevel) player.level()).getEntity(id) instanceof LivingEntity target)
                || target.invulnerableTime <= 10 || target.getLastDamageSource() != combo.lastHits.get(id));
        CombatStyle.Strike strike = combo.style.strike(step);
        double speed = BCConfig.COMBAT_SPEED.get();
        int ticks = Math.max(3, (int) Math.round(strike.ticks() / speed));
        int impact = Mth.clamp((int) Math.round(strike.impactTick() * BCConfig.COMBAT_IMPACT_TIMING.get() / speed), 1, ticks - 1);
        combo.step = step;
        combo.ends = now + ticks;
        combo.resumeUntil = 0;
        combo.impactAt = now + impact;
        combo.ticks = ticks;
        combo.impactTick = impact;
        combo.hasImpacted = false;
        combo.buffered = false;
        COMBOS.put(player, combo);
        if (player instanceof RpgNpcEntity npc) npc.onCombatSwing();
        boolean fromDash = player instanceof ServerPlayer serverPlayer && GroundDash.yieldToStrike(serverPlayer);
        pose(player, combo, false);
        CombatEffects.swing(player, combo.style, step);

        if (fromDash || !player.onGround() || player.isPassenger() || player.isInWater()) return;
        double reach = reach(strike);
        List<LivingEntity> targets = targets(player, forward(player), reach + 0.45, strike.halfAngle());
        if (targets.isEmpty()) return;
        Vec3 delta = targets.get(0).position().subtract(player.position()).multiply(1, 0, 1);
        double advance = Math.min(0.30, (delta.horizontalDistance() - 1.35) * 0.31);
        if (advance > 0) {
            player.addDeltaMovement(delta.normalize().scale(advance));
            player.hurtMarked = true;
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        tick(player, selectedStyle(player));
    }

    public static void tickNpc(RpgNpcEntity npc) {
        tick(npc, npc.definition().style());
    }

    private static void tick(LivingEntity player, CombatStyle style) {
        Combo combo = COMBOS.get(player);
        if (combo == null) return;
        long now = player.level().getGameTime();
        if (!canAttack(player) || !combo.matches(player, style)) {
            clear(player);
            return;
        }
        if (!combo.hasImpacted && now >= combo.impactAt) {
            combo.hasImpacted = true;
            strike(player, combo);
        }
        if (now >= combo.ends && combo.buffered) begin(player, combo, combo.step + 1, now);
        else if (now > combo.expires(player)) {
            COMBOS.remove(player);
        }
    }

    private static void strike(LivingEntity player, Combo combo) {
        CombatStyle.Strike strike = combo.style.strike(combo.step);
        Vec3 forward = forward(player);
        List<LivingEntity> targets = targets(player, forward, reach(strike), strike.halfAngle());
        CombatEffects.trace(player, combo.style, combo.step, forward, reach(strike));
        ItemStack weapon = player.getMainHandItem();
        LivingEntity primary = null;
        int limit = combo.style.targetLimit(combo.step);
        for (LivingEntity target : targets) {
            if (!hurt(player, target, combo, strike, weapon)) continue;
            CombatEffects.hit(player, target, combo.style, combo.finisher());
            if (primary == null) primary = target;
            if (--limit == 0) break;
        }
        if (primary != null) {
            if (combo.style == CombatStyle.SWORD && player instanceof Player p) weapon.hurtEnemy(primary, p);
            pose(player, combo, true);
            if (player instanceof ServerPlayer p) {
                SpellUtil.screenFx(p, combo.finisher() ? 2.2f : 0.48f, combo.finisher() ? 7 : 3, 0, 0);
            }
        }
    }

    private static boolean hurt(LivingEntity player, LivingEntity target, Combo combo, CombatStyle.Strike strike, ItemStack weapon) {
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
        float damage = (float) (baseDamage * BCConfig.COMBAT_DAMAGE.get());
        if (damage <= 0) {
            target.invulnerableTime = originalInvulnerability;
            return false;
        }
        Vec3 direction = target.position().subtract(player.position()).multiply(1, 0, 1).normalize();
        if (direction.lengthSqr() < 1.0e-4) direction = forward(player);
        Impact prior = ACTIVE_IMPACT.get();
        boolean landed = false;
        ACTIVE_IMPACT.set(new Impact(target, direction, (float) (strike.knockback() * BCConfig.COMBAT_KNOCKBACK.get())));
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

    private static double reach(CombatStyle.Strike strike) { return strike.reach() * BCConfig.COMBAT_REACH.get(); }

    private static Vec3 forward(LivingEntity player) {
        return Vec3.directionFromRotation(0, player.getYRot());
    }

    private static List<LivingEntity> targets(LivingEntity player, Vec3 forward, double reach, double halfAngle) {
        Vec3 eye = player.getEyePosition();
        double angleLimit = Math.cos(Math.toRadians(halfAngle));
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(reach, 1.25, reach),
                target -> target != player && target.isAlive() && target.isAttackable() && !target.isSpectator()
                        && !player.isAlliedTo(target)
                        && (!(player instanceof RpgNpcEntity npc) || npc.mayFight(target))
                        && (!(player instanceof Player p) || !(target instanceof Player other) || p.canHarmPlayer(other)))
                .stream().filter(target -> {
                    AABB box = target.getBoundingBox();
                    Vec3 closest = new Vec3(Mth.clamp(eye.x, box.minX, box.maxX), Mth.clamp(eye.y, box.minY, box.maxY),
                            Mth.clamp(eye.z, box.minZ, box.maxZ));
                    if (eye.distanceToSqr(closest) > reach * reach || Math.abs(eye.y - closest.y) > 1.45) return false;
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

    public static CombatStyle selectedStyle(Player player) {
        String saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getString(STYLE_KEY);
        for (CombatStyle style : CombatStyle.values()) if (style.id().equals(saved)) return style;
        return CombatStyle.FISTS;
    }

    public static void changeStyle(ServerPlayer player) {
        CombatStyle[] styles = CombatStyle.values();
        CombatStyle style = styles[(selectedStyle(player).ordinal() + 1) % styles.length];
        selectStyle(player, style);
        player.displayClientMessage(Component.translatable("combat.blackclover.selected",
                Component.translatable("combat.blackclover." + style.id())), true);
    }

    public static void selectStyle(ServerPlayer player, CombatStyle style) {
        if (style == selectedStyle(player)) return;
        clear(player);
        var persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putString(STYLE_KEY, style.id());
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        ManaCapability.get(player).ifPresent(data -> data.rpg().markDirty());
        sendStyle(player);
    }

    private static void sendStyle(ServerPlayer player) {
        BCNetwork.sendTo(player, new CombatPosePacket(player.getId(), selectedStyle(player), -2, 0, 0, false));
    }

    private static void pose(LivingEntity player, Combo combo, boolean hit) {
        broadcast(player, new CombatPosePacket(player.getId(), combo.style, combo.step, combo.ticks, combo.impactTick, hit));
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
        Combo old = COMBOS.remove(player);
        if (old != null) broadcast(player, new CombatPosePacket(player.getId(), old.style, -1, 0, 0, false));
    }

    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sendStyle(player);
    }

    @SubscribeEvent public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) COMBOS.remove(player);
    }

    @SubscribeEvent public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) { clear(player); sendStyle(player); }
    }

    @SubscribeEvent public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sendStyle(player);
    }

    private record Impact(LivingEntity target, Vec3 direction, float strength) {}

    private static final class Combo {
        private final CombatStyle style;
        private final Item item;
        private final Map<Integer, DamageSource> lastHits = new HashMap<>();
        private int step;
        private long ends;
        private long resumeUntil;

        private long expires(LivingEntity entity) {
            int grace = entity instanceof RpgNpcEntity && finisher() ? 18 : CHAIN_GRACE_TICKS;
            return Math.max(ends + grace, resumeUntil);
        }
        private long impactAt;
        private int ticks;
        private int impactTick;
        private boolean hasImpacted;
        private boolean buffered;

        private Combo(CombatStyle style, Item item) { this.style = style; this.item = item; }
        private boolean finisher() { return step == CombatStyle.COMBO_LENGTH - 1; }
        private boolean matches(LivingEntity player, CombatStyle selected) {
            return style == selected && item == player.getMainHandItem().getItem() && style.matches(player.getMainHandItem());
        }
    }
}
