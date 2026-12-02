package com.blackclover.mod.item;

import com.blackclover.mod.BlackClover;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Cape du Taureau noir : une armure de torse sans defense ni durabilite. Elle n'a qu'un role visuel :
 * le modele de Yami affiche sa cape tant que l'objet occupe l'emplacement du torse.
 */
public final class YamiBullCape {
    public static final ArmorMaterial MATERIAL = new ArmorMaterial() {
        @Override public int getDurabilityForType(ArmorItem.Type type) { return 0; }
        @Override public int getDefenseForType(ArmorItem.Type type) { return 0; }
        @Override public int getEnchantmentValue() { return 0; }
        @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_LEATHER; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.EMPTY; }
        @Override public String getName() { return BlackClover.MODID + ":yami_bull_cape"; }
        @Override public float getToughness() { return 0; }
        @Override public float getKnockbackResistance() { return 0; }
    };

    private YamiBullCape() {}

    public static ArmorItem create(Item.Properties properties) {
        return new ArmorItem(MATERIAL, ArmorItem.Type.CHESTPLATE, properties);
    }

    /** La cape est-elle portee dans l'emplacement du torse ? */
    public static boolean worn(LivingEntity entity) {
        ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        return chest.is(ModItems.YAMI_BULL_CAPE.get());
    }
}
