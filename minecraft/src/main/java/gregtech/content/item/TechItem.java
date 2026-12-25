package gregtech.content.item;

/** Pure technological item — carries a display name, no functionality. */
public class TechItem extends GTItem implements gregtech.engine.recipe.RecipeCatalystLike {
    private final String englishName;
    private final boolean catalyst;

    public TechItem(String englishName, Properties properties) {
        this(englishName, false, properties);
    }

    public TechItem(String englishName, boolean catalyst, Properties properties) {
        super(properties);
        this.englishName = englishName;
        this.catalyst = catalyst;
    }

    public String englishName() {
        return englishName;
    }

    @Override
    public boolean hasCraftingRemainingItem(net.minecraft.world.item.ItemStack stack) {
        return !gregtech.content.item.behavior.BehaviorLighter.craftingRemainder(stack)
                        .isEmpty()
                || super.hasCraftingRemainingItem(stack);
    }

    @Override
    public net.minecraft.world.item.ItemStack getCraftingRemainingItem(net.minecraft.world.item.ItemStack stack) {
        var remainder = gregtech.content.item.behavior.BehaviorLighter.craftingRemainder(stack);
        return remainder.isEmpty() ? super.getCraftingRemainingItem(stack) : remainder;
    }

    @Override
    protected void appendTooltip(
            net.minecraft.world.item.ItemStack stack,
            @org.jetbrains.annotations.Nullable net.minecraft.world.level.Level level,
            java.util.List<net.minecraft.network.chat.Component> tooltip,
            net.minecraft.world.item.TooltipFlag flag) {
        // GT6 addItem tooltips live in the lang files as <descriptionId>.tooltip
        String key = getDescriptionId() + ".tooltip";
        if (net.minecraft.locale.Language.getInstance().has(key)) {
            var line = net.minecraft.network.chat.Component.translatable(key);
            // Original language files intentionally leave some species tooltips empty.
            if (!line.getString().isEmpty()) tooltip.add(line.withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        // Retained edible combs still show their FoodStat in red.
        String foodKey = getDescriptionId() + ".food";
        if (net.minecraft.locale.Language.getInstance().has(foodKey)) {
            tooltip.add(net.minecraft.network.chat.Component.translatable(foodKey)
                    .withStyle(net.minecraft.ChatFormatting.RED));
        }
        // GT6's IBehavior.getAdditionalToolTips - the data-storage tooltips of the USB stick and
        // the USB drive read the stack's NBT, so they cannot be lang keys; the behaviour layer renders
        // them (Behavior_DataStorage / Behavior_DataStorage16), together with the lighter counter.
        gregtech.content.item.behavior.ItemBehaviors.tooltip(stack, tooltip);
    }

    /**
     * Catalyst items (extruder/slicer/press/food-mold shapes) must be present for a
     * recipe to match but are never consumed by it — GT6 modelled this with
     * zero-size recipe inputs, which 1.20 {@code ItemStack} cannot represent.
     */
    public boolean isCatalyst() {
        return catalyst;
    }
}
