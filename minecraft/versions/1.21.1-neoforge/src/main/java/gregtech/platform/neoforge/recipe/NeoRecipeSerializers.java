package gregtech.platform.neoforge.recipe;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.bridge.recipe.GTCustomIngredient;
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
import gregtech.content.recipe.MachineDatapackRecipe;
import gregtech.content.recipe.QuarterFluidCraftingIngredient;
import gregtech.content.recipe.SpikeConversionRecipe;
import gregtech.content.recipe.TapeRepackRecipe;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.content.recipe.WireMergeCraftingRecipe;
import gregtech.content.recipe.WireSplitCraftingRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class NeoRecipeSerializers {
    private NeoRecipeSerializers() {}

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, REGISTRY_NAMESPACE);
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, REGISTRY_NAMESPACE);
    public static final DeferredRegister<IngredientType<?>> INGREDIENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.INGREDIENT_TYPES, REGISTRY_NAMESPACE);

    public static final DeferredHolder<IngredientType<?>, IngredientType<FiniteBottleFillingRecipe.ContainerIngredient>>
            FINITE_CONTAINER = registerIngredient(FiniteBottleFillingRecipe.ContainerIngredient.TYPE);
    public static final DeferredHolder<IngredientType<?>, IngredientType<CreosoteAxleRecipe.ContainerIngredient>>
            CREOSOTE_CONTAINER = registerIngredient(CreosoteAxleRecipe.ContainerIngredient.TYPE);
    public static final DeferredHolder<IngredientType<?>, IngredientType<BlockTagCraftingIngredient>> BLOCK_TAG =
            registerIngredient(BlockTagCraftingIngredient.TYPE);
    public static final DeferredHolder<IngredientType<?>, IngredientType<QuarterFluidCraftingIngredient>>
            QUARTER_CONTAINER = registerIngredient(QuarterFluidCraftingIngredient.TYPE);
    public static final DeferredHolder<IngredientType<?>, IngredientType<CraftingToolIngredient>> CRAFTING_TOOL =
            registerIngredient(CraftingToolIngredient.TYPE);

    private static <T extends GTCustomIngredient>
            DeferredHolder<IngredientType<?>, IngredientType<T>> registerIngredient(GTCustomIngredient.Type<T> type) {
        var holder = INGREDIENTS.register(type.id().getPath(), type::createNeoType);
        type.bind(holder);
        return holder;
    }

    public static void queue() {
        SERIALIZERS.register("tool_repair", () -> GTToolRepairRecipe.SERIALIZER);
        SERIALIZERS.register("wire_merge", () -> WireMergeCraftingRecipe.SERIALIZER);
        SERIALIZERS.register("wire_split", () -> WireSplitCraftingRecipe.SERIALIZER);
        SERIALIZERS.register("guide_book", () -> GuideBookCraftingRecipe.SERIALIZER);
        SERIALIZERS.register("form_conversion", () -> FormConversionCraftingRecipe.SERIALIZER);
        SERIALIZERS.register("spike_conversion", () -> SpikeConversionRecipe.SERIALIZER);
        SERIALIZERS.register("tape_repack", () -> TapeRepackRecipe.SERIALIZER);
        SERIALIZERS.register("tool_shapeless", () -> ToolShapelessRecipe.SERIALIZER);
        SERIALIZERS.register("creosote_axle", () -> CreosoteAxleRecipe.SERIALIZER);
        SERIALIZERS.register("finite_bottle_filling", () -> FiniteBottleFillingRecipe.SERIALIZER);
        SERIALIZERS.register("electric_tool_modular", () -> ElectricToolModularRecipe.SERIALIZER);
        SERIALIZERS.register("electric_tool_direct_assembly", () -> ElectricToolDirectAssemblyRecipe.SERIALIZER);
        SERIALIZERS.register("tool_shaped", () -> ToolShapedRecipe.SERIALIZER);
        SERIALIZERS.register("tool_assembly", () -> GTToolRecipeSerializers.ASSEMBLY);
        SERIALIZERS.register("tool_crafting", () -> GTToolRecipeSerializers.CRAFTING);
        SERIALIZERS.register("tool_head", () -> GTToolRecipeSerializers.HEAD);
        RECIPE_TYPES.register("machine", () -> MachineDatapackRecipe.ADDITION_TYPE);
        RECIPE_TYPES.register("machine_removal", () -> MachineDatapackRecipe.REMOVAL_TYPE);
        SERIALIZERS.register("machine", () -> MachineDatapackRecipe.ADDITION);
        SERIALIZERS.register("machine_removal", () -> MachineDatapackRecipe.REMOVAL);
    }

    public static void submit(IEventBus bus) {
        RECIPE_TYPES.register(bus);
        INGREDIENTS.register(bus);
        SERIALIZERS.register(bus);
    }
}
