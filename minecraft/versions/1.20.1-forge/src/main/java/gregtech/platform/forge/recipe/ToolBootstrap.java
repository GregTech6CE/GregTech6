package gregtech.platform.forge.recipe;

import gregtech.GregTech;
import gregtech.bridge.recipe.GTCustomIngredient;
import gregtech.content.recipe.BlockTagCraftingIngredient;
import gregtech.content.recipe.CraftingToolIngredient;
import gregtech.content.recipe.CreosoteAxleRecipe;
import gregtech.content.recipe.FiniteBottleFillingRecipe;
import gregtech.content.recipe.GTToolAssemblyRecipe;
import gregtech.content.recipe.GTToolHeadRecipe;
import gregtech.content.recipe.GTToolPatternRecipe;
import gregtech.content.recipe.GTToolRecipeSerializers;
import gregtech.content.recipe.QuarterFluidCraftingIngredient;
import gregtech.engine.tool.GTToolType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Queues GT6 tools and the tool crafting recipe serializers; the platform entry submits them. */
public final class ToolBootstrap {

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, GregTech.NAMESPACE);

    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, GregTech.NAMESPACE);

    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.GTToolRepairRecipe>> TOOL_REPAIR =
            RECIPE_SERIALIZERS.register("tool_repair", () -> gregtech.content.recipe.GTToolRepairRecipe.SERIALIZER);

    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.WireMergeCraftingRecipe>> WIRE_MERGE =
            RECIPE_SERIALIZERS.register("wire_merge", () -> gregtech.content.recipe.WireMergeCraftingRecipe.SERIALIZER);

    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.WireSplitCraftingRecipe>> WIRE_SPLIT =
            RECIPE_SERIALIZERS.register("wire_split", () -> gregtech.content.recipe.WireSplitCraftingRecipe.SERIALIZER);

    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.GuideBookCraftingRecipe>> GUIDE_BOOK =
            RECIPE_SERIALIZERS.register("guide_book", () -> gregtech.content.recipe.GuideBookCraftingRecipe.SERIALIZER);

    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.FormConversionCraftingRecipe>>
            FORM_CONVERSION = RECIPE_SERIALIZERS.register(
                    "form_conversion", () -> gregtech.content.recipe.FormConversionCraftingRecipe.SERIALIZER);

    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.ElectricToolModularRecipe>>
            ELECTRIC_TOOL_MODULAR = RECIPE_SERIALIZERS.register(
                    "electric_tool_modular", () -> gregtech.content.recipe.ElectricToolModularRecipe.SERIALIZER);

    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.ElectricToolDirectAssemblyRecipe>>
            ELECTRIC_TOOL_DIRECT_ASSEMBLY = RECIPE_SERIALIZERS.register(
                    "electric_tool_direct_assembly",
                    () -> gregtech.content.recipe.ElectricToolDirectAssemblyRecipe.SERIALIZER);

    /** Head + handle assembly (GT6 {@code AdvancedCraftingTool}). */
    public static final RegistryObject<RecipeSerializer<GTToolAssemblyRecipe>> TOOL_ASSEMBLY =
            RECIPE_SERIALIZERS.register("tool_assembly", () -> GTToolRecipeSerializers.ASSEMBLY);

    /** Shaped one-piece tool rows (GT6 {@code OreProcessing_Tool} recipes). */
    public static final RegistryObject<RecipeSerializer<GTToolPatternRecipe>> TOOL_CRAFTING =
            RECIPE_SERIALIZERS.register("tool_crafting", () -> GTToolRecipeSerializers.CRAFTING);

    /** Shaped tool head rows (GT6 {@code mToolHeadRecipes}). */
    public static final RegistryObject<RecipeSerializer<GTToolHeadRecipe>> TOOL_HEAD =
            RECIPE_SERIALIZERS.register("tool_head", () -> GTToolRecipeSerializers.HEAD);

    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.SpikeConversionRecipe>>
            SPIKE_CONVERSION = RECIPE_SERIALIZERS.register(
                    "spike_conversion", () -> gregtech.content.recipe.SpikeConversionRecipe.SERIALIZER);
    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.TapeRepackRecipe>> TAPE_REPACK =
            RECIPE_SERIALIZERS.register("tape_repack", () -> gregtech.content.recipe.TapeRepackRecipe.SERIALIZER);

    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.ToolShapelessRecipe>> TOOL_SHAPELESS =
            RECIPE_SERIALIZERS.register("tool_shapeless", () -> gregtech.content.recipe.ToolShapelessRecipe.SERIALIZER);
    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.ToolShapedRecipe>> TOOL_SHAPED =
            RECIPE_SERIALIZERS.register("tool_shaped", () -> gregtech.content.recipe.ToolShapedRecipe.SERIALIZER);

    /** GT6's huge wooden axle consumes a finite 1000 mB creosote container. */
    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.CreosoteAxleRecipe>> CREOSOTE_AXLE =
            RECIPE_SERIALIZERS.register("creosote_axle", () -> gregtech.content.recipe.CreosoteAxleRecipe.SERIALIZER);

    /** GT6 bottle rows consume a real 1000 mB container and return the empty vessel. */
    public static final RegistryObject<RecipeSerializer<gregtech.content.recipe.FiniteBottleFillingRecipe>>
            FINITE_BOTTLE_FILLING = RECIPE_SERIALIZERS.register(
                    "finite_bottle_filling", () -> gregtech.content.recipe.FiniteBottleFillingRecipe.SERIALIZER);

    private ToolBootstrap() {}

    public static void register() {
        GTCustomIngredient.registerAllForge(
                CreosoteAxleRecipe.ContainerIngredient.TYPE,
                FiniteBottleFillingRecipe.ContainerIngredient.TYPE,
                BlockTagCraftingIngredient.TYPE,
                QuarterFluidCraftingIngredient.TYPE,
                CraftingToolIngredient.TYPE);
        RECIPE_TYPES.register("machine", () -> gregtech.content.recipe.MachineDatapackRecipe.ADDITION_TYPE);
        RECIPE_TYPES.register("machine_removal", () -> gregtech.content.recipe.MachineDatapackRecipe.REMOVAL_TYPE);
        RECIPE_SERIALIZERS.register("machine", () -> gregtech.content.recipe.MachineDatapackRecipe.ADDITION);
        RECIPE_SERIALIZERS.register("machine_removal", () -> gregtech.content.recipe.MachineDatapackRecipe.REMOVAL);
    }

    public static void submit(IEventBus bus) {
        RECIPE_TYPES.register(bus);
        RECIPE_SERIALIZERS.register(bus);
    }

    public static ResourceLocation recipeId(GTToolType type) {
        return ResourceLocation.fromNamespaceAndPath(GregTech.NAMESPACE, "tools/" + type.id());
    }
}
