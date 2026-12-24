package gregtech.content.item;

import gregtech.engine.tool.ToolAttributeCompat;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Thin {@link TieredItem} adapter absorbing 1.20.1 / 1.21.1 tooltip, enchantment eligibility, and
 * mainhand combat attribute hooks without holding gameplay fields or state.
 */
public abstract class GTTieredItem extends TieredItem {
    protected GTTieredItem(Tier tier, Properties properties) {
        super(tier, properties);
    }

//? if >=1.21.1 {
    /*@Override
    public void appendHoverText(
            ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        appendTooltip(stack, context.level(), context.registries(), tooltip, flag);
    }

    @Override
    public boolean supportsEnchantment(
            ItemStack stack,
            net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
        return allowsEnchanting(stack) && super.supportsEnchantment(stack, enchantment);
    }

    @Override
    public net.minecraft.world.item.component.ItemAttributeModifiers getDefaultAttributeModifiers(
            ItemStack stack) {
        ToolAttributeCompat.MainhandStats stats = mainhandCombatStats(stack);
        return stats != null
                ? ToolAttributeCompat.buildModifiers(stats)
                : super.getDefaultAttributeModifiers(stack);
    }
*///?} else {
    @Override
    public void appendHoverText(
            ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        appendTooltip(stack, level, null, tooltip, flag);
    }

    @Override
    public boolean canApplyAtEnchantingTable(
            ItemStack stack, net.minecraft.world.item.enchantment.Enchantment enchantment) {
        return allowsEnchanting(stack) && super.canApplyAtEnchantingTable(stack, enchantment);
    }

    @Override
    public com.google.common.collect.Multimap<
            net.minecraft.world.entity.ai.attributes.Attribute,
            net.minecraft.world.entity.ai.attributes.AttributeModifier>
            getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        ToolAttributeCompat.MainhandStats stats = mainhandCombatStats(stack);
        return stats != null
                ? ToolAttributeCompat.buildModifiers(
                        slot, stats, BASE_ATTACK_DAMAGE_UUID, BASE_ATTACK_SPEED_UUID, "GT powered tool damage")
                : super.getAttributeModifiers(slot, stack);
    }
//?}

    /** Returning false blocks enchanting-table and enchantment-support checks across 1.20.1 / 1.21.1. */
    protected boolean allowsEnchanting(ItemStack stack) {
        return true;
    }

    /** Returning non-null supplies dynamic mainhand attack modifiers; null delegates to vanilla defaults. */
    @Nullable
    protected ToolAttributeCompat.MainhandStats mainhandCombatStats(ItemStack stack) {
        return null;
    }

    /** Appends item tooltip lines when registry lookup access may also be required on 1.21.1. */
    protected void appendTooltip(
            ItemStack stack,
            @Nullable Level level,
            @Nullable HolderLookup.Provider registries,
            List<Component> tooltip,
            TooltipFlag flag) {
        appendTooltip(stack, level, tooltip, flag);
    }

    /** Appends item tooltip lines across 1.20.1 / 1.21.1. */
    protected void appendTooltip(
            ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {}
}
