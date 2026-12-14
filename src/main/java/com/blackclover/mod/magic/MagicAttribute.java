package com.blackclover.mod.magic;

import com.blackclover.mod.data.ManaData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/** Un attribut magique (lie a un grimoire) et sa liste de sorts. */
public abstract class MagicAttribute {
    private final ResourceLocation id;
    private final int color;
    private final int leaves;
    private List<Spell> spells = List.of();

    protected MagicAttribute(ResourceLocation id, int color, int leaves) {
        this.id = id;
        this.color = color;
        this.leaves = leaves;
    }

    public ResourceLocation id() { return id; }
    /** Couleur RGB utilisee par le HUD et les textes. */
    public int color() { return color; }
    /** Nombre de feuilles du trefle du grimoire. */
    public int leaves() { return leaves; }
    public List<Spell> spells() { return spells; }

    /** Whether this kit is available through the player grimoire catalog. */
    public boolean offeredToPlayers() { return true; }

    protected void setSpells(List<Spell> spells) { this.spells = List.copyOf(spells); }

    public Component displayName() {
        return Component.translatable("attribute.blackclover." + id.getPath());
    }

    public Spell spell(int index) {
        if (spells.isEmpty()) return null;
        return spells.get(Math.floorMod(index, spells.size()));
    }

    /** Nom du modele Blockbench du grimoire flottant (geo/<nom>.geo.json, textures/item/<nom>.png). */
    public String grimoireModel() { return id.getPath() + "_grimoire"; }

    /** L'attribut utilise-t-il la ressource secondaire « Temps stocke » (affichee dans le HUD) ? */
    public boolean usesStoredTime() { return false; }

    /**
     * Point d'accroche : multiplicateur des degats des sorts de cet attribut (1 = normal).
     * Sert aux etats propres a une magie, comme la Lune noire. La Zone de mana, commune, s'y ajoute dans SpellUtil.
     */
    public float powerFactor(ServerPlayer caster) { return 1f; }

    /** Point d'accroche : multiplicateur de la portee de visee des sorts de cet attribut (1 = normale). */
    public float rangeFactor(ServerPlayer caster) { return 1f; }

    /** Point d'accroche : appele chaque tick serveur pour un joueur de cet attribut. */
    public void onPlayerTick(ServerPlayer player, ManaData data) {}

    /** End ongoing effects that require this attribute to stay equipped. */
    public void onUnequipped(ServerPlayer player) {}

    /** Point d'accroche : un coup de poing ou d'arme renforce au mana vient de toucher. */
    public void onReinforcedHit(ServerPlayer player, LivingEntity target, ManaData data) {}
}
