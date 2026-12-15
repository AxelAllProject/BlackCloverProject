package com.blackclover.mod.form;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.rpg.StoryUnlock;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Forme d'un personnage : une apparence, des modificateurs, une duree et la capacite de l'histoire qui l'ouvre
 * (docs/technique/ARCHITECTURE.md, « Formes »). Se declare une fois par {@link Forms#register}, se prend par
 * {@link Forms#enter}. Meme regle pour le joueur et le PNJ, sauf la capacite de l'histoire, qui ne retient que le joueur.
 */
public final class Form {
    /** Moments d'une forme, cote serveur. {@link #end} part toujours, quelle que soit la raison de la fin. */
    public interface Behavior {
        default void enter(LivingEntity entity) {}
        default void tick(LivingEntity entity) {}
        default void end(LivingEntity entity, Forms.End reason) {}
    }

    record Modifier(Attribute attribute, AttributeModifier value) {}

    private final ResourceLocation id;
    private final String model, grimoire;
    private final boolean keyed;
    private final float manaEntry, manaUpkeep;
    private final int color, duration, cooldown;
    private final float power, damageTaken;
    private final StoryUnlock unlock;
    private final ResourceLocation magic;
    private final CombatStyle style;
    private final List<Modifier> modifiers;
    private final Behavior behavior;

    private Form(Builder builder) {
        id = builder.id;
        model = builder.model;
        grimoire = builder.grimoire;
        keyed = builder.keyed;
        manaEntry = builder.manaEntry;
        manaUpkeep = builder.manaUpkeep;
        color = builder.color;
        duration = builder.duration;
        cooldown = builder.cooldown;
        power = builder.power;
        damageTaken = builder.damageTaken;
        unlock = builder.unlock;
        magic = builder.magic;
        style = builder.style;
        modifiers = List.copyOf(builder.modifiers);
        behavior = builder.behavior;
    }

    public ResourceLocation id() { return id; }
    /** Nom du modele Blockbench (geo, animations et textures/entity), ou null : le corps de base reste. */
    public String model() { return model; }
    /** Modele du grimoire flottant de cette forme, ou null : celui de la magie reste. */
    public String grimoire() { return grimoire; }
    /** La touche commune de forme la prend-elle ({@link Forms#toggle}) ? Non si un sort la donne. */
    public boolean keyed() { return keyed; }
    /** Part de la reserve de mana payee a l'entree par un joueur. */
    public float manaEntry() { return manaEntry; }
    /** Part de la reserve de mana payee chaque seconde par un joueur ; a sec, la forme tombe. */
    public float manaUpkeep() { return manaUpkeep; }
    public int color() { return color; }
    /** Duree en ticks ; 0 : sans limite, jusqu'a {@link Forms#exit}. */
    public int duration() { return duration; }
    /** Recharge en ticks, comptee depuis la fin de la forme. */
    public int cooldown() { return cooldown; }
    /** Multiplicateur des degats des sorts et de la melee. */
    public float power() { return power; }
    /** Part des degats recus : .5 divise par deux. */
    public float damageTaken() { return damageTaken; }
    /** Capacite de l'histoire exigee d'un joueur, ou null. */
    public StoryUnlock unlock() { return unlock; }
    /** Magie qui porte cette forme, ou null : un joueur qui en change la perd. */
    public ResourceLocation magic() { return magic; }
    /** Style de melee impose par la forme, sans objet en main (epee d'ombre), ou null : celui du porteur. */
    public CombatStyle style() { return style; }
    public Component displayName() { return Component.translatable("form." + id.getNamespace() + "." + id.getPath()); }

    List<Modifier> modifiers() { return modifiers; }
    Behavior behavior() { return behavior; }

    public static Builder builder(String id) {
        return new Builder(ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, id));
    }

    public static final class Builder {
        private final ResourceLocation id;
        private String model, grimoire;
        private boolean keyed;
        private float manaEntry, manaUpkeep;
        private int color = 0xFFFFFF, duration, cooldown;
        private float power = 1, damageTaken = 1;
        private StoryUnlock unlock;
        private ResourceLocation magic;
        private CombatStyle style;
        private final List<Modifier> modifiers = new ArrayList<>();
        private Behavior behavior = new Behavior() {};

        private Builder(ResourceLocation id) { this.id = id; }

        public Builder model(String value) { model = value; return this; }
        public Builder grimoire(String value) { grimoire = value; return this; }
        public Builder keyed() { keyed = true; return this; }
        /** Cout d'un joueur, en parts de sa reserve : a l'entree, puis par seconde. Un PNJ ne paie pas. */
        public Builder mana(float entry, float perSecond) { manaEntry = entry; manaUpkeep = perSecond; return this; }
        public Builder color(int value) { color = value; return this; }
        public Builder duration(int ticks) { duration = ticks; return this; }
        public Builder cooldown(int ticks) { cooldown = ticks; return this; }
        public Builder power(float value) { power = value; return this; }
        public Builder damageTaken(float value) { damageTaken = value; return this; }
        public Builder unlock(StoryUnlock value) { unlock = value; return this; }
        public Builder magic(ResourceLocation value) { magic = value; return this; }
        public Builder style(CombatStyle value) { style = value; return this; }
        public Builder behavior(Behavior value) { behavior = value; return this; }

        /** Modificateur d'attribut, transitoire : il n'entre jamais dans une sauvegarde. */
        public Builder modifier(Attribute attribute, double amount, AttributeModifier.Operation operation) {
            UUID key = UUID.nameUUIDFromBytes((id + "/" + attribute.getDescriptionId()).getBytes());
            modifiers.add(new Modifier(attribute, new AttributeModifier(key, "Black Clover form " + id.getPath(), amount, operation)));
            return this;
        }

        public Form build() { return new Form(this); }
    }
}
