package gregtech.content.recipe;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class NeoRecipeSerializers {
    private NeoRecipeSerializers() {}

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, REGISTRY_NAMESPACE);
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, REGISTRY_NAMESPACE);
    public static final DeferredRegister<net.neoforged.neoforge.common.crafting.IngredientType<?>> INGREDIENTS =
            DeferredRegister.create(
                    net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.INGREDIENT_TYPES, REGISTRY_NAMESPACE);
    public static final net.neoforged.neoforge.registries.DeferredHolder<
                    net.neoforged.neoforge.common.crafting.IngredientType<?>,
                    net.neoforged.neoforge.common.crafting.IngredientType<
                            FiniteBottleFillingRecipe.ContainerIngredient>>
            FINITE_CONTAINER = INGREDIENTS.register(
                    "finite_fluid_container_1000",
                    () -> new net.neoforged.neoforge.common.crafting.IngredientType<>(
                            FiniteBottleFillingRecipe.ContainerIngredient.CODEC));
    public static final net.neoforged.neoforge.registries.DeferredHolder<
                    net.neoforged.neoforge.common.crafting.IngredientType<?>,
                    net.neoforged.neoforge.common.crafting.IngredientType<CreosoteAxleRecipe.ContainerIngredient>>
            CREOSOTE_CONTAINER = INGREDIENTS.register(
                    "creosote_container_1000",
                    () -> new net.neoforged.neoforge.common.crafting.IngredientType<>(
                            CreosoteAxleRecipe.ContainerIngredient.CODEC));
    public static final net.neoforged.neoforge.registries.DeferredHolder<
                    net.neoforged.neoforge.common.crafting.IngredientType<?>,
                    net.neoforged.neoforge.common.crafting.IngredientType<BlockTagCraftingIngredient>>
            BLOCK_TAG = INGREDIENTS.register(
                    "block_tag",
                    () -> new net.neoforged.neoforge.common.crafting.IngredientType<>(
                            BlockTagCraftingIngredient.CODEC));
    public static final net.neoforged.neoforge.registries.DeferredHolder<
                    net.neoforged.neoforge.common.crafting.IngredientType<?>,
                    net.neoforged.neoforge.common.crafting.IngredientType<QuarterFluidCraftingIngredient>>
            QUARTER_CONTAINER = INGREDIENTS.register(
                    "finite_fluid_container_250",
                    () -> new net.neoforged.neoforge.common.crafting.IngredientType<>(
                            QuarterFluidCraftingIngredient.CODEC));
    public static final net.neoforged.neoforge.registries.DeferredHolder<
                    net.neoforged.neoforge.common.crafting.IngredientType<?>,
                    net.neoforged.neoforge.common.crafting.IngredientType<CraftingToolIngredient>>
            CRAFTING_TOOL = INGREDIENTS.register(
                    "crafting_tool",
                    () -> new net.neoforged.neoforge.common.crafting.IngredientType<>(
                            CraftingToolIngredient.CODEC, CraftingToolIngredient.STREAM_CODEC));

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
