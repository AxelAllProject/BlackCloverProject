package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.NamedMageEntity;
import com.blackclover.mod.entity.ai.NpcEndurance;
import com.blackclover.mod.rpg.RpgCharacters;
import com.blackclover.mod.rpg.RpgIdentity;
import com.blackclover.mod.rpg.RpgKingdom;
import com.blackclover.mod.rpg.RpgProgression;
import com.blackclover.mod.rpg.RpgRace;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.StoryLine;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.util.List;
import java.util.UUID;

/**
 * Duel mesure entre un premier boss et un joueur simule. Le joueur a le niveau, le grade et les chapitres d'un joueur
 * arrive la ; il marche, frappe et, s'il est attentif, sort des zones annoncees apres un temps de reaction humain. Il
 * ne lance aucun sort, ne garde pas, ne mange pas : un vrai joueur fait mieux. Les manches sont journalisees.
 */
final class BossDuel {
    /** Ce que le joueur apporte : niveau, grade, chapitres termines, equipement, et s'il evite les annonces. */
    record Challenger(int level, RpgRank rank, int chapters, List<Item> armor, Item weapon, boolean careful) {}

    /** Ticks entre l'annonce et le premier pas : un joueur ne reagit pas dans l'instant. */
    private static final int REACTION = 7;

    private final GameTestHelper h;
    private final Fighter player;
    private final NamedMageEntity boss;
    private final Challenger challenger;
    private final long start;

