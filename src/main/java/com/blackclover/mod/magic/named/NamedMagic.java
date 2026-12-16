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

    /** Magie des spectres de Rades Spirito : il anime les morts. */
    public static NamedMagic wraith() { return new NamedMagic("wraith", 0x8FE0B4, WraithSpells.all()); }

    /** Magie spatiale de Valtos. */
    public static NamedMagic space() { return new NamedMagic("space", 0x9C7CE8, SpaceSpells.all()); }

    /** Magie de la gelee de Sally. */
    public static NamedMagic gel() { return new NamedMagic("gel", 0x7FD86A, GelSpells.all()); }

    /** Magie de la cendre de Catherine, sorciere qui vole la jeunesse des autres. */
    public static NamedMagic ash() { return new NamedMagic("ash", 0xA89A92, AshSpells.all()); }

    /** Ce qui reste de la magie des morts numerotes de Rades : un sort par corps. Pas de grimoire, ils sont morts. */
    public static NamedMagic corpse() { return new NamedMagic("corpse", 0x6E8C7A, CorpseSpells.all()); }

    @Override public boolean offeredToPlayers() { return false; }
    @Override public String grimoireModel() { return GRIMOIRE; }

    /** Meme echelle que les mages sans nom ({@code ElementMagic}) : le rang fait la force, la Magie s'y ajoute ensuite. */
    public static float damage(RpgNpcEntity caster, double force) {
        return (float) ((2.2 + .55 * caster.definition().rank().power()) * force);
    }
}
