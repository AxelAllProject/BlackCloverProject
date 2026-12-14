package com.blackclover.mod.client;

import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.network.SyncManaPacket;
import net.minecraft.resources.ResourceLocation;

/** Copie cote client de l'etat magique du joueur local (remplie par SyncManaPacket). */
public final class ClientManaData {
    private static MagicAttribute attribute;
    private static float mana;
    private static int maxMana = 100;
    private static int level = 1;
    private static int xp;
    private static int xpNext = 150;
    private static int storedTime;
    private static int maxStoredTime = 100;
    private static int selected;
    private static float charge = -1f;
    private static int[] cooldowns = new int[0];
    private static int arts;
    private static int zoneCooldown;

    private ClientManaData() {}

    public static void apply(SyncManaPacket p) {
        attribute = p.attribute().isEmpty() ? null : MagicAttributes.get(ResourceLocation.tryParse(p.attribute()));
        mana = p.mana();
        maxMana = p.maxMana();
        level = p.level();
        xp = p.xp();
        xpNext = p.xpNext();
        storedTime = p.storedTime();
        maxStoredTime = p.maxStoredTime();
        selected = p.selected();
        charge = p.charge();
        cooldowns = p.cooldowns();
        arts = p.arts();
        zoneCooldown = p.zoneCooldown();
    }

    /** Avance l'etat local entre deux synchronisations (recharges, charge). */
    public static void tick() {
        for (int i = 0; i < cooldowns.length; i++) if (cooldowns[i] > 0) cooldowns[i]--;
        if (zoneCooldown > 0) zoneCooldown--;
        Spell spell = selectedSpell();
        if (charge >= 0 && spell != null && spell.chargeable()) {
            charge = Math.min(1f, charge + 1f / spell.maxChargeTicks());
        }
    }

    public static void reset() {
        attribute = null;
        cooldowns = new int[0];
        charge = -1f;
        arts = 0;
        zoneCooldown = 0;
    }

    public static MagicAttribute attribute() { return attribute; }
    public static float mana() { return mana; }
    public static int maxMana() { return maxMana; }
    public static int level() { return level; }
    public static int xp() { return xp; }
    public static int xpNext() { return xpNext; }
    public static int storedTime() { return storedTime; }
    public static int maxStoredTime() { return maxStoredTime; }
    public static int selected() { return selected; }
    public static float charge() { return charge; }
    /** Peau et Zone de mana : un des bits de {@link SyncManaPacket}. */
    public static boolean art(int flag) { return (arts & flag) != 0; }
    public static int zoneCooldown() { return zoneCooldown; }
    public static boolean charging() { return charge >= 0; }

    public static Spell selectedSpell() {
        return attribute == null ? null : attribute.spell(selected);
    }

    public static int cooldown(int index) {
        return index >= 0 && index < cooldowns.length ? cooldowns[index] : 0;
    }
}
