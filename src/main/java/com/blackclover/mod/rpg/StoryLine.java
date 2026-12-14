package com.blackclover.mod.rpg;

import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.rpg.RpgKingdom.Relation;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Avancee d'un joueur dans l'histoire, et ce qu'elle change : statistiques, capacites, hostilites, apparitions. */
public final class StoryLine {
    static final ResourceLocation ROOT = ResourceLocation.fromNamespaceAndPath("blackclover", "story/root");
    public static final String DEVILS = "underworld_devils";
    /** Factions nees de la colere des elfes. Des humains les servent aussi : voir {@link #elf}. */
    private static final Set<String> ELVEN_CAUSE = Set.of("eye_of_the_midnight_sun", "elf_apostles");

    private StoryLine() {}

    /** Sert la cause des elfes, elfe ou humain : il vit a Clover sans en defendre le royaume. */
    public static boolean elvenCause(RpgNpcDefinition npc) { return ELVEN_CAUSE.contains(npc.faction()); }

    /** Un vrai elfe. Les mages humains de l'Oeil n'ont pas ete trompes par Zagred : eux ne deviennent pas des allies. */
    public static boolean elf(RpgNpcDefinition npc) { return elvenCause(npc) && npc.race() == RpgRace.ELF; }

    /**
     * Chapitre termine. Il le reste pour toujours : un exploit qu'une mise a jour y ajoute se rattrape ({@link #asked})
     * sans rouvrir le chapitre, sinon le joueur perdrait son chapitre en cours, la Peau de mana et la paix des elfes.
     */
    public static boolean completed(RpgProfile profile, StoryChapter chapter) {
        return chapter.open() && (profile.finished(chapter) || earned(profile, chapter));
    }

    private static boolean earned(RpgProfile profile, StoryChapter chapter) {
        return chapter.quests().stream().allMatch(quest -> profile.rewarded(quest.rewardId()));
    }

    /** Termine avant que les chapitres finis soient enregistres : sans compter les exploits arrives depuis. */
    static boolean finishedBefore(RpgProfile profile, StoryChapter chapter) {
        return chapter.open() && chapter.quests().stream().allMatch(quest -> quest.addedLater() || profile.rewarded(quest.rewardId()));
    }

    /** Exploits a obtenir maintenant : ceux du chapitre en cours, et ceux ajoutes depuis a un chapitre deja termine. */
    public static List<StoryQuest> asked(RpgProfile profile) {
        StoryCamp camp = StoryCamp.of(profile);
        if (camp == null) return List.of();
        List<StoryQuest> asked = new ArrayList<>();
        for (StoryChapter chapter : StoryChapter.of(camp)) {
            boolean done = completed(profile, chapter);
            if (chapter.open()) chapter.quests().stream().filter(quest -> !profile.rewarded(quest.rewardId())).forEach(asked::add);
            if (!done) break;
        }
        return asked;
    }

    /** Premier chapitre non termine du camp, ferme compris ; null sans personnage ou une fois l'histoire finie. */
    public static StoryChapter current(RpgProfile profile) {
        StoryCamp camp = StoryCamp.of(profile);
        if (camp == null) return null;
        for (StoryChapter chapter : StoryChapter.of(camp)) if (!completed(profile, chapter)) return chapter;
        return null;
    }

    /** Capacite ouverte par un chapitre termine, ou accordee par {@code /blackclover unlock}. */
    public static boolean unlocked(RpgProfile profile, StoryUnlock unlock) {
        if (profile.granted(unlock)) return true;
        StoryCamp camp = StoryCamp.of(profile);
        if (camp == null) return false;
        for (StoryChapter chapter : StoryChapter.of(camp)) {
            if (!completed(profile, chapter)) return false;
            if (chapter.unlocks().contains(unlock)) return true;
        }
        return false;
    }

    /** Part de la ligne d'histoire deja parcourue par ce camp, de 0 a 1. */
    public static double share(RpgProfile profile) {
        StoryCamp camp = StoryCamp.of(profile);
        if (camp == null) return 0;
        double share = 0;
        for (StoryQuest quest : StoryQuest.values()) {
            if (quest.chapter().camp() == camp && profile.rewarded(quest.rewardId())) share += quest.share();
        }
        return share;
    }

    static double bonus(RpgProfile profile, RpgStat stat) { return profile.storyShare() * RpgConfig.storyBonus(stat); }

    /** Accorde les exploits atteints parmi ceux demandes. Renvoie vrai si quelque chose a change. */
    static boolean refresh(ServerPlayer player, ManaData data) {
        RpgProfile profile = data.rpg();
        StoryChapter chapter = current(profile);
        boolean changed = false;
        for (StoryQuest quest : asked(profile)) {
            if (quest.objective().progress(profile, data.level()) < quest.objective().goal()) continue;
            changed |= grant(player, data, quest);
        }
        if (chapter != null && chapter.open() && earned(profile, chapter)) {
            profile.finish(chapter);
            if (changed) announce(player, chapter);
        }
        return changed;
    }

