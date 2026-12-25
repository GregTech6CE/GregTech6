package gregtech.content.recipe;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTCustomIngredient;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.item.FluidDisplayItemLike;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidDisplayBinding;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.mod.GregTechIdentity;
import java.util.stream.Stream;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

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

    public static ContainerIngredient creosote() {
        return IngredientHolder.VALUE;
    }

    public static Ingredient creosoteIngredient() {
        return creosote().asIngredient();
    }

    public static final RecipeSerializer<CreosoteAxleRecipe> SERIALIZER =
            CraftingRecipeCompat.wrapShapedSerializer(CreosoteAxleRecipe::new, r -> r);

    public CreosoteAxleRecipe(ShapedRecipe base) {
        super(base, false);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }

    @Override
    protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
        var remains = super.onGetRemainingItems(grid);
        for (int slot = 0; slot < grid.size(); slot++) {
            var original = grid.getItem(slot);
            if (creosote().test(original)) remains.set(slot, ContainerIngredient.drainOne(original));
        }
        return remains;
    }

    /** A real, drainable 1000 mB creosote vessel; viewers show cells and wooden buckets. */
    public static final class ContainerIngredient extends GTCustomIngredient {
        public static final Type<ContainerIngredient> TYPE = Type.unit(
                ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, "creosote_container_1000"),
                CreosoteAxleRecipe::creosote);

        private ContainerIngredient() {}

        @Override
        protected Type<ContainerIngredient> ingredientType() {
            return TYPE;
        }

        /** Display every compatible native finite vessel, not just one representative cell. */
        @Override
        protected Stream<ItemStack> displayItems() {
            var fluid = GTFluids.stillFluid("Oil_Creosote");
            return FiniteCraftingVessels.examples(fluid == null ? Fluids.EMPTY : fluid).stream();
        }

        @Override
        public boolean test(@Nullable ItemStack input) {
            if (input == null
                    || input.isEmpty()
                    || input.getItem() instanceof FluidDisplayItemLike
                    || FluidDisplayBinding.hasPayload(input)) return false;
            var need = FluidAmount.of(GTFluids.stillFluid("Oil_Creosote"), 1000);
            if (need.isEmpty()) return false;
            var one = input.copyWithCount(1);
            var handler = StackCompat.fluidHandler(one);
            if (handler == null) return false;
            var before = StackCompat.fluidContained(one);
            if (before.isEmpty() || !FluidCompat.sameFluid(before, need) || before.amount() < 1000) return false;
            var taken = handler.drain(need, GTFluidHandler.FluidAction.EXECUTE);
            if (taken.isEmpty() || !FluidCompat.sameFluid(taken, need) || taken.amount() != 1000) return false;
            var after = StackCompat.fluidContained(handler.getContainer());
            // Reject creative/infinite handlers even if they claim to drain successfully.
            return before.amount() - after.amount() == 1000;
        }

        static ItemStack drainOne(ItemStack input) {
            var handler = StackCompat.fluidHandlerOrThrow(input.copyWithCount(1));
            var need = FluidAmount.of(GTFluids.stillFluid("Oil_Creosote"), 1000);
            var drained = handler.drain(need, GTFluidHandler.FluidAction.EXECUTE);
            if (drained.isEmpty() || !FluidCompat.sameFluid(drained, need) || drained.amount() != 1000) {
                throw new IllegalStateException("Creosote axle did not drain 1000 mB");
            }
            return handler.getContainer();
        }
    }
}
