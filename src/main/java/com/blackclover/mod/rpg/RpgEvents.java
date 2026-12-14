package com.blackclover.mod.rpg;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.ManaSkin;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.network.BCNetwork;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class RpgEvents {
    private static final Map<ServerPlayer, Movement> MOVEMENT = new WeakHashMap<>();

    private RpgEvents() {}

    static boolean physical(DamageSource source) {
        return (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK))
                && source.getDirectEntity() instanceof LivingEntity;
    }

    static boolean magical(DamageSource source) {
        return source.getEntity() instanceof LivingEntity actor && (source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypeTags.IS_EXPLOSION) && actor == RpgStats.explosionCaster());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void protectNpcBystanders(LivingAttackEvent event) {
        if (!event.getEntity().level().isClientSide && event.getSource().getEntity() instanceof RpgNpcEntity npc
                && !npc.mayFight(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void protectNpcBystandersFromSpellExplosion(ExplosionEvent.Detonate event) {
        if (RpgStats.explosionCaster() instanceof RpgNpcEntity npc
                && event.getExplosion().getIndirectSourceEntity() == npc) {
            event.getAffectedEntities().removeIf(entity -> entity instanceof LivingEntity living && !npc.mayFight(living));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || event.getAmount() <= 0) return;
        double factor = 1;
        DamageSource source = event.getSource();
        if (source.getEntity() instanceof LivingEntity attacker) {
            if (physical(source)) factor += RpgStats.bonus(attacker, RpgStat.STRENGTH);
            if (magical(source)) factor += RpgStats.bonus(attacker, RpgStat.MAGIC);
        }
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            factor *= 1 - RpgStats.bonus(target, RpgStat.RESISTANCE);
        }
        event.setAmount((float) (event.getAmount() * factor));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || event.getAmount() <= 0) return;
        DamageSource source = event.getSource();
        // Apres l'armure, la resistance et l'endurance des PNJ : la peau de mana paie une part de ce qui reste.
        event.setAmount(ManaSkin.absorb(target, source, event.getAmount()));
        float damage = Math.min(target.getHealth(), event.getAmount());
        if (source.getEntity() instanceof ServerPlayer player && RpgProgression.eligible(player)
                && RpgProgression.fighter(target, player)) {
            ManaCapability.get(player).ifPresent(data -> {
                long tick = player.level().getGameTime();
                boolean rewarded = RpgProgression.rewardsAllowed(target);
                if (target instanceof RpgNpcEntity npc && npc.provokedBy(player) && rewarded) {
                    RpgDiplomacy.onProvoked(npc, player, data.rpg());
                }
                if (!rewarded) return;
                if (physical(source)) {
                    data.rpg().recordPhysical(damage);
                    data.rpg().train(RpgStat.STRENGTH, tick);
                }
                if (magical(source)) data.rpg().recordEffective(tick);
                data.rpg().train(RpgStat.VITALITY, tick);
            });
        }
        if (target instanceof ServerPlayer player && RpgProgression.eligible(player)
                && source.getEntity() instanceof LivingEntity attacker && RpgProgression.fighter(attacker, player)
                && RpgProgression.rewardsAllowed(attacker)) {
            ManaCapability.get(player).ifPresent(data -> {
                long tick = player.level().getGameTime();
                data.rpg().train(RpgStat.VITALITY, tick);
                data.rpg().train(RpgStat.RESISTANCE, tick);
            });
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity defeated = event.getEntity();
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || defeated.level().isClientSide
                || !RpgProgression.eligible(player) || defeated.is(player) || !RpgProgression.fighter(defeated, player)
                || !RpgProgression.rewardsAllowed(defeated)) return;
        ManaCapability.get(player).ifPresent(data -> {
            if (defeated.getPersistentData().getBoolean("BlackCloverVictoryAwarded")) return;
            defeated.getPersistentData().putBoolean("BlackCloverVictoryAwarded", true);
            if (defeated instanceof RpgNpcEntity npc) {
                RpgDiplomacy.onVictory(npc, data.rpg());
                RpgProgression.victory(player, data, npc, npc.definition().level(), npc.definition().rank());
            } else {
                int difficulty = Math.max(1, Math.round(defeated.getMaxHealth() / 5));
                RpgProgression.victory(player, data, defeated, difficulty, RpgRank.CIVIL);
            }
        });
    }

    @SubscribeEvent
    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !RpgProgression.eligible(player)
                || event.getAdvancement().getDisplay() == null) return;
        var id = event.getAdvancement().getId();
        if (id.getNamespace().equals(BlackClover.MODID) && (id.getPath().startsWith("rpg/") || id.getPath().startsWith("story/"))) return;
        ManaCapability.get(player).ifPresent(data -> {
            if (data.rpg().reward(id.toString())) RpgProgression.grantExperience(player, data, RpgConfig.ADVANCEMENT_XP.get());
        });
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) ManaCapability.get(player).ifPresent(data -> {
            RpgProgression.refresh(player, data);
            RpgProgression.syncAdvancements(player, data.rpg());
            BCNetwork.syncRpg(player, data);
        });
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        MOVEMENT.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0) return;
        ManaData data = ManaCapability.get(player).orElse(null);
        if (data == null) return;
        if (RpgProgression.eligible(player) && player.isAlive()) {
            sampleMovement(player, data.rpg());
            if (player.tickCount % 100 == 0) player.level().getBiome(player.blockPosition()).unwrapKey()
                    .ifPresent(key -> data.rpg().explore(key.location().toString()));
        }
        if (data.rpg().dirty()) {
            RpgProgression.refresh(player, data);
            BCNetwork.syncRpg(player, data);
        }
    }

    private static void sampleMovement(ServerPlayer player, RpgProfile profile) {
        if (!player.isSprinting() || !player.onGround() || player.isPassenger() || player.isInWater()
                || player.getAbilities().flying) {
            MOVEMENT.remove(player);
            return;
        }
        Vec3 position = player.position();
        Movement previous = MOVEMENT.get(player);
        if (previous == null || previous.dimension() != player.level().dimension()) {
            MOVEMENT.put(player, new Movement(player.level().dimension(), position, position, 0));
            return;
        }
        double distance = position.subtract(previous.sample()).horizontalDistance();
        int streak = distance >= 1.5 && distance <= 11 ? previous.streak() + 1 : 0;
        Vec3 anchor = streak == 0 ? position : previous.anchor();
        if (streak >= 3 && position.subtract(anchor).horizontalDistance() >= 12) {
            profile.train(RpgStat.AGILITY, player.level().getGameTime());
            anchor = position;
            streak = 0;
        }
        MOVEMENT.put(player, new Movement(previous.dimension(), position, anchor, streak));
    }

    private record Movement(ResourceKey<Level> dimension, Vec3 sample, Vec3 anchor, int streak) {}
}
