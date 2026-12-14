package com.blackclover.mod.magic.element;

import com.blackclover.mod.entity.ElementBoltEntity;
import com.blackclover.mod.entity.ElementFieldEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Magie d'un mage sans nom : un projectile et une zone annoncee au sol, les memes pour les six elements. Reservee aux
 * PNJ. La puissance vient du rang du lanceur, puis de sa Magie (appliquee a tout degat magique par {@code RpgEvents}).
 */
public final class ElementMagic extends MagicAttribute {
    /** Puissance a partir de laquelle un mage maitrise la zone : un Apprenti (bandit) n'a que son projectile. */
    public static final double FIELD_POWER = 2;

    private final Element element;

    public ElementMagic(Element element) {
        super(element.magicId(), element.color(), 3);
        this.element = element;
        setSpells(List.of(new Bolt(element), new Field(element)));
    }

    public Element element() { return element; }

    @Override
    public boolean offeredToPlayers() { return false; }

    public static String boltId(Element element) { return element.magicId().getPath() + "_bolt"; }
    public static String fieldId(Element element) { return element.magicId().getPath() + "_field"; }

    /** Le rang suffit a savoir quels sorts un mage connait : sa fiche n'a pas a les lister. */
    public boolean knows(RpgNpcEntity npc, String spell) {
        return spell.equals(boltId(element)) || spell.equals(fieldId(element)) && npc.definition().rank().power() >= FIELD_POWER;
    }

    /** Degats d'un projectile selon le rang : 2,7 pour un Apprenti, 6 pour un Capitaine, avant l'element et la Magie. */
    public static float boltDamage(RpgNpcEntity caster, Element element) {
        return (float) (2.2 + .55 * caster.definition().rank().power()) * element.force();
    }

    /** La zone frappe une fois et demie plus fort : elle s'annonce et s'evite. */
    public static float fieldDamage(RpgNpcEntity caster, Element element) { return boltDamage(caster, element) * 1.5f; }

    private abstract static class ElementSpell extends Spell {
        final Element element;

        ElementSpell(Element element, Builder builder) {
            super(builder);
            this.element = element;
        }

        /** Les joueurs n'ont pas acces a cette magie. */
        @Override public boolean cast(ServerPlayer caster, SpellContext context) { return false; }
    }

    private static final class Bolt extends ElementSpell {
        static final double RANGE = 20;

        Bolt(Element element) { super(element, builder(boltId(element)).mana(10).cooldown(62)); }

        @Override public NpcUse npcUse() { return new NpcUse(NpcRole.RANGED, 3, RANGE); }

        @Override
        public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
            if (caster.distanceToSqr(target) > RANGE * RANGE || !caster.hasLineOfSight(target)) return false;
            ElementBoltEntity.launch(caster, target, element, boltDamage(caster, element));
            return true;
        }
    }

    private static final class Field extends ElementSpell {
        static final double RANGE = 13;

        Field(Element element) { super(element, builder(fieldId(element)).mana(24).cooldown(165)); }

        /** Les elements qui entravent servent a couper une fuite ou une charge ; les autres a blesser un groupe. */
        @Override public NpcUse npcUse() {
            return new NpcUse(switch (element) {
                case WIND, EARTH, ICE -> NpcRole.CONTROL;
                case FIRE, WATER, LIGHTNING -> NpcRole.AREA;
            }, 0, RANGE);
        }

        @Override
        public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
            return caster.distanceToSqr(target) <= RANGE * RANGE && caster.hasLineOfSight(target)
                    && ElementFieldEntity.open(caster, target, element, fieldDamage(caster, element));
        }
    }
}
