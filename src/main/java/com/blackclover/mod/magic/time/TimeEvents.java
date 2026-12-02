package com.blackclover.mod.magic.time;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.rpg.RpgStats;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.spells.AcceleratedAgingSpell;
import com.blackclover.mod.magic.time.spells.GrigoraReturnSpell;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class TimeEvents {
    public static final int RESURRECTION_COOLDOWN = 12000; // 10 minutes

    private TimeEvents() {}

    private static boolean isTimeMage(ServerPlayer p) {
        ManaData d = ManaCapability.get(p).orElse(null);
        return d != null && MagicAttributes.TIME.id().equals(d.attributeId());
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        AcceleratedAgingSpell.tickAll(event.getServer());
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level) TimeOffense.tick(level);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            TimeOffense.unload(level);
            BlockHistory.unload(level);
        }
    }

    /** Chrono Stasis Grigora : les attaques visant Julius sont prevues et figees. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isTimeMage(player)
                || com.blackclover.mod.combat.CombatEvasion.isUnavoidable()) return;
        TimeState state = TimeState.of(player.getUUID());
        if (player.level().getGameTime() >= state.grigoraUntil) return;

        Entity direct = event.getSource().getDirectEntity();
        if (direct instanceof Projectile p && p.getOwner() != player) {
            GrigoraReturnSpell.catchProjectile(player, p);
            event.setCanceled(true);
            return;
        }
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof LivingEntity l && attacker == direct && l.distanceTo(player) <= GrigoraReturnSpell.RANGE) {
            ManaData data = ManaCapability.get(player).orElse(null);
            if (data == null || (!player.isCreative() && data.mana() < GrigoraReturnSpell.MELEE_MANA_COST)) return;
            if (!player.isCreative()) data.addMana(-GrigoraReturnSpell.MELEE_MANA_COST);
            int real = TimeStop.freeze(l, GrigoraReturnSpell.MELEE_FREEZE_TICKS, player);
            if (real > 0) {
                TimeEffectEntity.spawn(player.serverLevel(), TimeEffectEntity.Kind.STASIS_SPHERE, l.getX(), l.getY(), l.getZ(),
                        Math.max(l.getBbWidth(), l.getBbHeight()) * 0.7f + 0.35f, real).attachTo(l, l.getBbHeight() / 2f);
            }
            SpellUtil.sound(player.serverLevel(), player.position(), SoundEvents.AMETHYST_BLOCK_HIT, 1f, 1.5f);
            event.setCanceled(true);
        }
    }

    /** Acceleration temporelle : coups plus forts, et la cible n'a pas le temps de recuperer entre deux coups. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (event.getSource().getDirectEntity() != player || !isTimeMage(player)
                || !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) return;
        TimeState state = TimeState.of(player.getUUID());
        if (player.level().getGameTime() >= state.accelerationUntil) return;
        event.setAmount(event.getAmount() * 1.5f);
        event.getEntity().invulnerableTime = 0;
        player.serverLevel().sendParticles(ModParticles.TIME_STREAK.get(), event.getEntity().getX(), event.getEntity().getY(0.6),
                event.getEntity().getZ(), 6, 0.3, 0.3, 0.3, 0.3);
    }

    /** Impact d'un projectile renvoye par le Renvoi accelere : onde de choc. */
    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        Projectile p = event.getProjectile();
        if (p.level().isClientSide) return;
        CompoundTag tag = p.getPersistentData();
        if (!tag.contains(GrigoraReturnSpell.TAG_POWER)) return;
        float power = tag.getFloat(GrigoraReturnSpell.TAG_POWER);
        tag.remove(GrigoraReturnSpell.TAG_POWER);
        ServerLevel level = (ServerLevel) p.level();
        ServerPlayer caster = tag.hasUUID(GrigoraReturnSpell.TAG_BY) ? level.getServer().getPlayerList().getPlayer(tag.getUUID(GrigoraReturnSpell.TAG_BY)) : null;
        Vec3 at = event.getRayTraceResult().getLocation();
        LivingEntity owner = caster != null ? caster : p.getOwner() instanceof LivingEntity living ? living : null;
        // L'onde de choc ne casse rien elle-meme : le cratere passe par Destruction (sans loot, restaurable).
        Level.ExplosionInteraction mode = Level.ExplosionInteraction.NONE;
        if (owner == null) level.explode(p, at.x, at.y, at.z, power, false, mode);
        else RpgStats.spellExplosion(owner,
                () -> level.explode(caster == null ? p : caster, at.x, at.y, at.z, power, false, mode));
        if (owner != null) {
            Destruction.crater(level, owner, BlockPos.containing(at.x, at.y + 0.12, at.z),
                    power * 2.2 * BCConfig.DESTRUCTION_SCALE.get(), power * 1.3 * BCConfig.DESTRUCTION_SCALE.get(),
                    BCConfig.impact(BCConfig.Attack.BLAST).blockResistance().get());
        }
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.CHRONO_IMPACT, at.x, at.y, at.z, power + 1f, 18);
        level.sendParticles(ModParticles.TIME_SPARK.get(), at.x, at.y, at.z, 30, 0.8, 0.8, 0.8, 0);
        SpellUtil.screenFx(level, at, 24, 1.5f, 10, 0.15f, 3);
        BlackClover.LOGGER.info("[Diag] Renvoi accelere : impact a {} puissance {}", at, String.format("%.1f", power));
    }

    /**
     * Resurrection temporelle [LORE] — ch. 214 : Julius revient a la vie grace au temps stocke dans son tatouage.
     * Si la jauge de Temps stocke est pleine au moment de la mort, elle est videe et Julius se releve.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isTimeMage(player)) return;
        ManaData data = ManaCapability.get(player).orElse(null);
        if (data == null || data.storedTime() < ManaData.MAX_STORED_TIME) return;
        TimeState state = TimeState.of(player.getUUID());
        long now = player.level().getGameTime();
        if (now < state.resurrectionReadyAt) return;

        event.setCanceled(true);
        state.resurrectionReadyAt = now + RESURRECTION_COOLDOWN;
        data.setStoredTime(0);
        player.setHealth(player.getMaxHealth() * 0.3f);
        player.clearFire();
        List<MobEffectInstance> bad = new ArrayList<>();
        for (MobEffectInstance e : player.getActiveEffects()) if (e.getEffect().getCategory() == MobEffectCategory.HARMFUL) bad.add(e);
        for (MobEffectInstance e : bad) player.removeEffect(e.getEffect());
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 4));
        BCNetwork.syncMana(player, data);

        ServerLevel level = player.serverLevel();
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.REVERSAL_DIAL, player.getX(), player.getY(), player.getZ(), 2.5f, 60).attachTo(player, 1f);
        level.sendParticles(ModParticles.TIME_SPARK.get(), player.getX(), player.getY(1), player.getZ(), 80, 1, 1, 1, 0);
        SpellUtil.sound(level, player.position(), SoundEvents.TOTEM_USE, 1f, 0.7f);
        SpellUtil.sound(level, player.position(), SoundEvents.BELL_BLOCK, 1.5f, 0.5f);
        SpellUtil.screenFx(player, 2f, 15, 0.7f, 4);
        player.displayClientMessage(Component.translatable("message.blackclover.resurrection").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        TimeState.remove(event.getEntity().getUUID());
    }
}
