package com.blackclover.mod.magic.named;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Magie d'un PNJ nomme que personne ne joue (docs/gameplay/PREMIERS_BOSS.md) : trois ou quatre sorts simples, annonces
 * et esquivables, ni ultime ni bloc casse, et le grimoire classique a trois feuilles, teinte a sa couleur.
 */
public final class NamedMagic extends MagicAttribute {
    public static final String GRIMOIRE = "classic_grimoire";

    private NamedMagic(String id, int color, List<Spell> spells) {
        super(ResourceLocation.fromNamespaceAndPath("blackclover", id), color, 3);
        setSpells(spells);
    }

    /** Magie des chaines de Revchi. */
    public static NamedMagic chain() { return new NamedMagic("chain", 0x8FA3B8, ChainSpells.all()); }

    /** Magie de la glace de Heath Grice. */
    public static NamedMagic ice() { return new NamedMagic("ice", 0x6FB4E0, IceSpells.all()); }

    /** Magie de la fumee de Lotus Whomalt. */
    public static NamedMagic smoke() { return new NamedMagic("smoke", 0x9A8FB0, SmokeSpells.all()); }

    /** Magie du cristal de Mars, flamme du phenix comprise. */
    public static NamedMagic crystal() { return new NamedMagic("crystal", 0x6FD8D4, CrystalSpells.all()); }

    @Override public boolean offeredToPlayers() { return false; }
    @Override public String grimoireModel() { return GRIMOIRE; }

    /** Meme echelle que les mages sans nom ({@code ElementMagic}) : le rang fait la force, la Magie s'y ajoute ensuite. */
    static float damage(RpgNpcEntity caster, double force) {
        return (float) ((2.2 + .55 * caster.definition().rank().power()) * force);
    }
}
