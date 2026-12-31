package gregtech.content.item;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.item.TooltipItem;
import gregtech.client.MaterialTooltips;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialPresentation;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.tool.MaterialEnchantmentStacks;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * One registered item per (prefix, material) pair.
 * <p>
 * Material data lives on the {@link Item} instance (registry identity), not on stack NBT.
 */
public class MaterialItem extends Item
        implements gregtech.engine.material.MaterialFormItem, gregtech.engine.material.MaterialTint, TooltipItem {
    private final MaterialPrefix prefix;
    private final GTMaterial material;

    public MaterialItem(Properties properties, MaterialPrefix prefix, GTMaterial material) {
        super(properties);
        this.prefix = prefix;
        this.material = material;
    }

    @Override
    public gregtech.engine.material.FormIdentity declaredForm() {
        return gregtech.engine.material.FormIdentity.item(prefix, material);
    }

    public static GTMaterial getMaterial(ItemStack stack) {
        var form = ItemMaterialForms.itemForm(stack);
        return form == null ? GTMaterialRegistry.get("NULL") : form.material();
    }

    public static MaterialPrefix getPrefix(ItemStack stack) {
        var form = ItemMaterialForms.itemForm(stack);
        return form == null ? null : form.prefix();
    }

    /** PrefixItemProjectile consumes ammunition used in a living-entity melee attack. */
    public static boolean consumeAmmoOnAttack(
            ItemStack stack,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.entity.Entity target) {
        if (player.level().isClientSide || MaterialEnchantmentStacks.ammunitionForm(stack) == null) return false;
        MaterialEnchantmentStacks.applyAmmo(stack, player.level());
        if (!player.getAbilities().instabuild && target instanceof net.minecraft.world.entity.LivingEntity)
            stack.shrink(1);
        return false;
    }

    @Override
    public boolean onLeftClickEntity(
            ItemStack stack,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.entity.Entity target) {
        return consumeAmmoOnAttack(stack, player, target);
    }

    @Override
    public void inventoryTick(
            ItemStack stack,
            net.minecraft.world.level.Level level,
            net.minecraft.world.entity.Entity entity,
            int slot,
            boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (!level.isClientSide && prefix.hasEmptyAmmunitionForm()) MaterialEnchantmentStacks.applyAmmo(stack, level);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return false;
    }

    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
        return RockItemPlacement.place(context);
    }

    @Override
    public Component getName(ItemStack stack) {
        if ("Empty".equals(material.getName()) && prefix.hasEmptyAmmunitionForm())
            return MaterialPresentation.formName(
                    prefix.getName(), material, Component.translatable(getDescriptionId() + "_empty"));
        Component fallback = prefix.isAddon()
                ? Component.translatableWithFallback(
                        getDescriptionId(),
                        prefix.displayPrefix() + "%s" + prefix.displaySuffix(),
                        MaterialPresentation.name(material))
                : Component.translatable(getDescriptionId(), MaterialPresentation.name(material));
        return MaterialPresentation.formName(prefix.getName(), material, fallback);
    }

    @Override
    public String getDescriptionId() {
        if (prefix.isAddon()) return "item." + prefix.itemNamespace() + "." + prefix.getRegistryName();
        return "item." + GregTechIdentity.REGISTRY_NAMESPACE + "." + prefix.getRegistryName();
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        MaterialTooltips.append(stack, material, prefix, tooltip, flag);
    }

    public int getTintColor() {
        return 0xFF000000 | (material.getColor() & 0xFFFFFF);
    }
}