    BossDuel(GameTestHelper h, EntityType<NamedMageEntity> type, Challenger challenger) {
        this.h = h;
        this.challenger = challenger;
        start = h.getTick();
        player = new Fighter(h.getLevel(), challenger);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        prepare(h, player, challenger);
        h.getLevel().addFreshEntity(player);
        boss = h.spawn(type, new BlockPos(4, 2, 7));
        boss.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(boss.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        NpcEndurance.enableForTest(boss);
        boss.setHealth(boss.getMaxHealth());
        boss.setTarget(player);
    }

    static void prepare(GameTestHelper h, ServerPlayer player, Challenger challenger) {
        ManaData data = ManaCapability.get(player).orElseThrow();
        h.assertTrue(RpgIdentity.create(player, data, RpgCharacters.JULIUS.id(), RpgRace.HUMAN, RpgKingdom.CLOVER, CombatStyle.FISTS), "Create");
        for (int i = 0; i < challenger.chapters; i++) h.assertTrue(StoryLine.completeCurrent(player, data), "Chapter " + i);
        data.setLevel(challenger.level);
        RpgProgression.forceRank(player, data, challenger.rank);
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < challenger.armor.size(); i++) player.setItemSlot(slots[i], new ItemStack(challenger.armor.get(i)));
        player.getInventory().selected = 8; // La creation a pose le grimoire dans la premiere case.
        if (challenger.weapon != null) {
            player.getInventory().setItem(8, new ItemStack(challenger.weapon));
            CombatEngine.selectStyle(player, CombatStyle.SWORD);
        }
        // Le joueur simule ne passe pas par LivingEntity.tick, qui applique d'habitude les bonus de l'equipement.
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            player.getAttributes().addTransientAttributeModifiers(player.getItemBySlot(slot).getAttributeModifiers(slot));
        }
        player.setHealth(player.getMaxHealth());
    }

    /** Vrai si le joueur gagne, faux s'il tombe, null tant que le duel dure. */
    Boolean tick() {
        player.fight(boss);
        boolean won = !boss.isAlive();
        if (!won && player.isAlive()) return null;
        BlackClover.LOGGER.info("Duel {}: level {} {} {} after {} ticks, player {}/{}, boss {}/{}", boss.definition().id(), challenger.level,
                challenger.careful ? "careful" : "careless", won ? "won" : "lost", h.getTick() - start,
                Math.round(player.getHealth()), Math.round(player.getMaxHealth()), Math.round(boss.getHealth()), Math.round(boss.getMaxHealth()));
        boss.discard();
        player.discard();
        return won;
    }

    /** Victoires du joueur, et part moyenne de ses points de vie en fin de manche. */
    record Score(int wins, int rounds, float left) {
        @Override public String toString() { return wins + " of " + rounds + ", " + Math.round(left * 100) + " % health left"; }
    }

    /**
     * Enchaine {@code rounds} manches dans l'arene du test. L'IA tire au sort : d'une serie a l'autre le nombre de
     * victoires varie beaucoup. Les verdicts portent donc des bornes larges ; les vraies mesures sont dans le journal.
     */
    static void series(GameTestHelper h, EntityType<NamedMageEntity> type, Challenger challenger, int rounds, java.util.function.Consumer<Score> verdict) {
        CombatTempoTests.encloseArena(h);
        BossDuel[] duel = {new BossDuel(h, type, challenger)};
        int[] score = new int[2];
        float[] left = {0};
        h.onEachTick(() -> {
            if (duel[0] == null) return;
            Boolean won = duel[0].tick();
            if (won == null) return;
            score[won ? 0 : 1]++;
            left[0] += Math.max(0, duel[0].player.getHealth() / duel[0].player.getMaxHealth());
            duel[0] = score[0] + score[1] < rounds ? new BossDuel(h, type, challenger) : null;
        });
        h.succeedWhen(() -> {
            h.assertTrue(score[0] + score[1] == rounds, "Still fighting: " + score[0] + " won, " + score[1] + " lost");
            verdict.accept(new Score(score[0], rounds, left[0] / rounds));
        });
    }

    /** Joueur vulnerable pilote par le test : le FakePlayer de Forge n'encaisse rien et ne bouge pas. */
    static final class Fighter extends FakePlayer {
        private final Challenger challenger;
        private int clicks;

        Fighter(ServerLevel level, Challenger challenger) {
            super(level, new GameProfile(UUID.randomUUID(), "Challenger"));
            this.challenger = challenger;
            ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, this, 0, "f_8921_");
        }

        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }
        @Override public void tick() {}

        void fight(NamedMageEntity foe) {
            if (!isAlive()) return;
            baseTick();
            if (invulnerableTime > 0) invulnerableTime--;
            // La fin des effets (mana scelle, entraves) est comptee par baseTick.
            Vec3 drift = getDeltaMovement(), step = Vec3.ZERO;
            if (foe.isAlive() && !CombatEngine.isStunned(this)) {
                // Vitesse de course d'un joueur : 2,8 fois son attribut, entraves comprises.
                double speed = getAttributeValue(Attributes.MOVEMENT_SPEED) * 2.8;
                lookAt(EntityAnchorArgument.Anchor.EYES, foe.getBoundingBox().getCenter());
                Vec3 way = foe.position().subtract(position()).multiply(1, 0, 1);
                NamedFieldEntity danger = challenger.careful ? danger() : null;
                if (danger != null) {
                    Vec3 out = position().subtract(danger.position()).multiply(1, 0, 1);
                    if (danger.kind().half() > 0) {
                        // Couloir : il sort par le cote le plus proche, pas par le bout.
                        float yaw = danger.facing() * Mth.DEG_TO_RAD;
                        Vec3 side = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
                        out = side.scale(out.dot(side) < 0 ? -1 : 1);
                    }
                    step = (out.lengthSqr() < .01 ? way.scale(-1) : out).normalize().scale(speed);
                } else {
                    if (way.length() > 2) step = way.normalize().scale(speed);
                    if (way.length() < 3.2 && clicks++ % 5 == 0) CombatEngine.press(this);
                }
            }
            move(MoverType.SELF, drift.add(step));
            setDeltaMovement(drift.x * .6, onGround() ? -.08 : (drift.y - .08) * .98, drift.z * .6);
            CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, this));
        }

        /** Zone annoncee dans laquelle il se trouve, une fois vue. */
        private NamedFieldEntity danger() {
            for (NamedFieldEntity field : level().getEntitiesOfClass(NamedFieldEntity.class, getBoundingBox().inflate(10))) {
                if (field.tickCount < REACTION || field.tickCount >= field.kind().delay()) continue;
                if (field.kind().half() > 0) {
                    float yaw = field.facing() * Mth.DEG_TO_RAD;
                    Vec3 to = position().subtract(field.position());
                    if (Math.abs(to.x * Mth.cos(yaw) + to.z * Mth.sin(yaw)) < field.kind().half() + .6) return field;
                } else if (field.position().subtract(position()).horizontalDistance() < field.kind().radius() + .6) return field;
            }
            return null;
        }
    }
}
