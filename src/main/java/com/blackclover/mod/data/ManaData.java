package com.blackclover.mod.data;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.rpg.RpgConfig;
import com.blackclover.mod.rpg.RpgProfile;
import com.blackclover.mod.rpg.RpgStat;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/** Donnees magiques d'un joueur : mana, niveau, attribut, sort choisi, temps de recharge, temps stocke. */
public class ManaData {
    public static final int MAX_LEVEL = 50;
    public static final int MAX_STORED_TIME = 100;

    private ResourceLocation attributeId;
    private float mana = 100;
    private int level = 1;
    private int xp = 0;
    private final RpgProfile rpg = new RpgProfile();
    private int selected = 0;
    private int storedTime = 0;
    /** id du sort -> tick de jeu ou la recharge se termine. */
    private final Map<String, Long> cooldownEnds = new HashMap<>();
    /** Peau de mana tombee a sec (voir {@code ManaSkin}) : sauvegardee, pour qu'une reconnexion ne la rende pas. */
    private boolean skinBroken;

    // Etat transitoire (non sauvegarde)
    private long chargeStart = -1;
    private long holdStart = -1;
    private int holdSpell = -1;
    private int barrageSpell = -1;
    private long barragePaid = 0;
    private int chargeSpell = -1;
    private boolean dirty = true;
    private long regenBlockedUntil = 0;

    /** Bloque la regeneration de mana jusqu'a ce tick de jeu (contrecoup de l'ultime). */
    public void blockRegenUntil(long gameTime) { regenBlockedUntil = Math.max(regenBlockedUntil, gameTime); }
    public boolean regenBlocked(long gameTime) { return gameTime < regenBlockedUntil; }

    public MagicAttribute attribute() { return MagicAttributes.get(attributeId); }
    public ResourceLocation attributeId() { return attributeId; }

    public void setAttribute(ResourceLocation id) {
        changeAttribute(id);
        cooldownEnds.clear();
    }

    public void rebindAttribute(ResourceLocation id) {
        if (!java.util.Objects.equals(attributeId, id)) changeAttribute(id);
    }

    private void changeAttribute(ResourceLocation id) {
        this.attributeId = id;
        rpg.markDirty();
        this.selected = 0;
        cancelCharge();
        // Les indices de sorts changent avec l'attribut : une rafale tenue ne doit pas suivre.
        cancelBarrage();
        dirty = true;
    }

    public float mana() { return mana; }
    public RpgProfile rpg() { return rpg; }

    public int maxMana() {
        return BCConfig.BASE_MAX_MANA.get() + BCConfig.MANA_PER_LEVEL.get() * (level - 1)
                + (int) Math.round(rpg.bonus(RpgStat.MANA));
    }
    public void setMana(float v) {
        float n = Mth.clamp(v, 0, maxMana());
        if (n != mana) { mana = n; dirty = true; }
    }
    public void addMana(float v) { setMana(mana + v); }

    public int level() { return level; }
    public void setLevel(int v) { level = Mth.clamp(v, 1, MAX_LEVEL); xp = 0; setMana(mana); dirty = true; rpg.markDirty(); }
    public int xp() { return xp; }
    public int xpForNextLevel() { return RpgConfig.XP_BASE.get() + RpgConfig.XP_STEP.get() * level; }

    /** Ajoute de l'experience RPG. Renvoie true si le joueur monte de niveau. */
    public boolean addXp(int amount) {
        if (level >= MAX_LEVEL || amount <= 0) return false;
        rpg.markDirty();
        xp = (int) Math.min(Integer.MAX_VALUE, (long) xp + amount);
        boolean up = false;
        while (level < MAX_LEVEL && xp >= xpForNextLevel()) {
            xp -= xpForNextLevel();
            level++;
            rpg.grantPoints(RpgConfig.POINTS_PER_LEVEL.get());
            up = true;
        }
        dirty = true;
        if (level == MAX_LEVEL) xp = 0;
        return up;
    }

    public int storedTime() { return storedTime; }
    public void setStoredTime(int v) {
        int n = Mth.clamp(v, 0, MAX_STORED_TIME);
        if (n != storedTime) { storedTime = n; dirty = true; }
    }
    public void addStoredTime(int v) { setStoredTime(storedTime + v); }

