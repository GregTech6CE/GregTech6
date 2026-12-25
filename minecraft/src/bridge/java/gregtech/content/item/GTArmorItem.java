package gregtech.content.item;

import gregtech.content.registry.ArmorMaterialBridge;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/**
 * Thin {@link ArmorItem} adapter unifying {@link ArmorMaterialBridge.Handle} binding and armor
 * texture resolution across 1.20.1 / 1.21.1 without holding gameplay state.
 */
public abstract class GTArmorItem extends ArmorItem {
    protected GTArmorItem(ArmorMaterialBridge.Handle material, Type type, Properties properties) {
//? if >=1.21.1 {
        /*super(
                material.holder(),
                type,
                material.durability() > 0 ? properties.durability(material.durability()) : properties);
*///?} else {
        super(material.material(), type, properties);
//?}
    }

//? if >=1.21.1 {
    /*@Override
    public @Nullable ResourceLocation getArmorTexture(
            ItemStack stack,
            Entity entity,
            EquipmentSlot slot,
            net.minecraft.world.item.ArmorMaterial.Layer layer,
            boolean innerModel) {
        ResourceLocation custom = onGetArmorTexture(stack, entity, slot, innerModel);
        return custom != null ? custom : super.getArmorTexture(stack, entity, slot, layer, innerModel);
    }
*///?} else {
    @Override
    public @Nullable String getArmorTexture(
            ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        ResourceLocation custom = onGetArmorTexture(stack, entity, slot, false);
        return custom != null ? custom.toString() : super.getArmorTexture(stack, entity, slot, type);
    }
//?}

    /** Returning non-null overrides the armor layer texture path across 1.20.1 / 1.21.1. */
    @Nullable
    protected ResourceLocation onGetArmorTexture(
            ItemStack stack, Entity entity, EquipmentSlot slot, boolean innerModel) {
        return null;
    }
}
