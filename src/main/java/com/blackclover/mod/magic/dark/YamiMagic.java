package com.blackclover.mod.magic.dark;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.Arrays;

/** Magie des tenebres de Yami Sukehiro. Les phases, les contacts et les etats sont dans {@link DarkCombat}. */
public final class YamiMagic extends MagicAttribute {
    public YamiMagic() {
        super(ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "dark"), 0x8B3DFF, 3);
        setSpells(Arrays.stream(Technique.values()).<Spell>map(DarkSpell::new).toList());
    }

    @Override
    public String grimoireModel() { return "yami_grimoire"; }

    @Override
    public float powerFactor(ServerPlayer caster) {
        return DarkCombat.moonRisen(caster) ? DarkCombat.MOON_POWER : 1f;
    }

    /** Duree maximale du coup de base maintenu : 5 secondes, une relance toutes les 30 ticks de recharge. */
    static final int SLASH_HOLD_TICKS = 100;

    @Override
    public void onUnequipped(ServerPlayer player) { DarkCombat.clear(player); }

    /**
     * Part de vie sous laquelle le PNJ Yami peut relacher son ultime. Face a plus fort que lui (Julius, Lucifero), il
     * le relache sans attendre : sous 50 %, contre Lucifero, il mourait avant de l'avoir lance.
     */
    static final float NPC_ULTIMATE_HEALTH = .75f;

    /**
     * L'ordre est celui du kit : Selected est un index sauvegarde, ajouter en fin de liste. Le role et les portees
     * sont ceux du PNJ (docs/gameplay/YAMI_PNJ.md) : onde a distance, estoc au contact apres la ruee, posture du ki
     * quand l'adversaire est sur lui, trou noir ouvert sur la cible, Lune comme renforcement, ultime a distance.
     */
    enum Technique {
        SLASH("dark_cloaked_slash", 20, 30, 18, 6, Spell.NpcRole.RANGED, 2.5, 32),
        THRUST("death_thrust", 32, 80, 34, 17, Spell.NpcRole.CONTROL, 0, 7),
        KI("ki_perception", 30, 260, 10, -1, Spell.NpcRole.COUNTER, 0, 6),
        HOLE("black_hole", 45, 240, 22, 10, Spell.NpcRole.AREA, 6, 28),
        MOON("black_moon", 60, 640, 0, 17, Spell.NpcRole.BUFF, 0, 10),
        /** Ultime cinematique : Yami reste engage jusqu'a sa liberation (voir DimensionTimeline). */
        DIMENSION("dimension_slash", 200, 1200, 52, DimensionTimeline.RELEASE, Spell.NpcRole.AREA, 4, 48);

        final String id;
        final int mana;
        final int cooldown;
        final float damage;
        /** Dernier tick d'engagement ; -1 : le sort n'engage pas le lanceur. */
        final int engaged;
        final Spell.NpcUse use;

        Technique(String id, int mana, int cooldown, float damage, int engaged, Spell.NpcRole role, double min, double max) {
            this.id = id;
            this.mana = mana;
            this.cooldown = cooldown;
            this.damage = damage;
            this.engaged = engaged;
            this.use = new Spell.NpcUse(role, min, max);
        }
    }

    private static final class DarkSpell extends Spell {
        private final Technique technique;

        DarkSpell(Technique technique) {
            super(builderFor(technique));
            this.technique = technique;
        }

        private static Builder builderFor(Technique technique) {
            Builder builder = builder(technique.id).mana(technique.mana).cooldown(technique.cooldown);
            return technique == Technique.DIMENSION ? builder.charge(DarkCombat.DIMENSION_CHARGE).ultimate() : builder;
        }

        @Override public float baseDamage() { return technique.damage; }
        @Override public NpcUse npcUse() { return technique.use; }
        @Override public int holdRepeatTicks() { return technique == Technique.SLASH ? SLASH_HOLD_TICKS : 0; }
        @Override public boolean interruptibleCharge() { return chargeable(); }

        @Override
        public boolean cast(ServerPlayer caster, SpellContext context) {
            if (chargeable() && context.charge() * maxChargeTicks() < DarkCombat.DIMENSION_MIN_CHARGE) return false;
            return DarkCombat.begin(caster, technique, scaledDamage(context));
        }

        @Override
        public void startCharge(ServerPlayer caster) { DarkCombat.startCharge(caster); }

        /**
         * Le PNJ vise sa cible, a portee et en vue, sans charge. L'ultime se garde pour un combat engage : sous la
         * moitie de sa vie, comme la troisieme phase de Lucifero.
         */
        @Override
        public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
            double distance = caster.distanceTo(target);
            if (distance < technique.use.minRange() || distance > technique.use.maxRange()) return false;
            if (!caster.hasLineOfSight(target)) return false;
            if (technique == Technique.DIMENSION && caster.getHealth() > caster.getMaxHealth() * NPC_ULTIMATE_HEALTH
                    && com.blackclover.mod.rpg.RpgStats.rank(target).power() <= com.blackclover.mod.rpg.RpgStats.rank(caster).power()) {
                return false;
            }
            return DarkCombat.begin(caster, technique, technique.damage, target);
        }
    }
}
