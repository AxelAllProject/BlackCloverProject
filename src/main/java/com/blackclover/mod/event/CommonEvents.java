package com.blackclover.mod.event;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.command.BCCommands;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.rpg.RpgStats;
import com.blackclover.mod.rpg.RpgProgression;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class CommonEvents {
    private CommonEvents() {}

    @SubscribeEvent
    public static void attachCaps(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player && !event.getObject().getCapability(ManaCapability.MANA).isPresent()) {
            event.addCapability(ManaCapability.KEY, new ManaCapability.Provider());
        }
    }

    /** Conserve les donnees magiques apres la mort ou le retour de l'End. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        event.getOriginal().reviveCaps();
        ManaCapability.get(event.getOriginal()).ifPresent(old ->
                ManaCapability.get(event.getEntity()).ifPresent(now -> {
                    now.copyFrom(old);
                    if (event.isWasDeath()) now.setMana(now.maxMana() * 0.5f);
                }));
        event.getOriginal().invalidateCaps();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) { sync(event.getEntity()); }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) com.blackclover.mod.magic.GrimoireFamiliars.remove(sp);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) { sync(event.getEntity()); }

    @SubscribeEvent
    public static void onChangeDim(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ManaCapability.get(player).ifPresent(ManaData::cancelCharge);
        }
        sync(event.getEntity());
    }

    private static void sync(Player player) {
        if (player instanceof ServerPlayer sp) {
            RpgStats.applyAttributes(sp);
            ManaCapability.get(sp).ifPresent(d -> BCNetwork.syncMana(sp, d));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        ManaData data = ManaCapability.get(player).orElse(null);
        if (data == null) return;

        if (player.tickCount % 20 == 0) {
            RpgStats.applyAttributes(player);
            data.setMana(data.mana());
        }
        MagicAttribute attribute = data.attribute();
        if (attribute != null && data.mana() < data.maxMana() && !data.isCharging()
                && !data.regenBlocked(player.level().getGameTime())) {
            double perSecond = BCConfig.MANA_REGEN_PER_SECOND.get() + BCConfig.MANA_REGEN_PER_LEVEL.get() * (data.level() - 1);
            data.addMana((float) (perSecond / 20.0));
        }
        SpellCaster.tickCharge(player, data);
        if (attribute != null) attribute.onPlayerTick(player, data);
        if (player.tickCount % 10 == 0) com.blackclover.mod.magic.GrimoireFamiliars.update(player, data);

        if (data.isDirty() && player.tickCount % 5 == 0) {
            BCNetwork.syncMana(player, data);
        }
    }

    /**
     * Mana Reinforcement : les coups au corps a corps d'un mage sont renforces par son mana.
     * Ils coutent un peu de mana, infligent des degats bonus et declenchent le hook de l'attribut.
     */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        // Uniquement les vrais coups au corps a corps (pas les projectiles ni les degats des sorts)
        if (event.getSource().getDirectEntity() != player
                || !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) return;
        ManaData data = ManaCapability.get(player).orElse(null);
        if (data == null) return;
        MagicAttribute attr = data.attribute();
        if (attr == null) return;
        int cost = BCConfig.REINFORCEMENT_COST.get();
        if (!player.isCreative() && data.mana() < cost) return;
        if (!player.isCreative()) {
            data.addMana(-cost);
            RpgProgression.manaSpent(player, data, cost);
        }

        float bonus = (float) (BCConfig.REINFORCEMENT_DAMAGE.get() * (1 + 0.03 * (data.level() - 1)));
        float before = event.getAmount();
        event.setAmount(before + bonus);
        LivingEntity target = event.getEntity();
        attr.onReinforcedHit(player, target, data);
        player.serverLevel().sendParticles(ParticleTypes.ENCHANTED_HIT,
                target.getX(), target.getY(0.6), target.getZ(), 8, 0.3, 0.3, 0.3, 0.2);
        BlackClover.LOGGER.debug("[Diag] Mana Reinforcement : {} -> {} ({} degats -> {})",
                player.getGameProfile().getName(), target.getName().getString(), before, event.getAmount());
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        BCCommands.register(event.getDispatcher());
    }
}
