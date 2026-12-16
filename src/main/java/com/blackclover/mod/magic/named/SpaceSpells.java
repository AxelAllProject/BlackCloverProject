package com.blackclover.mod.magic.named;

import com.blackclover.mod.entity.NamedBoltEntity;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.Spell.NpcRole;
import com.blackclover.mod.magic.Spell.NpcUse;

import java.util.List;

/**
 * Magie spatiale de Valtos (docs/gameplay/ATTAQUE_CAPITALE.md). Ses trous dans l'espace tirent de cote, encerclent, et
 * l'emportent loin de qui l'approche. Chaque porte s'ouvre avant de servir : on la voit, on s'ecarte.
 */
public final class SpaceSpells {
    public static final String SHOT = "gate_shot", BARRAGE = "gate_barrage", STEP = "gate_step";
    /** Portes de l'encerclement, et leur distance au centre, en blocs. */
    public static final int GATES = 5;
    public static final float RING = 3.8f;

    private SpaceSpells() {}

    static List<Spell> all() {
        return List.of(
                new NamedSpell(SHOT, 18, 70, new NpcUse(NpcRole.RANGED, 3, 18), 14, (caster, target) ->
                        NamedBoltEntity.throughGate(caster, target, NamedMagic.damage(caster, 1.15))),
                new NamedSpell(BARRAGE, 30, 240, new NpcUse(NpcRole.CONTROL, 0, 14), 20, (caster, target) ->
                        NamedFieldEntity.under(caster, target, NamedFieldEntity.Kind.SPACE_BARRAGE, NamedMagic.damage(caster, 1.5))),
                // Contre : quand on le serre de pres, il passe une porte et reparait cinq a dix blocs plus loin.
                new NamedSpell(STEP, 16, 200, new NpcUse(NpcRole.COUNTER, 0, 4), 4, (caster, target) ->
                        SmokeSpells.blink(caster, target, NamedFieldEntity.Kind.SPACE_GATE, 10, 5)));
    }
}
