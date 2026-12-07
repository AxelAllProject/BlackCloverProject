package com.blackclover.mod.magic.gravity;

import com.blackclover.mod.BlackClover;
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

/**
 * Magie de gravite de Lucifero, Roi demon a 50 % d'incarnation (docs/gameplay/LUCIFERO.md). Les phases sont dans
 * {@link GravityCombat}, l'aura et la levitation dans {@link DevilPresence}, l'ultime dans {@link DevilKingGravity}.
 */
public final class GravityMagic extends MagicAttribute {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "gravity");
    /** Violet sombre de la gravite. */
    public static final int COLOR = 0x6A2BB8;

    public GravityMagic() {
        super(ID, COLOR, 5);
        setSpells(Arrays.stream(Technique.values()).<Spell>map(GravitySpell::new).toList());
    }

    /** Les demons n'ont pas de grimoire propre : celui des tenebres (couverture a cinq feuilles) en tient lieu. */
    @Override
    public String grimoireModel() { return "yami_grimoire"; }

    @Override
    public void onUnequipped(ServerPlayer player) {
        GravityCombat.cancel(player);
        DevilKingGravity.cancel(player);
        DevilPresence.release(player);
    }

    /** L'ordre est celui du kit : Selected est un index sauvegarde, ajouter en fin de liste. */
    public enum Technique {
        FINGER("kings_finger", 25, 40, 24, Spell.NpcRole.RANGED, 0, 40),
        CRUSH("gravity_crush", 60, 240, 6, Spell.NpcRole.AREA, 0, 12),
        SINGULARITY("singularity", 40, 120, 18, Spell.NpcRole.RANGED, 6, 48),
        REVERSAL("gravity_reversal", 70, 320, 30, Spell.NpcRole.AREA, 4, 28),
        RING("gravity_ring", 45, 280, 0, Spell.NpcRole.COUNTER, 0, 5),
        FIST("kings_fist", 50, 180, 34, Spell.NpcRole.CONTROL, 3, 20),
        /** Ultime cinematique : Lucifero reste engage jusqu'a sa liberation (voir DevilKingTimeline). */
        DEVIL_KING("devil_king_gravity", 260, 1500, 90, Spell.NpcRole.AREA, 8, 64);

        public final String id;
        public final int mana, cooldown;
        public final float damage;
        public final Spell.NpcUse use;

        Technique(String id, int mana, int cooldown, float damage, Spell.NpcRole role, double min, double max) {
            this.id = id;
            this.mana = mana;
            this.cooldown = cooldown;
            this.damage = damage;
            use = new Spell.NpcUse(role, min, max);
        }
    }

    private static final class GravitySpell extends Spell {
        private final Technique technique;

        GravitySpell(Technique technique) {
            super(builderFor(technique));
            this.technique = technique;
        }

        private static Builder builderFor(Technique technique) {
            Builder builder = builder(technique.id).mana(technique.mana).cooldown(technique.cooldown);
            return technique == Technique.DEVIL_KING ? builder.charge(DevilKingTimeline.CHARGE).ultimate() : builder;
        }

        @Override public float baseDamage() { return technique.damage; }
        @Override public NpcUse npcUse() { return technique.use; }
        @Override public boolean interruptibleCharge() { return chargeable(); }

        @Override
        public boolean cast(ServerPlayer caster, SpellContext context) {
            if (technique == Technique.DEVIL_KING) {
                if (context.charge() * maxChargeTicks() < DevilKingTimeline.MIN_CHARGE) return false;
                return DevilKingGravity.start(caster, SpellUtil.aimPoint(caster, DevilKingTimeline.RANGE),
                        scaledDamage(context));
            }
            return GravityCombat.begin(caster, technique, aim(caster), scaledDamage(context));
        }

        /** Singularite tenue en s'accroupissant : une sphere toutes les quatre ticks, cinq au plus. */
        @Override public boolean holdable() { return technique == Technique.SINGULARITY; }

        @Override
        public boolean holdStart(ServerPlayer caster, SpellContext context) {
            return GravityCombat.beginHold(caster, aim(caster), scaledDamage(context));
        }

        @Override public int holdUpkeepTicks() { return technique == Technique.SINGULARITY ? GravityCombat.VOLLEY_UPKEEP : 0; }

        @Override public boolean holdActive(ServerPlayer caster) { return GravityCombat.holding(caster); }

        @Override public void holdEnd(ServerPlayer caster) { GravityCombat.endHold(caster); }

        @Override
        public void startCharge(ServerPlayer caster) { GravityCombat.charge(caster); }

        @Override
        public void chargeTick(ServerPlayer caster, SpellContext context) {
            if (caster.tickCount % 4 == 0) GravityCombat.chargePulse(caster, context.charge());
        }

        /** Etre vise a portee s'il y en a un, sinon le point vise. */
        private Vec3 aim(ServerPlayer caster) {
            double range = technique.use.maxRange();
            return SpellUtil.raycastEntity(caster, range, entity -> entity instanceof LivingEntity target
                    && GravityCombat.canHit(caster, target)) instanceof LivingEntity target
                    ? target.getBoundingBox().getCenter() : SpellUtil.aimPoint(caster, range);
        }

        @Override
        public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
            double distance = caster.distanceTo(target);
            if (distance < technique.use.minRange() || distance > technique.use.maxRange()) return false;
            if (!caster.hasLineOfSight(target)) return false;
            if (technique == Technique.DEVIL_KING) {
                return caster instanceof com.blackclover.mod.entity.LuciferoEntity lucifero && lucifero.mayUnleash()
                        && DevilKingGravity.start(caster, target.position(), technique.damage);
            }
            return GravityCombat.begin(caster, technique, target.getBoundingBox().getCenter(), technique.damage);
        }
    }
}
