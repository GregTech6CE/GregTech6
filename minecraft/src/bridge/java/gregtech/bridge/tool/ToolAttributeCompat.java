package gregtech.bridge.tool;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Bridges tool durability/attribute data components (1.21.1) vs HideFlags/Multimap attribute
 * modifiers (1.20.1).
 */
public final class ToolAttributeCompat {
    private ToolAttributeCompat() {}

    /** Mainhand combat attribute specification; {@link #EMPTY} yields an empty modifier set. */
    public record MainhandStats(
            @Nullable ResourceLocation damageId,
            double attackDamage,
            @Nullable ResourceLocation speedId,
            double attackSpeed,
            boolean showInTooltip) {
        public static final MainhandStats EMPTY = new MainhandStats(null, 0.0, null, 0.0, false);

        public static MainhandStats damageOnly(
                ResourceLocation damageId, double attackDamage, boolean showInTooltip) {
            return new MainhandStats(damageId, attackDamage, null, 0.0, showInTooltip);
        }

        public boolean isEmpty() {
            return damageId == null && speedId == null;
        }
    }

    /** Writes fresh durability for a newly assembled tool stack. */
    public static void applyFreshDurability(ItemStack stack, int maxDurability) {
//? if >=1.21.1 {
        /*stack.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, maxDurability);
        stack.set(net.minecraft.core.component.DataComponents.DAMAGE, 0);
*///?} else {
        stack.setDamageValue(0);
//?}
    }

    /** Removes custom durability components on 1.21.1 (no-op on 1.20.1). */
    public static void clearDurabilityComponents(ItemStack stack) {
//? if >=1.21.1 {
        /*stack.remove(net.minecraft.core.component.DataComponents.MAX_DAMAGE);
        stack.remove(net.minecraft.core.component.DataComponents.DAMAGE);
*///?}
    }

    /**
     * Synchronizes item attribute modifiers and hides vanilla modifier tooltips.
     *
     * @param useItemDefaultModifiers when true on 1.21.1, copies
     *     {@code stack.getItem().getDefaultAttributeModifiers(stack)} with tooltips hidden; when
     *     false, writes empty modifiers with tooltips hidden.
     */
    public static void syncItemAttributes(ItemStack stack, boolean useItemDefaultModifiers) {
//? if >=1.21.1 {
        /*var modifiers = useItemDefaultModifiers
                ? stack.getItem().getDefaultAttributeModifiers(stack)
                : net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY;
        stack.set(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, modifiers.withTooltip(false));
*///?} else {
        stack.hideTooltipPart(ItemStack.TooltipPart.MODIFIERS);
//?}
    }

    /** Restores prototype durability and attribute-modifier state after stripping an electric tool head. */
    public static void clearToolComponents(ItemStack stack) {
//? if >=1.21.1 {
        /*var prototype = stack.getItem().components();
        restoreComponent(stack, prototype, net.minecraft.core.component.DataComponents.MAX_DAMAGE);
        restoreComponent(stack, prototype, net.minecraft.core.component.DataComponents.DAMAGE);
        restoreComponent(stack, prototype, net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
*///?} else {
        var tag = stack.getTag();
        if (tag == null || !tag.contains("HideFlags")) return;
        int flags = tag.getInt("HideFlags") & ~ItemStack.TooltipPart.MODIFIERS.getMask();
        if (flags == 0) stack.removeTagKey("HideFlags");
        else tag.putInt("HideFlags", flags);
//?}
    }

//? if >=1.21.1 {
    /*private static <T> void restoreComponent(
            ItemStack stack,
            net.minecraft.core.component.DataComponentMap prototype,
            net.minecraft.core.component.DataComponentType<T> type) {
        T value = prototype.get(type);
        if (value != null) stack.set(type, value);
        else stack.remove(type);
    }

    public static net.minecraft.world.item.component.ItemAttributeModifiers buildModifiers(MainhandStats stats) {
        if (stats.isEmpty()) return net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY;
        var builder = net.minecraft.world.item.component.ItemAttributeModifiers.builder();
        if (stats.damageId() != null) {
            builder.add(
                    net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            stats.damageId(),
                            stats.attackDamage(),
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                    net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND);
        }
        if (stats.speedId() != null) {
            builder.add(
                    net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED,
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            stats.speedId(),
                            stats.attackSpeed(),
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                    net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND);
        }
        return builder.build().withTooltip(stats.showInTooltip());
    }
*///?} else {
    public static com.google.common.collect.Multimap<
            net.minecraft.world.entity.ai.attributes.Attribute,
            net.minecraft.world.entity.ai.attributes.AttributeModifier>
            buildModifiers(
                    EquipmentSlot slot,
                    MainhandStats stats,
                    UUID baseDamageUuid,
                    UUID baseSpeedUuid,
                    String legacyName) {
        if (slot != EquipmentSlot.MAINHAND || stats.isEmpty()) {
            return com.google.common.collect.ImmutableMultimap.of();
        }
        var builder = com.google.common.collect.ImmutableMultimap.<
                net.minecraft.world.entity.ai.attributes.Attribute,
                net.minecraft.world.entity.ai.attributes.AttributeModifier>builder();
        if (stats.damageId() != null) {
            builder.put(
                    net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            baseDamageUuid,
                            legacyName,
                            stats.attackDamage(),
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
        }
        if (stats.speedId() != null) {
            builder.put(
                    net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED,
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            baseSpeedUuid,
                            legacyName,
                            stats.attackSpeed(),
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
        }
        return builder.build();
    }
//?}
}
