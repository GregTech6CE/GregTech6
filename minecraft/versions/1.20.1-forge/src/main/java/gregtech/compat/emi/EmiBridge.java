package gregtech.compat.emi;

import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.content.recipe.RecipeLookupCompat;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidCompat;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/** Thin EMI protocol adapter for 1.20.1 Forge. */
final class EmiBridge {
    private EmiBridge() {}

    static EmiStack fluidStack(FluidStack stack) {
        return EmiStack.of(stack.getFluid(), stack.getTag(), stack.getAmount());
    }

    static EmiStack fluidStack(FluidAmount stack) {
        return fluidStack(FluidCompat.toNative(stack));
    }

    static EmiStack displayFluid(FluidStack stack) {
        return Client.displayFluid(stack);
    }

    static EmiStack displayFluid(FluidAmount stack) {
        return Client.displayFluid(FluidCompat.toNative(stack));
    }

    private static final class Client {
        static EmiStack displayFluid(FluidStack stack) {
            var nativeStack = fluidStack(stack);
            var client = net.minecraft.client.Minecraft.getInstance();
            if (client.level == null) return nativeStack;
            var display = gregtech.engine.fluid.FluidDisplayBinding.display(stack, client.level.registryAccess());
            return display.isEmpty() ? nativeStack : new FluidDisplayEmiStack(nativeStack, EmiStack.of(display));
        }
    }

    static boolean isPlainFluid(EmiStack stack) {
        return !stack.hasNbt();
    }

    static FluidStack toFluidStack(Fluid fluid, int amount, EmiStack source) {
        return new FluidStack(fluid, amount, source.getNbt());
    }

    static FluidAmount toFluidAmount(Fluid fluid, int amount, EmiStack source) {
        return FluidCompat.fromNative(toFluidStack(fluid, amount, source));
    }

    abstract static class WrappedFluidEmiStack extends EmiStack {
        protected abstract EmiStack wrappedFluid();

        @Override
        public CompoundTag getNbt() {
            return wrappedFluid().getNbt();
        }
    }

    abstract static class BackingCraftingRecipe extends EmiCraftingRecipe {
        private @Nullable Recipe<?> backingRecipe;
        private volatile boolean backingResolved;

        protected BackingCraftingRecipe(
                List<EmiIngredient> inputs,
                EmiStack output,
                ResourceLocation id,
                boolean shapeless,
                @Nullable RecipeLookupCompat.RecipeEntry initialBacking) {
            super(inputs, output, id, shapeless);
            this.backingRecipe = initialBacking == null ? null : initialBacking.recipe();
            this.backingResolved = initialBacking != null;
        }

        protected abstract @Nullable RecipeLookupCompat.CraftingEntry resolveBacking();

        @Override
        public @Nullable Recipe<?> getBackingRecipe() {
            if (!backingResolved) {
                var resolved = resolveBacking();
                backingRecipe = resolved == null ? null : resolved.recipe();
                backingResolved = true;
            }
            return backingRecipe;
        }
    }
}
