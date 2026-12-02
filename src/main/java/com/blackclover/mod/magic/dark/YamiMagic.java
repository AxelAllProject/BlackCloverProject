package com.blackclover.mod.magic.dark;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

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

    /** L'ordre est celui du kit : Selected est un index sauvegarde, ajouter en fin de liste. */
    enum Technique {
        SLASH("dark_cloaked_slash", 20, 30, 18, 6),
        THRUST("death_thrust", 32, 80, 34, 17),
        KI("ki_perception", 30, 260, 10, -1),
        HOLE("black_hole", 45, 240, 22, 10),
        MOON("black_moon", 60, 640, 0, 17),
        /** Ultime cinematique : Yami reste engage jusqu'a sa liberation (voir DimensionTimeline). */
        DIMENSION("dimension_slash", 200, 1200, 52, DimensionTimeline.RELEASE);

        final String id;
        final int mana;
        final int cooldown;
        final float damage;
        /** Dernier tick d'engagement ; -1 : le sort n'engage pas le lanceur. */
        final int engaged;

        Technique(String id, int mana, int cooldown, float damage, int engaged) {
            this.id = id;
            this.mana = mana;
            this.cooldown = cooldown;
            this.damage = damage;
            this.engaged = engaged;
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
        @Override public int holdRepeatTicks() { return technique == Technique.SLASH ? SLASH_HOLD_TICKS : 0; }
        @Override public boolean interruptibleCharge() { return chargeable(); }

        @Override
        public boolean cast(ServerPlayer caster, SpellContext context) {
            if (chargeable() && context.charge() * maxChargeTicks() < DarkCombat.DIMENSION_MIN_CHARGE) return false;
            return DarkCombat.begin(caster, technique, scaledDamage(context));
        }

        @Override
        public void startCharge(ServerPlayer caster) { DarkCombat.startCharge(caster); }
    }
}