    private static boolean grant(ServerPlayer player, ManaData data, StoryQuest quest) {
        if (!data.rpg().reward(quest.rewardId())) return false;
        data.rpg().grantFame(quest.fame());
        RpgProgression.grantExperience(player, data, quest.experience());
        RpgProgression.awardAdvancement(player, quest.advancementId());
        RpgStats.applyAttributes(player);
        return true;
    }

    private static void announce(ServerPlayer player, StoryChapter chapter) {
        player.displayClientMessage(Component.translatable("rpg.blackclover.chapter_done", chapter.number(), chapter.title())
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        var magic = SpellUtil.attributeOf(player);
        for (StoryUnlock unlock : chapter.unlocks()) {
            if (!unlock.concerns(magic == null ? null : magic.id())) continue;
            player.displayClientMessage(Component.translatable("rpg.blackclover.unlocked",
                    Component.translatable("rpg.blackclover.unlock." + unlock.id())).withStyle(ChatFormatting.AQUA), false);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, .9f, 1);
        SpellUtil.screenFx(player, 0, 18, .2f, 0);
    }

    /** Commande d'essai : termine le chapitre en cours. Faux si l'histoire est finie ou si le chapitre est ferme. */
    public static boolean completeCurrent(ServerPlayer player, ManaData data) {
        StoryChapter chapter = current(data.rpg());
        if (chapter == null || !chapter.open()) return false;
        for (StoryQuest quest : chapter.quests()) grant(player, data, quest);
        data.rpg().finish(chapter);
        announce(player, chapter);
        return true;
    }

    /** L'histoire demande-t-elle encore de vaincre ce PNJ ? */
    public static boolean hunted(RpgProfile profile, RpgNpcDefinition npc) {
        return asked(profile).stream().anyMatch(quest -> quest.objective().hunts(npc));
    }

    /**
     * L'histoire demande-t-elle ce PNJ par son nom, a ce niveau ? Lui seul vient sans attendre le niveau minimal de sa
     * fiche ; l'exploit peut fixer le sien ({@link StoryObjective#boss}), pour qu'un debutant ait le temps de s'equiper.
     */
    public static boolean named(RpgProfile profile, int level, RpgNpcDefinition npc) {
        return npc.spawn().unique().get() && asked(profile).stream()
                .anyMatch(quest -> quest.objective().hunts(npc) && level >= quest.objective().fromLevel());
    }

    /**
     * Relation imposee par l'histoire, avant la reputation et la diplomatie ; null quand elle n'a rien a dire.
     * Les elfes sont hostiles aux chevaliers jusqu'a la chute du demon qui les a trompes, puis allies ; les humains qui
     * les servaient restent hostiles. Un joueur elfe n'est attaque ni par les uns ni par les autres. Les demons sont
     * hostiles aux chevaliers et laissent passer les leurs. La cible d'un chapitre se defend toujours.
     */
    public static Relation relation(RpgProfile profile, RpgNpcDefinition npc) {
        StoryCamp camp = StoryCamp.of(profile);
        if (camp == null) return null;
        if (hunted(profile, npc)) return Relation.HOSTILE;
        if (elvenCause(npc)) return elvenRelation(npc, camp, profile.race(), completed(profile, StoryChapter.ELVES));
        if (npc.faction().equals(DEVILS)) return camp == StoryCamp.ABYSS ? Relation.NEUTRAL : Relation.HOSTILE;
        return null;
    }

    /** @param deceiverSlain le demon qui a trompe les elfes est tombe (chapitre 9 termine) */
    public static Relation elvenRelation(RpgNpcDefinition npc, StoryCamp camp, RpgRace race, boolean deceiverSlain) {
        if (camp == StoryCamp.ABYSS) return Relation.HOSTILE;
        if (elf(npc) && deceiverSlain) return Relation.ALLIED;
        return race == RpgRace.ELF ? Relation.NEUTRAL : Relation.HOSTILE;
    }

    /** Chance d'apparition pres de ce joueur : plus forte pour les cibles du chapitre, et avec la renommee pour les ennemis. */
    public static double spawnChance(RpgProfile profile, RpgNpcDefinition npc) {
        double chance = npc.spawn().chance().get();
        if (hunted(profile, npc)) {
            chance = Math.max(chance * RpgConfig.QUEST_SPAWN_FACTOR.get(), RpgConfig.QUEST_SPAWN_MINIMUM.get());
        } else if (!npc.spawn().unique().get() && profile.kingdom() != null
                && npc.kingdom().relationTo(profile.kingdom()) == Relation.HOSTILE) {
            chance *= 1 + StoryFame.tier(profile.fame()) * RpgConfig.FAME_SPAWN_PER_TIER.get();
        }
        return Math.min(1, chance);
    }
}
