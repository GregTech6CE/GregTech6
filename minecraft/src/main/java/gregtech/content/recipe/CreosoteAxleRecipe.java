package gregtech.content.recipe;

import gregtech.content.registry.GTFluids;
import gregtech.engine.stack.StackCompat;
import gregtech.engine.mod.GregTechIdentity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
//? if >=1.21.1 {
/*import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.common.crafting.AbstractIngredient;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.IIngredientSerializer;
import net.minecraftforge.fluids.FluidStack;
//?}

/**
 * GT6's huge treated-wood axle uses {@code OD.container1000creosote}. The normal GT fluid item is
 * an infinite display/source item, so this recipe accepts only a finite item fluid handler and
 * returns that same container after draining exactly 1000 mB.
 */
public final class CreosoteAxleRecipe extends ToolShapedRecipe {
    // Recipes are built after the item/fluid registries bind. Do not construct the JEI example
    // during Loader_Tools.run(), which registers the serializer before those registries.
    private static final class IngredientHolder {
        private static final ContainerIngredient VALUE = new ContainerIngredient();
    }

    public static ContainerIngredient creosote() { return IngredientHolder.VALUE; }

    public static final RecipeSerializer<CreosoteAxleRecipe> SERIALIZER =
            CraftingRecipeCompat.wrapShapedSerializer(CreosoteAxleRecipe::new, r -> r);

    public CreosoteAxleRecipe(ShapedRecipe base) {
        super(base, false);
    }

    @Override public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }

//? if >=1.21.1 {
    /*/^* No registry-bound example is constructed during serializer registration. ^/
    public static final class ContainerIngredient implements ICustomIngredient, FiniteFluidCraftingIngredient {
        public static final MapCodec<ContainerIngredient> CODEC = MapCodec.unit(CreosoteAxleRecipe::creosote);
*///?} else {
    public static void registerIngredient() {
        CraftingHelper.register(ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, ("creosote_container_1000").toLowerCase()), ContainerIngredient.SERIALIZER);
    }

    /** A real, drainable 1000 mB creosote vessel; viewers show cells and wooden buckets. */
    public static final class ContainerIngredient extends AbstractIngredient implements FiniteFluidCraftingIngredient {
        private static final IIngredientSerializer<ContainerIngredient> SERIALIZER = new IIngredientSerializer<>() {
            @Override public ContainerIngredient parse(FriendlyByteBuf buffer) { return creosote(); }
            @Override public ContainerIngredient parse(JsonObject json) { return creosote(); }
            @Override public void write(FriendlyByteBuf buffer, ContainerIngredient ingredient) { }
        };

        private ContainerIngredient() {
            super(examples().map(Ingredient.ItemValue::new));
        }
//?}

        private static FluidStack required() {
            var fluid = GTFluids.stillFluid("Oil_Creosote");
            return fluid == null ? FluidStack.EMPTY : new FluidStack(fluid, 1000);
        }

        /** Display every compatible native finite vessel, not just one representative cell. */
        private static java.util.stream.Stream<ItemStack> examples() {
            return FiniteCraftingVessels.examples(required().getFluid()).stream();
        }
        @Override public boolean test(@org.jetbrains.annotations.Nullable ItemStack input) {
            return remainder(input) != null;
        }

        @Override
        public @org.jetbrains.annotations.Nullable ItemStack remainder(@org.jetbrains.annotations.Nullable ItemStack input) {
            if (!FiniteFluidCraftingIngredient.physical(input)) return null;
            var need = required();
            return need.isEmpty() ? null : FiniteFluidCraftingIngredient.drainVessel(input, 1000,
                    fluid -> StackCompat.sameFluid(fluid, need));
        }

//? if >=1.21.1 {
        /*@Override public java.util.stream.Stream<ItemStack> getItems() { return examples(); }
*///?} else {
//?}
        @Override public boolean isSimple() { return false; }
//? if >=1.21.1 {
        /*@Override public IngredientType<?> getType() { return NeoRecipeSerializers.CREOSOTE_CONTAINER.get(); }
*///?} else {
        @Override public IIngredientSerializer<? extends Ingredient> getSerializer() { return SERIALIZER; }
        @Override public JsonElement toJson() {
            JsonObject json = new JsonObject();
            json.addProperty("type", ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, ("creosote_container_1000").toLowerCase()).toString());
            return json;
        }
//?}
    }
}
