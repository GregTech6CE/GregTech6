package gregtech.content.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTShapelessCraftingRecipe;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.item.GTToolItem;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

/** Original CR shapeless rows: ordinary GT tool container crafting wears and returns the tool. */
public final class ToolShapelessRecipe extends GTShapelessCraftingRecipe {
    private final boolean requireEmptyFluidContainers;
    private final FormConversionSelector formSelector;
    private final FormConversionPlacement formPlacement;
    private final String conversionInput, conversionMaterial;

    /** Read-only placement metadata for accurate recipe-viewer layout and transfer. */
    public FormConversionSelector formSelector() {
        return formSelector;
    }

    public FormConversionPlacement formPlacement() {
        return formPlacement;
    }

    public boolean requiresEmptyFluidContainers() {
        return requireEmptyFluidContainers;
    }

    public ToolShapelessRecipe(ShapelessRecipe base) {
        this(base, FormConversionSelector.NONE);
    }

    public ToolShapelessRecipe(ShapelessRecipe base, FormConversionSelector formSelector) {
        this(base, formSelector, "", "");
    }

    public ToolShapelessRecipe(
            ShapelessRecipe base,
            FormConversionSelector formSelector,
            String conversionInput,
            String conversionMaterial) {
        this(base, formSelector, conversionInput, conversionMaterial, false);
    }

    public ToolShapelessRecipe(
            ShapelessRecipe base,
            FormConversionSelector formSelector,
            String conversionInput,
            String conversionMaterial,
            boolean requireEmptyFluidContainers) {
        this(
                base,
                formSelector,
                conversionInput,
                conversionMaterial,
                requireEmptyFluidContainers,
                FormConversionPlacement.FIXED);
    }

    public ToolShapelessRecipe(
            ShapelessRecipe base,
            FormConversionSelector formSelector,
            String conversionInput,
            String conversionMaterial,
            boolean requireEmptyFluidContainers,
            FormConversionPlacement formPlacement) {
        this(base, formSelector, conversionInput, conversionMaterial, requireEmptyFluidContainers, formPlacement, true);
    }

    /** Wraps a shapeless recipe whose slot ingredients already have no unexpanded GT tool placeholders. */
    public static ToolShapelessRecipe withExpandedTools(
            ShapelessRecipe base,
            FormConversionSelector formSelector,
            String conversionInput,
            String conversionMaterial,
            boolean requireEmptyFluidContainers,
            FormConversionPlacement formPlacement) {
        return new ToolShapelessRecipe(
                base,
                formSelector,
                conversionInput,
                conversionMaterial,
                requireEmptyFluidContainers,
                formPlacement,
                false);
    }

    private ToolShapelessRecipe(
            ShapelessRecipe base,
            FormConversionSelector formSelector,
            String conversionInput,
            String conversionMaterial,
            boolean requireEmptyFluidContainers,
            FormConversionPlacement formPlacement,
            boolean expandTools) {
        super(expandTools ? expand(base) : base);
        this.requireEmptyFluidContainers = requireEmptyFluidContainers;
        this.formSelector = formSelector;
        this.formPlacement = java.util.Objects.requireNonNull(formPlacement);
        if (conversionInput.isEmpty() != conversionMaterial.isEmpty())
            throw new IllegalArgumentException("Incomplete source conversion form");
        this.conversionInput = conversionInput;
        this.conversionMaterial = conversionMaterial;
    }
    /** Shapeless rows use the same GT6 tool identities as the shaped serializer. */
    private static ShapelessRecipe expand(ShapelessRecipe base) {
        base.getIngredients().replaceAll(CraftingTools::expand);
        return base;
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        var ingredients = getIngredients();
        int occupied = grid.occupiedCount();
        if (occupied != ingredients.size()) return false;
        if (occupied > 0 && !mayMatchFirstIngredient(ingredients.get(0), grid)) return false;
        if (!super.onMatches(grid, level)) return false;
        for (var stack : grid.items()) {
            if (!stack.isEmpty()
                    && !conversionInput.isEmpty()
                    && !ItemMaterialForms.matches(conversionInput, conversionMaterial, stack)) return false;
            if (requireEmptyFluidContainers
                    && (gregtech.engine.material.ItemMaterialRegistry.hasStoredContents(stack)
                            || !StackCompat.fluidContained(stack).isEmpty())) return false;
            if (stack.getItem() instanceof GTToolItem && !GTToolHelper.isUsable(stack)) return false;
            // An electric tool with no charge must not craft, exactly like the shaped serializer.
            if (stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric
                    && !electric.canInteract(stack)) return false;
            if (!gregtech.content.item.behavior.BehaviorLighter.usableForCrafting(stack)) return false;
        }
        if (formSelector.variants() == 0) return true;
        return formPlacement.matches(formSelector, grid.formGridSize(), grid.formFirstSlot(), occupied);
    }

