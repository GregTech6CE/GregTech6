package gregtech.compat.emi;

import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.content.recipe.RecipeLookupCompat;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidCompat;
import java.util.List;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/** Thin EMI protocol adapter for 1.21.1 NeoForge. */
final class EmiBridge {
    private EmiBridge() {}

    static EmiStack fluidStack(FluidAmount stack) {
        FluidStack nativeStack = FluidCompat.toNative(stack);
        return EmiStack.of(nativeStack.getFluid(), nativeStack.getComponentsPatch(), nativeStack.getAmount());
    }

    static EmiStack displayFluid(FluidAmount stack) {
        return Client.displayFluid(stack);
    }

    private static final class Client {
        static EmiStack displayFluid(FluidAmount stack) {
            var nativeStack = fluidStack(stack);
            var client = net.minecraft.client.Minecraft.getInstance();
            if (client.level == null) return nativeStack;
            var display = gregtech.engine.fluid.FluidDisplayBinding.display(stack, client.level.registryAccess());
            return display.isEmpty() ? nativeStack : new FluidDisplayEmiStack(nativeStack, EmiStack.of(display));
        }
    }

    static boolean isPlainFluid(EmiStack stack) {
        return stack.getComponentChanges().isEmpty();
    }

    static FluidAmount toFluidAmount(Fluid fluid, int amount, EmiStack source) {
        return FluidCompat.fromNative(
                new FluidStack(BuiltInRegistries.FLUID.wrapAsHolder(fluid), amount, source.getComponentChanges()));
    }

    abstract static class WrappedFluidEmiStack extends EmiStack {
        protected abstract EmiStack wrappedFluid();

        @Override
        public DataComponentPatch getComponentChanges() {
            return wrappedFluid().getComponentChanges();
        }
    }

    abstract static class BackingCraftingRecipe extends EmiCraftingRecipe {
        private @Nullable RecipeHolder<?> backingRecipe;
        private volatile boolean backingResolved;

        protected BackingCraftingRecipe(
                List<EmiIngredient> inputs,
                EmiStack output,
                ResourceLocation id,
                boolean shapeless,
                @Nullable RecipeLookupCompat.RecipeEntry initialBacking) {
            super(inputs, output, id, shapeless);
            this.backingRecipe =
                    initialBacking == null ? null : new RecipeHolder<>(initialBacking.id(), initialBacking.recipe());
            this.backingResolved = initialBacking != null;
        }

        protected abstract @Nullable RecipeLookupCompat.CraftingEntry resolveBacking();

        @Override
        public @Nullable RecipeHolder<?> getBackingRecipe() {
            if (!backingResolved) {
                var resolved = resolveBacking();
                backingRecipe = resolved == null ? null : new RecipeHolder<>(resolved.id(), resolved.recipe());
                backingResolved = true;
            }
            return backingRecipe;
        }
    }
}
