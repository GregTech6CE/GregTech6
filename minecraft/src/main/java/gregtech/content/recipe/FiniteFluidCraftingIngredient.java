package gregtech.content.recipe;

import gregtech.content.item.FluidDisplayItemLike;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.FluidDisplayBinding;
import gregtech.engine.stack.StackCompat;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.common.crafting.CompoundIngredient;
import net.minecraftforge.fluids.FluidStack;
//?}

/** A crafting ingredient that drains a finite amount and can return the resulting container. */
public interface FiniteFluidCraftingIngredient {
    static boolean contains(Ingredient ingredient) {
        var custom = CraftingRecipeCompat.customIngredientOf(ingredient);
        return custom instanceof FiniteFluidCraftingIngredient
                || alternatives(custom).stream().anyMatch(FiniteFluidCraftingIngredient::contains);
    }

    /** For an already matched slot, use the first passing alternative as the loader does. */
    static @Nullable FiniteFluidCraftingIngredient matched(Ingredient ingredient, ItemStack stack) {
        var custom = CraftingRecipeCompat.customIngredientOf(ingredient);
        if (custom instanceof FiniteFluidCraftingIngredient finite) return finite;
        for (var alternative : alternatives(custom)) {
            if (alternative.test(stack)) return matched(alternative, stack);
        }
        return null;
    }

    private static Collection<Ingredient> alternatives(@Nullable Object custom) {
        if (!(custom instanceof CompoundIngredient compound)) return List.of();
//? if >=1.21.1 {
        /*return compound.children();
*///?} else {
        return compound.getChildren();
//?}
    }

    static boolean physical(ItemStack stack) {
        return stack != null && !stack.isEmpty() && !(stack.getItem() instanceof FluidDisplayItemLike)
                && !FluidDisplayBinding.hasPayload(stack);
    }

    static @Nullable ItemStack drainVessel(ItemStack input, int amount, Predicate<FluidStack> accepts) {
        var handler = StackCompat.fluidHandler(input.copyWithCount(1));
        if (handler == null) return null;
        var before = StackCompat.fluidContained(handler.getContainer());
        if (before.isEmpty() || before.getAmount() < amount || !accepts.test(before)) return null;
        var needed = FluidCompat.copyWithAmount(before, amount);
        var taken = handler.drain(needed, FluidCompat.EXECUTE);
        if (taken.getAmount() != amount || !StackCompat.sameFluid(taken, needed)) return null;
        var remainder = handler.getContainer();
        var after = StackCompat.fluidContained(remainder);
        return before.getAmount() - after.getAmount() == amount ? remainder : null;
    }

    @Nullable ItemStack remainder(ItemStack stack);

    default ItemStack drainOne(ItemStack stack) {
        var remainder = remainder(stack);
        if (remainder == null) throw new IllegalStateException("Matched finite ingredient could not be drained");
        return remainder;
    }
}
