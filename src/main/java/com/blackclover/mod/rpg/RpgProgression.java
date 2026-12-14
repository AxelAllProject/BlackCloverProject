package com.blackclover.mod.rpg;

import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.entity.RpgNpcEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

import java.util.Arrays;
import java.util.List;

public final class RpgProgression {
    private RpgProgression() {}

    static boolean eligible(ServerPlayer player) {
        return !player.isCreative() && !player.isSpectator();
    }

    static boolean fighter(LivingEntity entity, ServerPlayer player) {
        return entity instanceof Enemy || entity instanceof RpgNpcEntity || entity instanceof Mob mob && mob.getTarget() == player;
    }

    static boolean rewardsAllowed(LivingEntity entity) {
        return !(entity instanceof RpgNpcEntity npc) || !npc.manuallySpawned() || RpgConfig.MANUAL_NPC_REWARDS.get();
    }

    public static void manaSpent(ServerPlayer player, ManaData data, int amount) {
        if (amount > 0 && eligible(player)) data.rpg().train(RpgStat.MANA, player.level().getGameTime());
    }

    public static void effectiveMagic(ServerPlayer player) {
        if (!eligible(player)) return;
        ManaCapability.get(player).ifPresent(data -> data.rpg().recordEffective(player.level().getGameTime()));
    }

    public static void effectiveMagic(ServerPlayer player, LivingEntity target) {
        if (!eligible(player) || !fighter(target, player)) return;
        ManaCapability.get(player).ifPresent(data -> {
            if (rewardsAllowed(target)) data.rpg().recordEffective(player.level().getGameTime());
            if (target instanceof RpgNpcEntity npc && npc.provokedBy(player)) {
                if (rewardsAllowed(target)) RpgDiplomacy.onProvoked(npc, player, data.rpg());
            }
        });
    }

    static void victory(ServerPlayer player, ManaData data, LivingEntity defeated, int opponentLevel, RpgRank rank) {
        boolean stronger = opponentLevel >= data.level() + 3;
        data.rpg().recordVictory(stronger, rank);
        if (defeated instanceof RpgNpcEntity npc) data.rpg().recordNpc(npc.definition());
        int xp = RpgConfig.COMBAT_XP.get();
        if (xp != 0) {
            int difficulty = (int) Math.min(80, defeated.getMaxHealth() * .65);
            int challenge = Math.min(140, opponentLevel * 3);
            int pacing = (data.level() - 1) * RpgConfig.COMBAT_XP_PER_LEVEL.get();
            int gap = RpgConfig.TRIVIAL_VICTORY_GAP.get();
            int earned = gap > 0 && data.level() - opponentLevel >= gap ? Math.max(1, (xp + difficulty + challenge) / 3)
                    : xp + difficulty + challenge + pacing + (stronger ? xp : 0);
            grantExperience(player, data, earned);
        }
        refresh(player, data);
    }

    /** Single entry for reward producers, including future mission handlers. */
    public static void grantExperience(ServerPlayer player, ManaData data, int amount) {
        if (data.addXp(amount)) {
            player.displayClientMessage(Component.translatable("message.blackclover.level_up", data.level())
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, .8f, 1.2f);
        }
    }

    public static void refresh(ServerPlayer player, ManaData data) {
        RpgProfile profile = data.rpg();
        boolean changed;
        do {
            changed = false;
            for (RpgAchievement achievement : RpgAchievement.values()) {
                if (achievement.progress(profile, data.level()) < achievement.goal() || !profile.reward(achievement.id())) continue;
                grantExperience(player, data, achievement.experience);
                profile.grantPoints(achievement.points);
                awardAdvancement(player, achievement.advancementId());
                changed = true;
            }
            changed |= StoryLine.refresh(player, data);
            RpgRank next = nextRank(profile);
            if (next == null || data.level() < next.level()
                    || !requirements(profile, next).stream().allMatch(profile::rewarded)) continue;
            promote(player, profile, next);
            changed = true;
        } while (changed);
    }

    /**
     * Prochain grade du joueur. Sans personnage canonique, la piste des chevaliers. Avec un personnage qui a sa fiche
     * de PNJ (Julius, Patry, Yami, Lucifero), la piste est coupee a son grade canonique, qui la termine : Yami finit
     * Capitaine, Patry Legendaire, Julius Empereur-Mage, Lucifero Demon supreme apres l'Empereur-Mage.
     */
    public static RpgRank nextRank(RpgProfile profile) {
        RpgRank next = profile.rank().next();
        RpgNpcDefinition canon = RpgCharacters.canon(profile.character());
        if (canon == null) return next;
        RpgRank peak = canon.rank();
        if (profile.rank().atLeast(peak)) return null;
        return next == null || next.power() >= peak.power() ? peak : next;
    }

    /** Exploits demandes pour ce grade : tous pour le grade canonique du personnage, ceux de la fiche sinon. */
    public static List<String> requirements(RpgProfile profile, RpgRank next) {
        RpgNpcDefinition canon = RpgCharacters.canon(profile.character());
        if (canon != null && next == canon.rank()) {
            return Arrays.stream(RpgAchievement.values()).map(RpgAchievement::id).toList();
        }
        return List.copyOf(next.requirements());
    }

    private static void promote(ServerPlayer player, RpgProfile profile, RpgRank next) {
        profile.promote(next);
        RpgStats.applyAttributes(player);
        player.displayClientMessage(Component.translatable("rpg.blackclover.promotion", next.label())
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                SoundSource.PLAYERS, .75f, 1.15f);
        SpellUtil.screenFx(player, 0, 14, .16f, 0);
    }

    /** Commande de test : fixe le rang sans passer par le niveau ni les exploits. */
    public static void forceRank(ServerPlayer player, ManaData data, RpgRank rank) {
        data.rpg().promote(rank);
        RpgStats.applyAttributes(player);
    }

    public static void syncAdvancements(ServerPlayer player, RpgProfile profile) {
        for (RpgAchievement achievement : RpgAchievement.values()) {
            if (profile.rewarded(achievement.id())) awardAdvancement(player, achievement.advancementId());
        }
        for (StoryQuest quest : StoryQuest.values()) {
            if (profile.rewarded(quest.rewardId())) awardAdvancement(player, quest.advancementId());
        }
        if (profile.created()) awardAdvancement(player, StoryLine.ROOT);
    }

    static void awardAdvancement(ServerPlayer player, net.minecraft.resources.ResourceLocation id) {
        Advancement advancement = player.server.getAdvancements().getAdvancement(id);
        if (advancement != null) player.getAdvancements().award(advancement, "earned");
    }
}
