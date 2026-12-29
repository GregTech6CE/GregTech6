package gregtech.bridge.item;

import gregtech.engine.fluid.GTFluidHandlerItem;
import gregtech.bridge.tool.ToolAttributeCompat;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Thin {@link Item} adapter that absorbs 1.20.1 / 1.21.1 use-duration, enchantment, combat
 * attribute, durability-depletion, and fluid capability signature differences without holding
 * gameplay fields or state.
 */
public class GTItem extends Item {

    public GTItem(Properties properties) {
        super(properties);
    }

//? if >=1.21.1 {
    /*@Override
    public boolean canPerformAction(ItemStack stack, net.neoforged.neoforge.common.ItemAbility action) {
        return action == net.neoforged.neoforge.common.ItemAbilities.HOE_TILL && canTill(stack)
                || super.canPerformAction(stack, action);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        int duration = onGetUseDuration(stack, entity);
        return duration >= 0 ? duration : super.getUseDuration(stack, entity);
    }

    @Override
    public boolean supportsEnchantment(
            ItemStack stack,
            net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
        return allowsEnchanting(stack) && super.supportsEnchantment(stack, enchantment);
    }

    @Override
    public net.minecraft.world.item.component.ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        ToolAttributeCompat.MainhandStats stats = mainhandCombatStats(stack);
        return stats != null
                ? ToolAttributeCompat.buildModifiers(stats)
                : super.getDefaultAttributeModifiers(stack);
    }
*///?} else {
    @Override
    public boolean canPerformAction(ItemStack stack, net.minecraftforge.common.ToolAction action) {
        return action == net.minecraftforge.common.ToolActions.HOE_TILL && canTill(stack)
                || super.canPerformAction(stack, action);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        int duration = onGetUseDuration(stack, null);
        return duration >= 0 ? duration : super.getUseDuration(stack);
    }

    @Override
    public boolean canApplyAtEnchantingTable(
            ItemStack stack, net.minecraft.world.item.enchantment.Enchantment enchantment) {
        return allowsEnchanting(stack) && super.canApplyAtEnchantingTable(stack, enchantment);
    }

    @Override
    public boolean canBeDepleted() {
        Boolean custom = onCanBeDepleted();
        return custom != null ? custom : super.canBeDepleted();
    }

    @Override
    public com.google.common.collect.Multimap<
            net.minecraft.world.entity.ai.attributes.Attribute,
            net.minecraft.world.entity.ai.attributes.AttributeModifier> getAttributeModifiers(
            net.minecraft.world.entity.EquipmentSlot slot, ItemStack stack) {
        ToolAttributeCompat.MainhandStats stats = mainhandCombatStats(stack);
        if (stats == null) return super.getAttributeModifiers(slot, stack);
        return ToolAttributeCompat.buildModifiers(
                slot, stats, BASE_ATTACK_DAMAGE_UUID, BASE_ATTACK_SPEED_UUID, "GT tool modifier");
    }

    @Override
    public net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(
            ItemStack stack, @Nullable net.minecraft.nbt.CompoundTag nbt) {
        GTFluidHandlerItem handler = createFluidHandler(stack);
        if (handler == null) return super.initCapabilities(stack, nbt);
        net.minecraftforge.fluids.capability.IFluidHandlerItem nativeHandler =
                gregtech.bridge.fluid.FluidAdapters.toNativeItem(handler);
        return new net.minecraftforge.common.capabilities.ICapabilityProvider() {
            private final net.minecraftforge.common.util.LazyOptional<
                            net.minecraftforge.fluids.capability.IFluidHandlerItem>
                    optional = net.minecraftforge.common.util.LazyOptional.of(() -> nativeHandler);

            @Override
            public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
                    net.minecraftforge.common.capabilities.Capability<T> capability,
                    @Nullable net.minecraft.core.Direction side) {
                return capability == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER_ITEM
                        ? optional.cast()
                        : net.minecraftforge.common.util.LazyOptional.empty();
            }
        };
    }
//?}

    protected boolean canTill(ItemStack stack) {
        return false;
    }

    /** Returning {@code >= 0} overrides item use duration across 1.20.1 / 1.21.1. */
    protected int onGetUseDuration(ItemStack stack, @Nullable LivingEntity entity) {
        return -1;
    }

    /** Returns {@code false} to reject enchanting-table and loader enchantment checks across 1.20.1 / 1.21.1. */
    protected boolean allowsEnchanting(ItemStack stack) {
        return true;
    }

    /** Returning non-null overrides 1.20.1 {@code canBeDepleted()}; no-op on 1.21.1. */
    @Nullable
    protected Boolean onCanBeDepleted() {
        return null;
    }

    /** Returning non-null provides mainhand combat attribute modifiers across 1.20.1 / 1.21.1. */
    @Nullable
    protected ToolAttributeCompat.MainhandStats mainhandCombatStats(ItemStack stack) {
        return null;
    }

    /**
     * Declares an item fluid capability handler across 1.20.1 / 1.21.1.
     *
     * <p>On 1.20.1 Forge, {@code initCapabilities} adapts non-null handlers via
     * {@code FluidAdapters.toNativeItem} and exposes them as {@code FLUID_HANDLER_ITEM}. On 1.21.1
     * NeoForge, {@code FluidCapabilities} binds this hook during {@code RegisterCapabilitiesEvent}.</p>
     */
    @Nullable
    public GTFluidHandlerItem createFluidHandler(ItemStack stack) {
        return null;
    }
}
