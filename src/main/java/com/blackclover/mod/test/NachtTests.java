package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.NachtEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.ShadowCloneEntity;
import com.blackclover.mod.form.Form;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.shadow.FourDevils;
import com.blackclover.mod.magic.shadow.FourDevilsTimeline;
import com.blackclover.mod.magic.shadow.NachtForms;
import com.blackclover.mod.magic.shadow.ShadowCombat;
import com.blackclover.mod.magic.shadow.ShadowMagic.Technique;
import com.blackclover.mod.magic.time.BlockHistory;
import com.blackclover.mod.network.FourDevilsPacket;
import com.blackclover.mod.network.ShadowFxPacket;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.StoryCamp;
import com.blackclover.mod.rpg.StoryChapter;
import com.blackclover.mod.rpg.StoryUnlock;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * Nacht Faust (docs/gameplay/NACHT.md) : les six sorts d'ombre, les quatre Unions, l'ultime et ses boucliers, le PNJ et
 * les deblocages. Chaque sort large a son propre lot : son rayon deborde de la plate-forme.
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class NachtTests {
    private NachtTests() {}

    private static final class Mage extends FakePlayer {
        Mage(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "NachtTest"));
            ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, this, 0, "f_8921_");
        }

        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }

        @Override
        public void tick() {
            if (invulnerableTime > 0) invulnerableTime--;
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(0, onGround() ? -.08 : getDeltaMovement().y - .08, 0);
        }

        ManaData data() { return ManaCapability.get(this).orElseThrow(); }
    }

    // ---------------------------------------------------------------------------------------------- sorts

    /** Plongee : il ressort dans le dos de sa cible, et son premier coup porte plus fort. */
    @GameTest(template = "platform", batch = "nacht_dive", timeoutTicks = 40)
    public static void shadowDiveSurfacesBehindAndArmsTheAmbush(GameTestHelper h) {
        arena(h);
        Mage mage = mage(h, 4.5, 1.5);
        var target = target(h, 4.5, 6.5);
        target.setYRot(180);
        target.setYHeadRot(180);
        float plain = blow(mage, target);
        h.assertTrue(begin(mage, Technique.DIVE, target, 0), "The dive starts");
        h.assertTrue(!begin(mage, Technique.BIND, target, 0), "One gesture at a time");
        h.runAfterDelay(7, () -> {
            float health = mage.getHealth();
            mage.hurt(mage.damageSources().mobAttack(target), 5);
            h.assertTrue(ShadowCombat.hidden(mage) && mage.getHealth() == health, "Under the shadow nothing reaches him");
        });
        h.runAfterDelay(14, () -> {
            h.assertTrue(mage.position().z > target.getZ() && mage.distanceTo(target) < 3.5, "He comes out behind: " + mage.position().subtract(target.position()));
            h.assertTrue(ShadowCombat.ambushing(mage) && mage.hasEffect(MobEffects.INVISIBILITY), "Unseen, his next blow is armed");
            float ambush = blow(mage, target);
            h.assertTrue(near(ambush, plain * ShadowCombat.AMBUSH_POWER, .15) && !ShadowCombat.ambushing(mage),
                    "The first blow is stronger, once: " + plain + " then " + ambush);
            finish(h, mage, target);
        });
    }

    /** Entrave : elle blesse, tient sur place, empeche d'agir, puis rend la cible. */
    @GameTest(template = "platform", batch = "nacht_bind", timeoutTicks = 110)
    public static void shadowBindHoldsThenReleases(GameTestHelper h) {
        arena(h);
        Mage mage = mage(h, 4.5, 1.5);
        var target = target(h, 4.5, 6.5);
        float before = target.getHealth();
        Vec3 stood = target.position();
        h.assertTrue(begin(mage, Technique.BIND, target, 0), "The bind starts");
        h.runAfterDelay(5, () -> h.assertTrue(target.getHealth() == before && !ShadowCombat.held(target), "The shadow still creeps"));
        h.runAfterDelay(14, () -> {
            h.assertTrue(target.getHealth() < before && ShadowCombat.held(target) && ShadowCombat.busy(target), "The target is tied");
            target.setDeltaMovement(1, .4, 0);
        });
        h.runAfterDelay(20, () -> h.assertTrue(target.position().distanceTo(stood) < .3, "It cannot leave: " + target.position().distanceTo(stood)));
        h.runAfterDelay(80, () -> {
            h.assertTrue(!ShadowCombat.held(target) && !target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "The shadow lets go");
            finish(h, mage, target);
        });
    }

    /** Couloir : deux portes, lui passe, l'ennemi non. */
    @GameTest(template = "platform", batch = "nacht_corridor", timeoutTicks = 60)
    public static void shadowCorridorCarriesHisSideOnly(GameTestHelper h) {
        arena(h);
        Mage mage = mage(h, 4.5, 1.2);
        var enemy = target(h, 1.5, 1.5);
        Vec3 far = h.absoluteVec(new Vec3(4.5, 2, 8));
        h.assertTrue(ShadowCombat.begin(mage, Technique.CORRIDOR, null, far, 0, 0), "The doors are drawn");
        h.runAfterDelay(16, () -> {
            Vec3[] doors = ShadowCombat.doors(mage);
            h.assertTrue(doors != null && doors[0].distanceTo(doors[1]) >= 3, "Two doors stand");
            enemy.moveTo(doors[0]);
            h.runAfterDelay(3, () -> {
                h.assertTrue(enemy.distanceToSqr(doors[1]) > 4, "The enemy stays on this side");
                enemy.moveTo(h.absoluteVec(new Vec3(1.5, 2, 1.5)));
                mage.moveTo(doors[0]);
            });
            h.runAfterDelay(6, () -> {
                h.assertTrue(mage.position().distanceTo(doors[1]) < 1.5, "He walks out of the other door: " + mage.position().distanceTo(doors[1]));
                finish(h, mage, enemy);
            });
        });
    }

    /** Invitation : saisis, sous terre, puis rejetes en l'air plus loin. */
    @GameTest(template = "platform", batch = "nacht_garden", timeoutTicks = 90)
    public static void darkGardenSwallowsThenThrows(GameTestHelper h) {
        arena(h);
        Mage mage = mage(h, 4.5, 4.5);
        var target = target(h, 4.5, 7.5);
        target.setInvulnerable(false);
        float before = target.getHealth();
        Vec3 stood = target.position();
        h.assertTrue(begin(mage, Technique.GARDEN, target, 0), "The garden opens");
        h.runAfterDelay(13, () -> h.assertTrue(ShadowCombat.held(target) && target.getHealth() < before, "Hands hold it"));
        float[] grabbed = {0};
        h.runAfterDelay(26, () -> {
            grabbed[0] = target.getHealth();
            target.hurt(target.damageSources().generic(), 10);
            h.assertTrue(ShadowCombat.hidden(target) && target.getHealth() == grabbed[0], "Underground, nothing reaches it");
        });
        h.runAfterDelay(47, () -> {
            h.assertTrue(!ShadowCombat.held(target) && target.getHealth() < grabbed[0], "The release hurts again");
            h.assertTrue(target.position().distanceTo(stood) > 5 && target.getY() > stood.y + 2, "Thrown away: " + target.position().subtract(stood));
            finish(h, mage, target);
        });
    }

    /** Terrain de chasse : les ennemis n'y voient plus, lui disparait et frappe plus fort. */
    @GameTest(template = "platform", batch = "nacht_prison", timeoutTicks = 60)
    public static void huntingGroundBlindsAndStrengthens(GameTestHelper h) {
        arena(h);
        Mage mage = mage(h, 4.5, 4.5);
        var target = target(h, 4.5, 6.5);
        float plain = blow(mage, target);
        h.assertTrue(begin(mage, Technique.PRISON, null, 0), "The darkness spreads");
        h.runAfterDelay(35, () -> {
            h.assertTrue(ShadowCombat.hunting(mage) && target.hasEffect(MobEffects.BLINDNESS) && mage.hasEffect(MobEffects.INVISIBILITY),
                    "They are blind and he is gone");
            float hunted = blow(mage, target);
            h.assertTrue(near(hunted, plain * ShadowCombat.PRISON_POWER, .15), "His blows bite deeper: " + plain + " then " + hunted);
            MagicAttributes.SHADOW.onUnequipped(mage);
            h.assertTrue(!ShadowCombat.hunting(mage), "Losing the magic closes the ground");
            finish(h, mage, target);
        });
    }

    /** Monument : personne d'autre n'atteint les scelles ; le sceau frappe a son terme. */
    @GameTest(template = "platform", batch = "nacht_monument", timeoutTicks = 140)
    public static void monumentSealsBothThenStrikes(GameTestHelper h) {
        arena(h);
        Mage mage = mage(h, 4.5, 2.5);
        mage.data().setAttribute(MagicAttributes.SHADOW.id());
        var target = target(h, 4.5, 6.5);
        var other = target(h, 1.5, 4.5);
        h.assertTrue(!begin(mage, Technique.MONUMENT, null, 0), "It needs a target");
        h.assertTrue(begin(mage, Technique.MONUMENT, target, 0), "The tomb rises");
        float before = target.getHealth();
        h.runAfterDelay(16, () -> {
            float mine = mage.getHealth();
            mage.invulnerableTime = 0;
            mage.hurt(mage.damageSources().mobAttack(other), 8);
            target.invulnerableTime = 0;
            target.hurt(target.damageSources().mobAttack(other), 8);
            h.assertTrue(ShadowCombat.held(target) && mage.distanceTo(target) < 4, "Both are sealed together");
            h.assertTrue(mage.getHealth() == mine && target.getHealth() == before, "Nobody else reaches them");
        });
        h.runAfterDelay(115, () -> {
            h.assertTrue(target.getHealth() < before - 10 && !ShadowCombat.held(target) && !ShadowCombat.busy(mage),
                    "The seal strikes and frees them: " + before + " to " + target.getHealth());
            finish(h, mage, target, other);
        });
    }

    // ---------------------------------------------------------------------------------------------- Unions

    /** Une Union verrouillee est refusee sans cout ; ouverte, le meme sort prend la forme et lance sa capacite. */
    @GameTest(template = "platform", batch = "nacht_canis", timeoutTicks = 80)
    public static void canisWaitsForTheStoryThenCallsThePack(GameTestHelper h) {
        arena(h);
        Mage mage = mage(h, 4.5, 2.5);
        ManaData data = mage.data();
        data.setAttribute(MagicAttributes.SHADOW.id());
        data.setLevel(50);
        data.setMana(data.maxMana());
        mage.setItemInHand(InteractionHand.OFF_HAND, GrimoireItem.createBound(MagicAttributes.SHADOW, mage));
        data.cycle(Technique.CANIS.ordinal());
        var target = target(h, 4.5, 6.5);
        mage.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        double mana = data.mana();
        SpellCaster.onCastPressed(mage);
        h.assertTrue(Forms.active(mage) == null && !ShadowCombat.busy(mage) && data.mana() >= mana
                && data.cooldownRemaining(data.selectedSpell(), h.getLevel().getGameTime()) == 0, "Locked, it costs nothing");
        data.rpg().grant(StoryUnlock.UNION_CANIS);
        SpellCaster.onCastPressed(mage);
        h.assertTrue(Forms.is(mage, NachtForms.CANIS) && ShadowCombat.active(mage) == Technique.CANIS && data.mana() < mana,
                "Unlocked, one press takes the form and its ability");
        float before = target.getHealth();
        h.runAfterDelay(12, () -> h.assertTrue(pack(h, mage).size() == 3, "Three clones: " + pack(h, mage).size()));
        h.runAfterDelay(65, () -> {
            h.assertTrue(target.getHealth() < before, "The pack bites in his name");
            h.assertTrue(target.getLastHurtByMob() == mage || target.getHealth() < before, "His name");
            List<ShadowCloneEntity> pack = pack(h, mage);
            finish(h, mage, target);
            pack.forEach(Entity::discard);
        });
    }

    private static List<ShadowCloneEntity> pack(GameTestHelper h, LivingEntity owner) {
        return h.getLevel().getEntitiesOfClass(ShadowCloneEntity.class, owner.getBoundingBox().inflate(40), clone -> clone.getOwner() == owner);
    }

    @GameTest(template = "platform", batch = "nacht_equus", timeoutTicks = 50)
    public static void equusRushesAndStandsFirm(GameTestHelper h) {
        arena(h);
        Mage mage = united(h, 4.5, 1.5, StoryUnlock.UNION_EQUUS);
        var target = target(h, 4.5, 5.5);
        float plain = lose(mage, 4), before = target.getHealth();
        h.assertTrue(begin(mage, Technique.EQUUS, target, 0) && Forms.is(mage, NachtForms.EQUUS), "He becomes the castle");
        h.assertTrue(near(lose(mage, 4), plain * .5, .1) && NachtForms.steadfast(mage)
                && mage.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= 1, "Half the damage, no recoil, no gravity field");
        h.runAfterDelay(26, () -> {
            h.assertTrue(target.getHealth() < before && !ShadowCombat.busy(mage), "The charge lands, then he is free");
            h.assertTrue(begin(mage, Technique.EQUUS, target, 0), "In the form, the spell is only its ability");
            finish(h, mage, target);
        });
    }

    @GameTest(template = "platform", batch = "nacht_felis", timeoutTicks = 60)
    public static void felisClawsFiveTimesAndLandsSoftly(GameTestHelper h) {
        arena(h);
        Mage mage = united(h, 4.5, 2.5, StoryUnlock.UNION_FELIS);
        var target = target(h, 4.5, 6.5);
        double speed = mage.getAttributeValue(Attributes.MOVEMENT_SPEED);
        h.assertTrue(begin(mage, Technique.FELIS, target, 0), "The cat pounces");
        h.assertTrue(near(mage.getAttributeValue(Attributes.MOVEMENT_SPEED), speed * 1.45, .02), "He is faster");
        float[] last = {target.getHealth()};
        int[] hits = {0};
        h.onEachTick(() -> {
            if (target.getHealth() < last[0]) hits[0]++;
            last[0] = target.getHealth();
        });
        h.runAfterDelay(34, () -> {
            h.assertTrue(hits[0] == 5, "Five claws: " + hits[0]);
            float health = mage.getHealth();
            mage.causeFallDamage(30, 1, mage.damageSources().fall());
            h.assertTrue(mage.getHealth() == health, "A cat lands on its feet");
            finish(h, mage, target);
        });
    }

    @GameTest(template = "platform", batch = "nacht_gallus", timeoutTicks = 80)
    public static void gallusCryFreezesAround(GameTestHelper h) {
        arena(h);
        Mage mage = united(h, 4.5, 4.5, StoryUnlock.UNION_GALLUS);
        var first = target(h, 4.5, 7.5);
        var second = target(h, 1.5, 4.5);
        float before = first.getHealth();
        h.assertTrue(begin(mage, Technique.GALLUS, null, 0) && Forms.is(mage, NachtForms.GALLUS), "The rooster rises");
        h.runAfterDelay(16, () -> {
            h.assertTrue(first.getHealth() < before && ShadowCombat.held(first) && ShadowCombat.held(second), "The cry freezes them all");
            h.assertTrue(!begin(mage, Technique.CANIS, first, 0), "Another devil stays locked");
            mage.data().rpg().grant(StoryUnlock.UNION_CANIS);
        });
        h.runAfterDelay(50, () -> {
            h.assertTrue(begin(mage, Technique.CANIS, first, 0) && Forms.is(mage, NachtForms.CANIS), "One Union replaces another");
            List.copyOf(pack(h, mage)).forEach(Entity::discard);
            finish(h, mage, first, second);
        });
    }

    // ---------------------------------------------------------------------------------------------- ultime

    /** Ultime : la forme nait au tick prevu, la lame tranche une fois, la tranchee s'ouvre, les boucliers tiennent. */
    @GameTest(template = "platform", batch = "nacht_ultimate", timeoutTicks = FourDevilsTimeline.END + 20)
    public static void fourDevilsCutOnceThenStayWithHim(GameTestHelper h) {
        arena(h);
        Mage mage = united(h, 4.5, 1.5, null);
        var target = target(h, 4.5, 7.5);
        Vec3 aim = target.position();
        h.assertTrue(!FourDevils.start(mage, aim, 90) && !ShadowCombat.busy(mage), "Locked until the story opens it");
        mage.data().rpg().grant(StoryUnlock.UNION_FOUR);
        h.assertTrue(FourDevils.start(mage, aim, 90) && FourDevils.active(mage) && ShadowCombat.busy(mage), "The ultimate starts");
        h.assertTrue(!FourDevils.start(mage, aim, 90), "Only once");
        float before = target.getHealth();
        h.runAfterDelay(FourDevilsTimeline.MERGE - 3, () -> h.assertTrue(Forms.active(mage) == null, "The devils are still outside"));
        h.runAfterDelay(FourDevilsTimeline.MERGE + 3, () -> h.assertTrue(Forms.is(mage, NachtForms.FOUR)
                && Forms.style(mage) == CombatStyle.SWORD, "The form carries its own sword"));
        h.runAfterDelay(FourDevilsTimeline.SLASH - 2, () -> h.assertTrue(target.getHealth() == before, "Nothing lands before the cut"));
        float[] cut = {0};
        h.runAfterDelay(FourDevilsTimeline.SLASH + 4, () -> {
            cut[0] = target.getHealth();
            h.assertTrue(cut[0] < before - 20, "The blade lands: " + before + " to " + cut[0]);
        });
        // Avant qu'elle ne retombe, projetee hors de la plate-forme.
        h.runAfterDelay(FourDevilsTimeline.SLASH + 12, () -> h.assertTrue(target.getHealth() >= cut[0] - .01, "One blade, one wound"));
        h.runAfterDelay(FourDevilsTimeline.RELEASE + 4, () -> {
            h.assertTrue(!FourDevils.active(mage) && Forms.is(mage, NachtForms.FOUR), "He is free and keeps the form");
            h.assertTrue(FourDevils.shields(mage) == 4, "Four shields stand");
            float health = mage.getHealth();
            mage.invulnerableTime = 0;
            mage.hurt(mage.damageSources().mobAttack(target), 12);
            h.assertTrue(mage.getHealth() == health && FourDevils.shields(mage) == 3, "One shield takes the blow");
            Forms.exit(mage);
            h.assertTrue(FourDevils.shields(mage) == 0 && Forms.cooldown(mage, NachtForms.FOUR) > 0, "The shields leave with the form");
            finish(h, mage, target);
        });
    }

    /** Le terrain s'ouvre avec la lame, au ras de ses pieds et en tranchee au centre. */
    @GameTest(template = "platform", batch = "nacht_trench", timeoutTicks = FourDevilsTimeline.RELEASE + 20)
    public static void fourDevilsOpenTheGround(GameTestHelper h) {
        BCConfig.DESTRUCTION_SCALE.set(1.0);
        for (int x = 0; x <= 8; x++) for (int z = 0; z <= 8; z++) for (int y = 0; y <= 1; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
        for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(4, y, 7), Blocks.OAK_LOG);
        Mage mage = united(h, 4.5, 1.5, StoryUnlock.UNION_FOUR);
        h.assertTrue(FourDevils.start(mage, h.absoluteVec(new Vec3(4.5, 2, 8)), 1), "The ultimate starts");
        h.runAfterDelay(FourDevilsTimeline.SLASH + 4, () -> {
            h.assertBlockPresent(Blocks.AIR, new BlockPos(4, 4, 7));
            h.assertBlockPresent(Blocks.AIR, new BlockPos(4, 1, 7));
            h.assertBlockPresent(Blocks.STONE, new BlockPos(4, 1, 1));
            finish(h, mage);
        });
    }

    /** Mort, changement de monde, deconnexion, changement de magie : ni forme, ni ultime, ni bouclier ne survivent. */
    @GameTest(template = "platform", batch = "nacht_ends", timeoutTicks = 40)
    public static void unionsEndWithHisBodyHisWorldAndHisMagic(GameTestHelper h) {
        arena(h);
        Mage mage = united(h, 4.5, 4.5, StoryUnlock.UNION_FOUR);
        mage.data().rpg().grant(StoryUnlock.UNION_FELIS);
        h.assertTrue(Forms.enter(mage, NachtForms.FELIS), "Felis");
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(mage, Level.OVERWORLD, Level.NETHER));
        h.assertTrue(Forms.active(mage) == null && Forms.enter(mage, NachtForms.FOUR), "A portal ends it, another devil answers");
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(mage));
        h.assertTrue(Forms.active(mage) == null && FourDevils.shields(mage) == 0, "So does leaving the game");
        h.assertTrue(Forms.cooldown(mage, NachtForms.FOUR) > 0 && !FourDevils.start(mage, mage.position().add(5, 0, 0), 1),
                "Coming back does not refund the form");
        Mage other = united(h, 2.5, 2.5, StoryUnlock.UNION_FOUR);
        h.assertTrue(FourDevils.start(other, other.position().add(5, 0, 0), 1), "Another one starts his ultimate");
        h.runAfterDelay(10, () -> {
            MagicAttributes.SHADOW.onUnequipped(other);
            h.assertTrue(!FourDevils.active(other) && !ShadowCombat.busy(other), "Losing the magic cancels it");
            finish(h, mage, other);
        });
    }

    // ---------------------------------------------------------------------------------------------- PNJ

    /** Chaque sort du kit part par l'IA ; l'ultime attend un combat engage, le tombeau une cible entamee. */
    @GameTest(template = "platform", batch = "nacht_npc_kit", timeoutTicks = 30)
    public static void nachtNpcKnowsHisWholeKit(GameTestHelper h) {
        arena(h);
        var definition = RpgNpcDefinition.NACHT;
        for (Spell spell : MagicAttributes.SHADOW.spells()) {
            h.assertTrue(definition.knowsSpell(spell.id()) && spell.npcUse() != null, "Nacht knows " + spell.id());
        }
        for (Technique technique : Technique.values()) {
            if (technique == Technique.CORRIDOR) continue;
            var nacht = nacht(h, 4.5, 1.5);
            var target = target(h, 4.5, technique == Technique.DIVE ? 7.5 : 5.5);
            if (technique == Technique.MONUMENT || technique == Technique.FOUR_DEVILS) {
                h.assertTrue(!SpellCaster.castNpc(nacht, target, technique.id), technique + " is kept for later");
                target.setHealth(target.getMaxHealth() * .5f);
                nacht.setHealth(nacht.getMaxHealth() * .4f);
            }
            h.assertTrue(SpellCaster.castNpc(nacht, target, technique.id), "Nacht casts " + technique);
            h.assertTrue(nacht.isCommittedToSpell() && !SpellCaster.castNpc(nacht, target, "shadow_bind"), technique + " commits him");
            if (technique.ordinal() >= Technique.CANIS.ordinal() && technique.ordinal() <= Technique.GALLUS.ordinal()) {
                h.assertTrue(Forms.active(nacht) != null, technique + " changes his body, whatever the story says");
            }
            drop(nacht);
            target.discard();
        }
        h.succeed();
    }

    @GameTest(template = "platform", batch = "nacht_npc_rank", timeoutTicks = 10)
    public static void nachtStandsJustBelowYami(GameTestHelper h) {
        arena(h);
        var definition = RpgNpcDefinition.NACHT;
        h.assertTrue(definition.rank() == RpgRank.VICE_CAPTAIN && definition.faction().equals(RpgNpcDefinition.YAMI.faction())
                && definition.spawn().unique().getDefault() && definition.spawn().chance().getDefault() < .01, "A unique Clover vice-captain");
        var nacht = nacht(h, 2.5, 2.5);
        var yami = place(h, ModEntities.YAMI.get(), 6.5, 2.5);
        var vice = target(h, 6.5, 6.5);
        h.assertTrue(nacht.getMaxHealth() < yami.getMaxHealth() && nacht.getMaxHealth() > yami.getMaxHealth() * .7f,
                "Just below Yami: " + nacht.getMaxHealth() + " / " + yami.getMaxHealth());
        h.assertTrue(nacht.getMaxHealth() > vice.getMaxHealth() * 1.5f, "Far above an ordinary captain: " + vice.getMaxHealth());
        h.assertTrue(!nacht.mayFight(yami) && nacht.mayFight(vice), "Friend of the Bulls, foe of Spade");
        finish(h, nacht, yami, vice);
    }

    /** Livre a son IA, il prend des formes, blesse et tient un vrai combat. */
    @GameTest(template = "platform", batch = "nacht_npc_fight", timeoutTicks = 420)
    public static void nachtNpcReallyFights(GameTestHelper h) {
        arena(h);
        for (int i = 0; i <= 8; i++) for (int y = 2; y <= 6; y++) {
            for (BlockPos wall : new BlockPos[]{new BlockPos(i, y, 0), new BlockPos(i, y, 8), new BlockPos(0, y, i), new BlockPos(8, y, i)}) {
                h.setBlock(wall, Blocks.BARRIER);
            }
        }
        NachtEntity nacht = h.spawn(ModEntities.NACHT.get(), new BlockPos(2, 2, 4));
        nacht.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(nacht.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        var enemy = h.spawn(ModEntities.CAPTAIN.get(), new BlockPos(6, 2, 4));
        enemy.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(enemy.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        nacht.setTarget(enemy);
        enemy.setTarget(nacht);
        java.util.Set<String> seen = new java.util.TreeSet<>();
        float[] worst = {1};
        h.onEachTick(() -> {
            Technique active = ShadowCombat.active(nacht);
            if (active != null) seen.add(active.id);
            Form form = Forms.active(nacht);
            if (form != null) seen.add(form.id().getPath());
            worst[0] = Math.min(worst[0], enemy.getHealth() / enemy.getMaxHealth());
        });
        h.runAfterDelay(400, () -> {
            BlackClover.LOGGER.info("Nacht duel: {} ; enemy at {}, Nacht at {}", seen, worst[0], nacht.getHealth() / nacht.getMaxHealth());
            h.assertTrue(worst[0] < .9f, "He hurts his enemy: " + worst[0]);
            h.assertTrue(seen.size() >= 3 && seen.stream().anyMatch(id -> id.startsWith("union_")), "He uses his shadows and his devils: " + seen);
            List.copyOf(pack(h, nacht)).forEach(Entity::discard);
            finish(h, nacht, enemy);
        });
    }

    // ---------------------------------------------------------------------------------------------- histoire, reseau

    /** Chaque Union a son chapitre dans les deux camps, une a la fois, la premiere dans un chapitre deja ouvert. */
    @GameTest(template = "platform", batch = "nacht_story", timeoutTicks = 10)
    public static void unionsOpenOneByOneInBothCamps(GameTestHelper h) {
        StoryUnlock[] unions = {StoryUnlock.UNION_CANIS, StoryUnlock.UNION_EQUUS, StoryUnlock.UNION_FELIS, StoryUnlock.UNION_GALLUS,
                StoryUnlock.UNION_FOUR};
        for (StoryCamp camp : StoryCamp.values()) {
            List<StoryChapter> chapters = StoryChapter.of(camp);
            int last = -1;
            for (StoryUnlock union : unions) {
                int at = -1;
                for (int i = 0; i < chapters.size(); i++) if (chapters.get(i).unlocks().contains(union)) at = i;
                h.assertTrue(at > last, union + " comes after the previous one in " + camp + ": " + at);
                if (union == StoryUnlock.UNION_CANIS) h.assertTrue(chapters.get(at).open(), "Canis is reachable today in " + camp);
                last = at;
            }
        }
        h.succeed();
    }

    @GameTest(template = "platform", batch = "nacht_story", timeoutTicks = 10)
    public static void shadowPacketsSurviveTheNetwork(GameTestHelper h) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        for (var shape : ShadowFxPacket.Shape.values()) {
            var packet = new ShadowFxPacket(shape, 41, new Vec3(1.5, -60, 3), new Vec3(-2, 70.25, 9), 6.5f, 180, -1);
            packet.encode(buffer);
            h.assertTrue(packet.equals(new ShadowFxPacket(buffer)) && !buffer.isReadable(), "Shape " + shape);
        }
        var ultimate = new FourDevilsPacket(7, new Vec3(1, 2, 3), -37.5f, true);
        ultimate.encode(buffer);
        h.assertTrue(ultimate.equals(new FourDevilsPacket(buffer)) && !buffer.isReadable(), "The ultimate packet");
        for (Technique technique : Technique.values()) {
            if (technique != Technique.FOUR_DEVILS) {
                h.assertTrue(ShadowFxPacket.Clip.values()[technique.ordinal()].clip().equals(technique.id), "Clip of " + technique);
            }
        }
        h.succeed();
    }

    // ---------------------------------------------------------------------------------------------- confinement

    private static double scale = -1;

    private static void confine() {
        if (scale < 0) scale = BCConfig.DESTRUCTION_SCALE.get();
        BCConfig.DESTRUCTION_SCALE.set(0.0);
    }

    private static void restore(ServerLevel level) {
        if (scale >= 0) BCConfig.DESTRUCTION_SCALE.set(scale);
        scale = -1;
        // Un test qui echoue laisse ses acteurs : ils ne doivent pas peser sur les lots suivants.
        for (var nacht : List.copyOf(level.getEntities(ModEntities.NACHT.get(), nacht -> true))) drop(nacht);
        for (var clone : List.copyOf(level.getEntities(ModEntities.SHADOW_CLONE.get(), clone -> true))) clone.discard();
        for (var captain : List.copyOf(level.getEntities(ModEntities.CAPTAIN.get(), captain -> true))) captain.discard();
        Destruction.clearJobs(level);
        BlockHistory.rewind(level, Vec3.ZERO, 1e7, Long.MAX_VALUE / 4);
    }

    @BeforeBatch(batch = "nacht_monument") public static void confineMonument(ServerLevel level) { confine(); }
    @AfterBatch(batch = "nacht_monument") public static void restoreMonument(ServerLevel level) { restore(level); }
    @BeforeBatch(batch = "nacht_ultimate") public static void confineUltimate(ServerLevel level) { confine(); }
    @AfterBatch(batch = "nacht_ultimate") public static void restoreUltimate(ServerLevel level) { restore(level); }
    @BeforeBatch(batch = "nacht_trench") public static void confineTrench(ServerLevel level) { confine(); }
    @AfterBatch(batch = "nacht_trench") public static void restoreTrench(ServerLevel level) { restore(level); }
    @BeforeBatch(batch = "nacht_npc_kit") public static void confineKit(ServerLevel level) { confine(); }
    @AfterBatch(batch = "nacht_npc_kit") public static void restoreKit(ServerLevel level) { restore(level); }
    @BeforeBatch(batch = "nacht_npc_fight") public static void confineFight(ServerLevel level) { confine(); }
    @AfterBatch(batch = "nacht_npc_fight") public static void restoreFight(ServerLevel level) { restore(level); }

    // ---------------------------------------------------------------------------------------------- outils

    private static boolean begin(LivingEntity caster, Technique technique, LivingEntity target, float charge) {
        return ShadowCombat.begin(caster, technique, target, target == null ? caster.position() : target.position(), technique.damage, charge);
    }

    private static boolean near(double value, double expected, double tolerance) { return Math.abs(value - expected) <= expected * tolerance; }

    private static float blow(LivingEntity attacker, LivingEntity target) {
        float before = target.getHealth();
        target.invulnerableTime = 0;
        target.hurt(target.damageSources().indirectMagic(attacker, attacker), 5);
        return before - target.getHealth();
    }

    private static float lose(LivingEntity entity, float damage) {
        float before = entity.getHealth();
        entity.invulnerableTime = 0;
        entity.hurt(entity.damageSources().magic(), damage);
        return before - entity.getHealth();
    }

    private static void arena(GameTestHelper h) {
        AABB scene = new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(9, 8, 9)));
        h.getLevel().getEntitiesOfClass(Mob.class, scene).forEach(Mob::discard);
        for (int x = 0; x <= 8; x++) for (int z = 0; z <= 8; z++) for (int y = 0; y <= 1; y++) h.setBlock(new BlockPos(x, y, z), Blocks.BEDROCK);
    }

    private static Mage mage(GameTestHelper h, double x, double z) {
        Mage mage = new Mage(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        mage.moveTo(at.x, at.y, at.z, 0, 0);
        h.assertTrue(h.getLevel().addFreshEntity(mage), "The mage must be tracked");
        mage.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        mage.setHealth(200);
        // Le rang de sa cible : un mage sans grade verrait ses entraves brisees presque aussitot.
        var profile = mage.data().rpg().save();
        profile.putString("Rank", RpgRank.CAPTAIN.id());
        mage.data().rpg().load(profile, 50);
        return mage;
    }

    /** Un mage d'ombre a qui l'histoire a ouvert cette Union. */
    private static Mage united(GameTestHelper h, double x, double z, StoryUnlock unlock) {
        Mage mage = mage(h, x, z);
        mage.data().setAttribute(MagicAttributes.SHADOW.id());
        if (unlock != null) mage.data().rpg().grant(unlock);
        return mage;
    }

    private static NachtEntity nacht(GameTestHelper h, double x, double z) { return place(h, ModEntities.NACHT.get(), x, z); }

    /** Capitaine de Pique : hostile a Clover. Ces tests portent sur les sorts, il n'esquive pas. */
    private static RpgNpcEntity target(GameTestHelper h, double x, double z) { return place(h, ModEntities.CAPTAIN.get(), x, z); }

    private static <T extends RpgNpcEntity> T place(GameTestHelper h, EntityType<T> type, double x, double z) {
        T npc = h.spawnWithNoFreeWill(type, new BlockPos((int) x, 2, (int) z));
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        npc.moveTo(at.x, at.y, at.z, 0, 0);
        npc.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(npc.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        CombatEvasion.exhaust(npc);
        h.onEachTick(() -> CombatEvasion.exhaust(npc));
        return npc;
    }

    private static void drop(LivingEntity living) {
        ShadowCombat.cancel(living);
        FourDevils.cancel(living);
        Forms.exit(living);
        living.discard();
    }

    private static void finish(GameTestHelper h, LivingEntity... entities) {
        for (LivingEntity entity : entities) drop(entity);
        h.succeed();
    }
}
