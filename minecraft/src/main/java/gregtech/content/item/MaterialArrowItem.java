package gregtech.content.item;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.item.GTArrowItem;
import gregtech.bridge.item.TooltipItem;
import gregtech.client.MaterialTooltips;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.entity.MaterialArrowEntity;
import gregtech.engine.material.MaterialFormItem;
import gregtech.engine.material.MaterialPresentation;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Native bow/crossbow ammunition retaining GT6's registered material identity. */
public final class MaterialArrowItem extends GTArrowItem
        implements MaterialFormItem, gregtech.engine.material.MaterialTint, TooltipItem {
    private final MaterialPrefix prefix;
    private final GTMaterial material;

    public MaterialArrowItem(Properties properties, MaterialPrefix prefix, GTMaterial material) {
        super(properties);
        this.prefix = prefix;
        this.material = material;
    }

    @Override
    public gregtech.engine.material.FormIdentity declaredForm() {
        return gregtech.engine.material.FormIdentity.item(prefix, material);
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
    public void inventoryTick(
            ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (!level.isClientSide) gregtech.engine.tool.MaterialEnchantmentStacks.applyAmmo(stack, level);
    }

    @Override
    protected AbstractArrow onCreateArrow(
            Level level, ItemStack ammo, LivingEntity shooter, @Nullable ItemStack weapon) {
        return new MaterialArrowEntity(level, shooter, ammo, weapon);
    }

    @Override
    protected Projectile onCreateDispenserProjectile(Level level, Position pos, ItemStack ammo, Direction direction) {
        var arrow = new MaterialArrowEntity(level, pos.x(), pos.y(), pos.z(), ammo);
        arrow.pickup = AbstractArrow.Pickup.ALLOWED;
        return arrow;
    }

    @Override
    public boolean onLeftClickEntity(
            ItemStack stack,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.entity.Entity target) {
        return MaterialItem.consumeAmmoOnAttack(stack, player, target);
    }

    @Override
    public Component getName(ItemStack stack) {
        if ("Empty".equals(material.getName()) && prefix.hasEmptyAmmunitionForm()) {
            return MaterialPresentation.formName(
                    prefix.getName(), material, Component.translatable(getDescriptionId() + "_empty"));
        }
        return MaterialPresentation.formName(
                prefix.getName(),
                material,
                Component.translatable(getDescriptionId(), MaterialPresentation.name(material)));
    }

    @Override
    public String getDescriptionId() {
        return "item.gt6ce." + prefix.getRegistryName();
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        MaterialTooltips.append(stack, material, prefix, tooltip, flag);
    }

    @Override
    public int getTintColor() {
        return 0xFF000000 | (material.getColor() & 0xFFFFFF);
    }
}
