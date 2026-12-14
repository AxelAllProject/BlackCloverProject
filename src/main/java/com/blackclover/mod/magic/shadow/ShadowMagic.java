package com.blackclover.mod.magic.shadow;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.form.Form;
import com.blackclover.mod.form.Forms;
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
 * Magie d'ombre de Nacht Faust (docs/gameplay/NACHT.md). Le deroule des sorts est dans {@link ShadowCombat}, les formes
 * dans {@link NachtForms}, l'ultime dans {@link FourDevils}.
 */
public final class ShadowMagic extends MagicAttribute {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "shadow");
    /** Gris-bleu froid du lisere des ombres. */
    public static final int COLOR = 0x8FA6C8;

    public ShadowMagic() {
        super(ID, COLOR, 3);
        NachtForms.init();
        setSpells(Arrays.stream(Technique.values()).<Spell>map(ShadowSpell::new).toList());
    }

    @Override public String grimoireModel() { return "nacht_grimoire"; }

    @Override
    public void onUnequipped(ServerPlayer player) {
        ShadowCombat.clear(player);
        FourDevils.cancel(player);
    }

    /** L'ordre est celui du kit : Selected est un index sauvegarde, ajouter en fin de liste. */
    public enum Technique {
        DIVE("shadow_dive", 30, 120, 0, Spell.NpcRole.MOBILITY, 4, 28),
        BIND("shadow_bind", 40, 180, 10, Spell.NpcRole.CONTROL, 0, 24),
        CORRIDOR("shadow_corridor", 45, 280, 0, Spell.NpcRole.MOBILITY, 16, 64),
        GARDEN("dark_garden_invitation", 70, 360, 24, Spell.NpcRole.AREA, 0, 9),
        PRISON("dark_prison_hunting_ground", 80, 800, 0, Spell.NpcRole.BUFF, 0, 10),
        CANIS("unite_canis", 50, 160, 5, Spell.NpcRole.BUFF, 0, 10),
        EQUUS("unite_equus", 50, 160, 18, Spell.NpcRole.COUNTER, 0, 7),
        FELIS("unite_felis", 50, 100, 7, Spell.NpcRole.RANGED, 0, 10),
        GALLUS("unite_gallus", 50, 240, 12, Spell.NpcRole.AREA, 0, 12),
        MONUMENT("monument_of_atonement", 150, 1200, 60, Spell.NpcRole.CONTROL, 0, 16),
        /** Ultime cinematique : Nacht reste engage jusqu'a sa liberation (voir FourDevilsTimeline). */
        FOUR_DEVILS("unite_four_devils", 260, 1800, 90, Spell.NpcRole.AREA, 0, 64);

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

        /** Forme que ce sort prend, ou null. */
        Form form() {
            return switch (this) {
                case CANIS -> NachtForms.CANIS;
                case EQUUS -> NachtForms.EQUUS;
                case FELIS -> NachtForms.FELIS;
                case GALLUS -> NachtForms.GALLUS;
                default -> null;
            };
        }
    }

    /** Charge de l'entrave : la flaque s'etend de {@link ShadowCombat#BIND_MIN} a {@link ShadowCombat#BIND_MAX} blocs. */
    private static final int BIND_CHARGE = 30;

    private static final class ShadowSpell extends Spell {
        private final Technique technique;

        ShadowSpell(Technique technique) {
            super(builderFor(technique));
            this.technique = technique;
        }

        private static Builder builderFor(Technique technique) {
            Builder builder = builder(technique.id).mana(technique.mana).cooldown(technique.cooldown);
            return switch (technique) {
                case BIND -> builder.charge(BIND_CHARGE).manaZone();
                case GARDEN -> builder.manaZone();
                case FOUR_DEVILS -> builder.charge(FourDevilsTimeline.CHARGE).ultimate();
                default -> builder;
            };
        }

        @Override public float baseDamage() { return technique.damage; }
        @Override public NpcUse npcUse() { return technique.use; }
        @Override public boolean interruptibleCharge() { return technique == Technique.FOUR_DEVILS; }

        @Override
        public void startCharge(ServerPlayer caster) {
            if (technique == Technique.FOUR_DEVILS) FourDevils.charge(caster);
        }

        @Override
        public boolean cast(ServerPlayer caster, SpellContext context) {
            if (technique == Technique.FOUR_DEVILS) {
                return context.charge() * maxChargeTicks() >= FourDevilsTimeline.MIN_CHARGE
                        && FourDevils.start(caster, SpellUtil.aimPoint(caster, FourDevilsTimeline.LENGTH), scaledDamage(context));
            }
            double range = Math.max(technique.use.maxRange(), 12);
            LivingEntity target = SpellUtil.raycastEntity(caster, range, entity -> entity instanceof LivingEntity living
                    && ShadowCombat.canHit(caster, living)) instanceof LivingEntity living ? living : null;
            Vec3 aim = target != null ? target.position() : SpellUtil.aimPoint(caster, range);
            return ShadowCombat.begin(caster, technique, target, aim, scaledDamage(context), context.charge());
        }

        @Override
        public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
            double distance = caster.distanceTo(target);
            if (distance < technique.use.minRange() || distance > technique.use.maxRange()
                    || !caster.hasLineOfSight(target) || ShadowCombat.held(target)) return false;
            return switch (technique) {
                case FOUR_DEVILS -> caster.mayUseUltimate(target)
                        && FourDevils.start(caster, target.position(), technique.damage);
                // Le tombeau acheve : il attend un adversaire entame.
                case MONUMENT -> target.getHealth() < target.getMaxHealth() * .7f && begin(caster, target, 0);
                case PRISON -> !ShadowCombat.hunting(caster) && begin(caster, target, 0);
                case CANIS, EQUUS, FELIS, GALLUS -> mayUnite(caster) && begin(caster, target, 0);
                case BIND -> begin(caster, target, caster.getRandom().nextFloat());
                default -> begin(caster, target, 0);
            };
        }

        private boolean begin(RpgNpcEntity caster, LivingEntity target, float charge) {
            return ShadowCombat.begin(caster, technique, target, target.position(), technique.damage, charge);
        }

        /** Un PNJ garde chaque Union assez longtemps pour qu'on la voie avant d'en prendre une autre. */
        private boolean mayUnite(RpgNpcEntity caster) {
            Form current = Forms.active(caster);
            return current == null || current == technique.form() || current == NachtForms.FOUR
                    || Forms.remaining(caster) < current.duration() - NachtForms.NPC_STAY;
        }
    }
}
