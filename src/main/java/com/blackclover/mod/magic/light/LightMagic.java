package com.blackclover.mod.magic.light;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

public final class LightMagic extends MagicAttribute {
    public LightMagic() {
        super(ResourceLocation.fromNamespaceAndPath("blackclover", "light"), 0xffd65a, 4);
        LightForms.init();
        setSpells(Arrays.stream(Technique.values()).<Spell>map(LightSpell::new).toList());
    }

    @Override
    public void onUnequipped(ServerPlayer player) {
        LightCombat.cancel(player);
    }

    enum Technique {
        // Lot lumiere-refonte : valeurs arbitrees par le PM (00-cahier-des-charges.md, « Arbitrages »).
        SWORDS("light_sword_of_judgment", 26, 32, 6, Spell.NpcRole.RANGED, 3, 36),
        // Fouet allonge en client (2026-12-02) : 48 ticks de sort, recharge 60 pour ne jamais chevaucher, 24 blocs.
        WHIP("bright_judgment_whip", 30, 60, 6, Spell.NpcRole.AREA, 0, 22),
        FLASH("heaven_splitting_flash", 44, 80, 8, Spell.NpcRole.RANGED, 5, 40),
        SHAFT("light_shaft_of_divine_punishment", 85, 200, 42, Spell.NpcRole.RANGED, 9, 44),
        HEAL("healing_ray_of_light", 54, 440, 27, Spell.NpcRole.HEAL, 0, 48),
        RAIN("arrows_of_judgment", 160, 900, 15, Spell.NpcRole.AREA, 5, 30);

        final String id;
        final int mana, cooldown;
        final float damage;
        final Spell.NpcUse use;

        Technique(String id, int mana, int cooldown, float damage, Spell.NpcRole role, double min, double max) {
            this.id = id;
            this.mana = mana;
            this.cooldown = cooldown;
            this.damage = damage;
            use = new Spell.NpcUse(role, min, max);
        }

        boolean commitsCaster() { return this == SHAFT || this == HEAL || this == RAIN; }
    }

    private static final class LightSpell extends Spell {
        private final Technique technique;

        LightSpell(Technique technique) {
            super(builderFor(technique));
            this.technique = technique;
        }

        private static Builder builderFor(Technique technique) {
            var builder = builder(technique.id).mana(technique.mana).cooldown(technique.cooldown);
            if (technique == Technique.SHAFT) builder.charge(28);
            if (technique == Technique.RAIN) builder.ultimate();
            if (technique == Technique.SWORDS || technique == Technique.FLASH) builder.manaZone();
            return builder;
        }

        @Override public float baseDamage() { return technique.damage; }
        @Override public NpcUse npcUse() { return technique.use; }
        @Override public boolean interruptibleCharge() { return technique == Technique.SHAFT; }

        @Override
        public boolean cast(ServerPlayer caster, SpellContext context) {
            float charge = context.charge();
            // Elfe noir : le rayon se charge une fois et demie plus vite.
            if (technique == Technique.SHAFT && LightForm.of(caster) == LightForm.DARK) charge = Math.min(1, charge * 1.5f);
            if (technique == Technique.SHAFT && charge < .45f) return false;
            return LightCombat.begin(caster, aim(caster), technique,
                    scaledDamage(new SpellContext(context.data(), charge, context.level())));
        }

        /** Les lames tenues en s'accroupissant : rafale continue jusqu'au relachement (cinq secondes au plus). */
        @Override public boolean holdable() { return technique == Technique.SWORDS; }

        @Override
        public boolean holdStart(ServerPlayer caster, SpellContext context) {
            return LightCombat.beginHold(caster, aim(caster), technique, scaledDamage(context));
        }

        /** Chaque seconde de rafale coute un lancement : la reserve de mana est la limite de la tenue. */
        @Override
        public int holdUpkeepTicks() {
            return technique == Technique.SWORDS ? LightCombat.BARRAGE_UPKEEP_TICKS : 0;
        }

        @Override
        public boolean holdActive(ServerPlayer caster) {
            return technique == Technique.SWORDS && LightCombat.barraging(caster);
        }

        @Override
        public void holdEnd(ServerPlayer caster) {
            if (technique == Technique.SWORDS) LightCombat.endHold(caster);
        }

        /** Cible visee si elle est a portee, sinon le point vise. */
        private Vec3 aim(ServerPlayer caster) {
            LightForm form = LightForm.of(caster);
            double range = technique.use.maxRange() * form.range;
            return SpellUtil.raycastEntity(caster, range, entity -> entity instanceof LivingEntity target
                    && (LightCombat.canHit(caster, target) || form == LightForm.GUARDIAN && LightAllies.isAlly(caster, target)))
                    instanceof LivingEntity target ? target.getBoundingBox().getCenter() : SpellUtil.aimPoint(caster, range);
        }

        /** Le protecteur d'Elysia soigne un allie proche tombe sous 60 % de ses PV. */
        @Override
        public boolean npcAssists(RpgNpcEntity caster) {
            return technique == Technique.HEAL && LightForm.of(caster) == LightForm.GUARDIAN
                    && LightAllies.near(caster, LightCombat.HEAL_ALLY_RANGE).stream()
                    .anyMatch(ally -> ally.getHealth() < ally.getMaxHealth() * .6f);
        }

        @Override
        public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
            double distance = caster.distanceTo(target);
            if (distance < technique.use.minRange() || distance > technique.use.maxRange() * LightForm.of(caster).range) return false;
            if (technique != Technique.HEAL && !caster.hasLineOfSight(target)) return false;
            if (technique == Technique.HEAL && distance < 6 && caster.hasLineOfSight(target)) return false;
            // L'ultime suit la regle commune des PNJ (RpgNpcEntity#mayUseUltimate).
            if (technique == Technique.RAIN && !caster.mayUseUltimate(target)) return false;
            return LightCombat.begin(caster, target.getBoundingBox().getCenter(), technique, technique.damage);
        }

        @Override
        public void chargeTick(ServerPlayer caster, SpellContext context) {
            // Une seule montee sonore par charge : le premier tick tenu, quel que soit le temps de charge.
            if (Math.round(context.charge() * maxChargeTicks()) == 1) {
                LightCombat.chargeSound(caster);
                // Le geste du clip arrive au lacher a pleine charge : 23 ticks de clip pour la charge de cette forme.
                float full = LightForm.of(caster) == LightForm.DARK ? maxChargeTicks() / 1.5f : maxChargeTicks();
                LightCombat.pose(caster, id(), 200, LightCombat.SHAFT_CLIP_RELEASE / full, false);
            }
            if (caster.tickCount % 3 == 0) LightCombat.charge(caster, context.charge());
        }
    }
}
