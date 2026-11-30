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
        setSpells(Arrays.stream(Technique.values()).<Spell>map(LightSpell::new).toList());
    }

    @Override
    public void onUnequipped(ServerPlayer player) {
        LightCombat.cancel(player);
    }

    enum Technique {
        SWORDS("light_sword_of_judgment", 22, 28, 9, Spell.NpcRole.RANGED, 3, 32),
        WHIP("bright_judgment_whip", 26, 38, 14, Spell.NpcRole.AREA, 0, 11),
        FLASH("heaven_splitting_flash", 40, 70, 13, Spell.NpcRole.RANGED, 5, 38),
        SHAFT("light_shaft_of_divine_punishment", 75, 180, 38, Spell.NpcRole.RANGED, 9, 40),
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
            return builder;
        }

        @Override public float baseDamage() { return technique.damage; }
        @Override public NpcUse npcUse() { return technique.use; }
        @Override public boolean interruptibleCharge() { return technique == Technique.SHAFT; }

        @Override
        public boolean cast(ServerPlayer caster, SpellContext context) {
            if (technique == Technique.SHAFT && context.charge() < .45f) return false;
            Vec3 aim = SpellUtil.raycastEntity(caster, technique.use.maxRange(), entity ->
                    entity instanceof LivingEntity target && LightCombat.canHit(caster, target)) instanceof LivingEntity target
                    ? target.getBoundingBox().getCenter() : SpellUtil.aimPoint(caster, technique.use.maxRange());
            return LightCombat.begin(caster, aim, technique, scaledDamage(context));
        }

        @Override
        public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
            double distance = caster.distanceTo(target);
            if (distance < technique.use.minRange() || distance > technique.use.maxRange()) return false;
            if (technique != Technique.HEAL && !caster.hasLineOfSight(target)) return false;
            if (technique == Technique.HEAL && distance < 6 && caster.hasLineOfSight(target)) return false;
            // L'ultime se garde pour un combat engage : PNJ entame, ou plusieurs adversaires groupes.
            if (technique == Technique.RAIN && caster.getHealth() > caster.getMaxHealth() * .72f
                    && caster.level().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(12),
                    caster::mayFight).size() < 2) return false;
            return LightCombat.begin(caster, target.getBoundingBox().getCenter(), technique, technique.damage);
        }

        @Override
        public void chargeTick(ServerPlayer caster, SpellContext context) {
            if (caster.tickCount % 3 == 0) LightCombat.charge(caster, context.charge());
        }
    }
}
