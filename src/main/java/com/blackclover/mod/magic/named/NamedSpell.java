package com.blackclover.mod.magic.named;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Sort d'un PNJ nomme : une portee, un role pour l'IA commune, et un geste pendant lequel le lanceur ne bouge plus. */
public final class NamedSpell extends Spell {
    /** Effet du sort, une fois la cible a portee et en vue. Faux s'il ne peut pas partir. */
    @FunctionalInterface
    interface Effect { boolean start(RpgNpcEntity caster, LivingEntity target); }

    private final NpcUse use;
    private final int commitTicks;
    private final Effect effect;
    private final java.util.function.Predicate<RpgNpcEntity> assists;

    NamedSpell(String id, int mana, int cooldown, NpcUse use, int commitTicks, Effect effect) {
        this(id, mana, cooldown, use, commitTicks, effect, caster -> false);
    }

    /** {@code assists} : pour un sort de role HEAL, le lancer aussi en bonne sante (Rades leve ses morts d'entree). */
    NamedSpell(String id, int mana, int cooldown, NpcUse use, int commitTicks, Effect effect, java.util.function.Predicate<RpgNpcEntity> assists) {
        super(builder(id).mana(mana).cooldown(cooldown));
        this.use = use;
        this.commitTicks = commitTicks;
        this.effect = effect;
        this.assists = assists;
    }

    @Override public boolean npcAssists(RpgNpcEntity caster) { return assists.test(caster); }

    /** Duree du geste : le lanceur reste sur place, ce qui laisse le temps de s'ecarter ou de le punir. */
    public int commitTicks() { return commitTicks; }

    @Override public NpcUse npcUse() { return use; }

    /** Les joueurs n'ont pas acces a cette magie. */
    @Override public boolean cast(ServerPlayer caster, SpellContext context) { return false; }

    @Override
    public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
        double range = use.maxRange() + .5;
        return caster.distanceToSqr(target) <= range * range
                && (use.role() == NpcRole.HEAL || caster.hasLineOfSight(target)) && effect.start(caster, target);
    }
}