    public int selected() { return selected; }
    public void cycle(int dir) {
        MagicAttribute attr = attribute();
        if (attr == null || attr.spells().isEmpty()) return;
        selected = Math.floorMod(selected + dir, attr.spells().size());
        cancelCharge();
        dirty = true;
    }
    public Spell selectedSpell() {
        MagicAttribute attr = attribute();
        return attr == null ? null : attr.spell(selected);
    }

    /** Sort de l'attribut courant a cet indice, ou null : pour retrouver celui qui porte une rafale tenue. */
    public Spell spellAt(int index) {
        MagicAttribute attr = attribute();
        return attr == null ? null : attr.spell(index);
    }

    public int cooldownRemaining(Spell spell, long gameTime) { return cooldownRemaining(spell.id(), gameTime); }
    public int cooldownRemaining(String id, long gameTime) {
        Long end = cooldownEnds.get(id);
        return end == null ? 0 : (int) Math.max(0, end - gameTime);
    }
    public void startCooldown(Spell spell, long gameTime, int ticks) { startCooldown(spell.id(), gameTime, ticks); }
    public void startCooldown(String id, long gameTime, int ticks) {
        cooldownEnds.put(id, gameTime + ticks);
        dirty = true;
    }
    public void clearCooldowns() { cooldownEnds.clear(); dirty = true; }

    public boolean isCharging() { return chargeStart >= 0; }
    public long chargeStart() { return chargeStart; }
    public int chargeSpell() { return chargeSpell; }
    public void startCharge(long gameTime, int spellIndex) { chargeStart = gameTime; chargeSpell = spellIndex; dirty = true; }
    public void cancelCharge() {
        cancelHold();
        if (chargeStart >= 0) dirty = true;
        chargeStart = -1;
        chargeSpell = -1;
    }

    /** Maintien d'un sort qui se relance (aucun champ sauvegarde). */
    public boolean isHolding() { return holdStart >= 0; }
    public long holdStart() { return holdStart; }
    public int holdSpell() { return holdSpell; }
    public void startHold(long gameTime, int spellIndex) { holdStart = gameTime; holdSpell = spellIndex; }
    public void cancelHold() { holdStart = -1; holdSpell = -1; }

    /** Rafale tenue : le sort qui la porte et le dernier palier paye (aucun champ sauvegarde). */
    public int barrageSpell() { return barrageSpell; }
    public long barragePaid() { return barragePaid; }
    public void startBarrage(int spellIndex, long gameTime) { barrageSpell = spellIndex; barragePaid = gameTime; }
    public void payBarrage(long gameTime) { barragePaid = gameTime; }
    public void cancelBarrage() { barrageSpell = -1; }

    public boolean skinBroken() { return skinBroken; }
    public void setSkinBroken(boolean broken) { if (skinBroken != broken) { skinBroken = broken; dirty = true; } }

    public boolean isDirty() { return dirty; }
    public void markDirty() { dirty = true; }
    public void clearDirty() { dirty = false; }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (attributeId != null) tag.putString("Attribute", attributeId.toString());
        tag.putFloat("Mana", mana);
        tag.putInt("Level", level);
        tag.putInt("Xp", xp);
        tag.putInt("Selected", selected);
        tag.putInt("StoredTime", storedTime);
        tag.put("Rpg", rpg.save());
        if (skinBroken) tag.putBoolean("ManaSkinBroken", true);
        return tag;
    }

    public void load(CompoundTag tag) {
        attributeId = tag.contains("Attribute") ? ResourceLocation.tryParse(tag.getString("Attribute")) : null;
        level = Mth.clamp(tag.getInt("Level"), 1, MAX_LEVEL);
        xp = Math.max(0, tag.getInt("Xp"));
        rpg.load(tag.getCompound("Rpg"), level);
        selected = tag.getInt("Selected");
        storedTime = Mth.clamp(tag.getInt("StoredTime"), 0, MAX_STORED_TIME);
        skinBroken = tag.getBoolean("ManaSkinBroken");
        float savedMana = tag.contains("Mana") ? tag.getFloat("Mana") : maxMana();
        mana = Float.isFinite(savedMana) ? Mth.clamp(savedMana, 0, maxMana()) : maxMana();
        dirty = true;
    }

    public void copyFrom(ManaData other) {
        load(other.save());
        cooldownEnds.putAll(other.cooldownEnds);
    }
}
