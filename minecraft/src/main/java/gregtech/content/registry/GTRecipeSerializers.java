package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.bridge.recipe.GTCustomIngredient;
import gregtech.bridge.registry.DeferredRegistry;
import gregtech.content.recipe.BlockTagCraftingIngredient;
import gregtech.content.recipe.CraftingToolIngredient;
import gregtech.content.recipe.CreosoteAxleRecipe;
import gregtech.content.recipe.ElectricToolDirectAssemblyRecipe;
import gregtech.content.recipe.ElectricToolModularRecipe;
import gregtech.content.recipe.FiniteBottleFillingRecipe;
import gregtech.content.recipe.FormConversionCraftingRecipe;
import gregtech.content.recipe.GTToolRecipeSerializers;
import gregtech.content.recipe.GTToolRepairRecipe;
import gregtech.content.recipe.GuideBookCraftingRecipe;
import gregtech.content.recipe.HandMaterialCraftingRecipe;
import gregtech.content.recipe.MachineDatapackRecipe;
import gregtech.content.recipe.NativeOreIngredient;
import gregtech.content.recipe.OriginalHandCraftingRecipe;
import gregtech.content.recipe.QuarterFluidCraftingIngredient;
import gregtech.content.recipe.SpikeConversionRecipe;
import gregtech.content.recipe.StoneShapedCraftingRecipe;
import gregtech.content.recipe.StoneShapelessCraftingRecipe;
import gregtech.content.recipe.TapeRepackRecipe;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.content.recipe.WireMergeCraftingRecipe;
import gregtech.content.recipe.WireSplitCraftingRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;

/** Shared catalog of GT6 recipe types, recipe serializers, and custom crafting ingredients. */
public final class GTRecipeSerializers {
    private GTRecipeSerializers() {}

    public static final DeferredRegistry<RecipeType<?>> RECIPE_TYPES =
            DeferredRegistry.create(Registries.RECIPE_TYPE, REGISTRY_NAMESPACE);

    public static final DeferredRegistry<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegistry.create(Registries.RECIPE_SERIALIZER, REGISTRY_NAMESPACE);

    private static boolean queued = false;

    public static void queue() {
        if (queued) return;
        queued = true;

        GTCustomIngredient.registerAll(
                CreosoteAxleRecipe.ContainerIngredient.TYPE,
                FiniteBottleFillingRecipe.ContainerIngredient.TYPE,
                BlockTagCraftingIngredient.TYPE,
                QuarterFluidCraftingIngredient.TYPE,
                NativeOreIngredient.TYPE,
                CraftingToolIngredient.TYPE);

        RECIPE_TYPES.register("machine", () -> MachineDatapackRecipe.ADDITION_TYPE);
        RECIPE_TYPES.register("machine_removal", () -> MachineDatapackRecipe.REMOVAL_TYPE);

        RECIPE_SERIALIZERS.register("tool_repair", () -> GTToolRepairRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("wire_merge", () -> WireMergeCraftingRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("wire_split", () -> WireSplitCraftingRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("guide_book", () -> GuideBookCraftingRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("form_conversion", () -> FormConversionCraftingRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("hand_material", () -> HandMaterialCraftingRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("original_hand_crafting", () -> OriginalHandCraftingRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("stone_shaped_crafting", () -> StoneShapedCraftingRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("stone_shapeless_crafting", () -> StoneShapelessCraftingRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("electric_tool_modular", () -> ElectricToolModularRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("electric_tool_direct_assembly", () -> ElectricToolDirectAssemblyRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("tool_assembly", () -> GTToolRecipeSerializers.ASSEMBLY);
        RECIPE_SERIALIZERS.register("tool_crafting", () -> GTToolRecipeSerializers.CRAFTING);
        RECIPE_SERIALIZERS.register("tool_head", () -> GTToolRecipeSerializers.HEAD);
        RECIPE_SERIALIZERS.register("spike_conversion", () -> SpikeConversionRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("tape_repack", () -> TapeRepackRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("tool_shapeless", () -> ToolShapelessRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("tool_shaped", () -> ToolShapedRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("creosote_axle", () -> CreosoteAxleRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("finite_bottle_filling", () -> FiniteBottleFillingRecipe.SERIALIZER);
        RECIPE_SERIALIZERS.register("machine", () -> MachineDatapackRecipe.ADDITION);
        RECIPE_SERIALIZERS.register("machine_removal", () -> MachineDatapackRecipe.REMOVAL);
    }

    public static void register(DeferredRegistry.Binder binder) {
        binder.register(RECIPE_TYPES);
        binder.register(RECIPE_SERIALIZERS);
        GTCustomIngredient.register(binder);
    }
}