    // Reject impossible grids before the shapeless matcher allocates its search state.
    // The first ingredient may occupy any slot. Leave custom ingredient semantics to the loader.
    private static boolean mayMatchFirstIngredient(Ingredient first, CraftingGridView grid) {
        if (grid.size() == 1 || CraftingRecipeCompat.isCustomIngredient(first)) return true;
        if (first.isEmpty()) return true;
        for (int slot = 0; slot < grid.size(); slot++) {
            var stack = grid.getItem(slot);
            if (!stack.isEmpty() && first.test(stack)) return true;
        }
        return false;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return super.canCraftInDimensions(width, height) && width * height >= formSelector.minimumGridSize();
    }

    @Override
    protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
        var remaining = super.onGetRemainingItems(grid);
        for (int i = 0; i < grid.size(); i++) {
            var stack = grid.getItem(i);
            if (stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric) {
                // Charge and wear the returned tool; the shaped row already used this rule.
                var tool = stack.copyWithCount(1);
                electric.consumeInteractionEnergy(
                        tool, gregtech.content.tool.ElectricToolWear.craftEnergy(electric), null);
                if (gregtech.content.tool.ElectricToolWear.broken(electric, tool)) {
                    tool = electric.normalizedHeadless(tool);
                }
                remaining.set(i, tool);
                continue;
            }
            int cost = GTToolHelper.craftDamage(stack);
            if (cost <= 0) continue;
            var tool = stack.copyWithCount(1);
            long damage = (long) tool.getDamageValue() + cost;
            if (damage >= tool.getMaxDamage()) remaining.set(i, ItemStack.EMPTY);
            else {
                tool.setDamageValue((int) damage);
                remaining.set(i, tool);
            }
        }
        return remaining;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }

    private record Extra(
            int variants,
            int offset,
            String input,
            String material,
            boolean requireEmptyFluidContainers,
            FormConversionPlacement placement) {
        private static final MapCodec<Extra> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        Codec.intRange(0, Integer.MAX_VALUE)
                                .optionalFieldOf("gregtech_form_variants", 0)
                                .forGetter(Extra::variants),
                        Codec.intRange(0, Integer.MAX_VALUE)
                                .optionalFieldOf("gregtech_form_offset", 0)
                                .forGetter(Extra::offset),
                        Codec.STRING.optionalFieldOf("gregtech_form_input", "").forGetter(Extra::input),
                        Codec.STRING
                                .optionalFieldOf("gregtech_form_material", "")
                                .forGetter(Extra::material),
                        Codec.BOOL
                                .optionalFieldOf("require_empty_fluid_containers", false)
                                .forGetter(Extra::requireEmptyFluidContainers),
                        FormConversionPlacement.CODEC
                                .optionalFieldOf("gregtech_form_placement", FormConversionPlacement.FIXED)
                                .forGetter(Extra::placement))
                .apply(instance, Extra::new));
    }

    public static final RecipeSerializer<ToolShapelessRecipe> SERIALIZER = CraftingRecipeCompat.shapelessSerializer(
            Extra.CODEC,
            recipe -> new Extra(
                    recipe.formSelector.variants(),
                    recipe.formSelector.offset(),
                    recipe.conversionInput,
                    recipe.conversionMaterial,
                    recipe.requireEmptyFluidContainers,
                    recipe.formPlacement),
            (base, extra) -> new ToolShapelessRecipe(
                    base,
                    new FormConversionSelector(extra.variants(), extra.offset()),
                    extra.input(),
                    extra.material(),
                    extra.requireEmptyFluidContainers(),
                    extra.placement()),
            (buffer, extra) -> {
                buffer.writeVarInt(extra.variants());
                buffer.writeVarInt(extra.offset());
                buffer.writeUtf(extra.input());
                buffer.writeUtf(extra.material());
                buffer.writeBoolean(extra.requireEmptyFluidContainers());
                buffer.writeEnum(extra.placement());
            },
            buffer -> new Extra(
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readUtf(),
                    buffer.readUtf(),
                    buffer.readBoolean(),
                    buffer.readEnum(FormConversionPlacement.class)),
            (base, extra) -> ToolShapelessRecipe.withExpandedTools(
                    base,
                    new FormConversionSelector(extra.variants(), extra.offset()),
                    extra.input(),
                    extra.material(),
                    extra.requireEmptyFluidContainers(),
                    extra.placement()));
}
