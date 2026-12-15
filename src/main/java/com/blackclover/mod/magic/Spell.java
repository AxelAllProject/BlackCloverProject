package com.blackclover.mod.magic;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Un sort generique. Chaque attribut magique fournit une liste ordonnee de sorts.
 * Les degats montent avec le cout en mana, la charge et le niveau du lanceur.
 */
public abstract class Spell {
    private final String id;
    private final int manaCost;
    private final int cooldownTicks;
    private final int maxChargeTicks;
    private final int storedTimeCost;
    private final boolean ultimate;
    private final boolean manaZone;

    protected Spell(Builder b) {
        this.id = b.id;
        this.manaCost = b.manaCost;
        this.cooldownTicks = b.cooldownTicks;
        this.maxChargeTicks = b.maxChargeTicks;
        this.storedTimeCost = b.storedTimeCost;
        this.ultimate = b.ultimate;
        this.manaZone = b.manaZone;
    }

    public String id() { return id; }
    public int manaCost() { return manaCost; }
    public int cooldownTicks() { return cooldownTicks; }
    public int maxChargeTicks() { return maxChargeTicks; }
    public boolean chargeable() { return maxChargeTicks > 0; }

    /** Duree maximale d'un maintien qui relance le sort a chaque fin de recharge (0 : le sort ne se relance pas). */
    public int holdRepeatTicks() { return 0; }
    public int storedTimeCost() { return storedTimeCost; }
    public boolean isUltimate() { return ultimate; }

    /** Dans la Zone de mana de son lanceur, ce sort part du point vise au lieu de la main ({@code ManaZone.origin}). */
    public boolean manaZone() { return manaZone; }

    public Component displayName() {
        return Component.translatable("spell.blackclover." + id);
    }

    /** Degats de base derives du cout : plus un sort coute cher, plus il frappe fort. */
    public float baseDamage() {
        return manaCost * 0.2f;
    }

    /** Degats finaux selon la charge (0..1) et le niveau du lanceur. A equilibrer en jeu. */
    public float scaledDamage(SpellContext ctx) {
        float charge = 1f + 0.75f * ctx.charge();
        float level = 1f + 0.03f * (ctx.level() - 1);
        return baseDamage() * charge * level;
    }

    /**
     * Lance le sort cote serveur. Renvoie true si le sort a reellement ete lance :
     * le mana, le temps stocke et le temps de recharge ne sont consommes que dans ce cas.
     */
    public abstract boolean cast(ServerPlayer caster, SpellContext ctx);

    /** Un PNJ veut-il lancer ce soin pour un allie, meme en bonne sante ? */
    public boolean npcAssists(com.blackclover.mod.entity.RpgNpcEntity caster) { return false; }

    /**
     * Sort tenu : en s'accroupissant, le sort se lance a l'appui de la touche et continue tant qu'elle reste
     * enfoncee ({@link #holdStart}). Il s'arrete au relachement, quand le lanceur se releve, quand il change
     * de sort ou quand son mana ne paie plus l'entretien ({@link #holdUpkeepTicks}) ; sa recharge ne part
     * qu'a cet instant. Tout cela est tenu par {@code SpellCaster}.
     */
    public boolean holdable() { return false; }

    /** Demarre un sort tenu. Renvoie true si la rafale est partie : le premier palier est alors paye. */
    public boolean holdStart(ServerPlayer caster, SpellContext ctx) { return false; }

    /**
     * Entretien d'un sort tenu : nombre de ticks entre deux prelevements de {@link #manaCost()}. 0 signifie
     * qu'il n'y a rien a payer au-dela du lancement. C'est la limite reelle d'une rafale : la reserve de mana.
     */
    public int holdUpkeepTicks() { return 0; }

    /** Le maintien de ce sort est-il encore en cours pour ce lanceur ? */
    public boolean holdActive(ServerPlayer caster) { return false; }

    /** Fin d'un sort tenu : relachement, lanceur releve, sort change, mana epuise ou mort du lanceur. */
    public void holdEnd(ServerPlayer caster) {}

    /** Optional NPC entry point for spells whose targeting supports a mob. */
    public boolean castNpc(com.blackclover.mod.entity.RpgNpcEntity caster, LivingEntity target) { return false; }

    /** BUFF : renforcement de combat (Acceleration de Julius), lance au contact quand il n'est pas deja actif. */
    public enum NpcRole { RANGED, AREA, CONTROL, HEAL, COUNTER, MOBILITY, BUFF }

    public record NpcUse(NpcRole role, double minRange, double maxRange) {}

    /** Optional tactical hints. The spell still validates its effect when cast. */
    public NpcUse npcUse() { return null; }

    public int npcCooldownTicks() { return cooldownTicks(); }

    public boolean interruptibleCharge() { return false; }

    /** Appele une fois lorsque le serveur autorise la charge. */
    public void startCharge(ServerPlayer caster) {}

    /** Appele chaque tick pendant la charge (effets visuels de preparation). */
    public void chargeTick(ServerPlayer caster, SpellContext ctx) {}

    public static Builder builder(String id) { return new Builder(id); }

    public static final class Builder {
        final String id;
        int manaCost = 10;
        int cooldownTicks = 20;
        int maxChargeTicks = 0;
        int storedTimeCost = 0;
        boolean ultimate = false;
        boolean manaZone = false;

        Builder(String id) { this.id = id; }

        public Builder mana(int v) { manaCost = v; return this; }
        public Builder cooldown(int ticks) { cooldownTicks = ticks; return this; }
        public Builder charge(int ticks) { maxChargeTicks = ticks; return this; }
        public Builder storedTime(int v) { storedTimeCost = v; return this; }
        public Builder ultimate() { ultimate = true; return this; }
        public Builder manaZone() { manaZone = true; return this; }
    }
}
