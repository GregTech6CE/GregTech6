package gregtech.compat.jei;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.engine.fluid.FluidAmount;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.forge.ForgeTypes;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.inputs.IJeiGuiEventListener;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraftforge.fluids.FluidStack;

/** Thin JEI 15 protocol adapter for 1.20.1 Forge. */
final class JeiBridge {
    private JeiBridge() {}

    static IIngredientType<FluidStack> fluidStackType() {
        return ForgeTypes.FLUID_STACK;
    }

    static Optional<FluidAmount> fluidIngredient(ITypedIngredient<?> ingredient) {
        return ingredient.getIngredient(ForgeTypes.FLUID_STACK).map(FluidCompat::fromNative);
    }

    static void addFluidIngredient(IIngredientAcceptor<?> acceptor, FluidAmount fluid) {
        acceptor.addIngredient(ForgeTypes.FLUID_STACK, FluidCompat.toNative(fluid));
    }

    static IFocus<?> createFluidFocus(IFocusFactory factory, RecipeIngredientRole role, FluidAmount fluid) {
        return factory.createFocus(role, ForgeTypes.FLUID_STACK, FluidCompat.toNative(fluid));
    }

    static void setFluidTooltipIngredient(IIngredientManager manager, ITooltipBuilder tooltip, FluidAmount fluid) {
        manager.createTypedIngredient(ForgeTypes.FLUID_STACK, FluidCompat.toNative(fluid))
                .ifPresent(tooltip::setIngredient);
    }

    static void addFluidTooltipCallback(IRecipeSlotBuilder slot, BiConsumer<FluidAmount, List<Component>> callback) {
        slot.addTooltipCallback((view, tooltip) -> view.getDisplayedIngredient(ForgeTypes.FLUID_STACK)
                .ifPresent(shown -> callback.accept(FluidCompat.fromNative(shown), tooltip)));
    }

    static List<Component> tooltipLines(ItemStack stack, TooltipFlag flag) {
        return Client.tooltipLines(stack, flag);
    }

    private static final class Client {
        static List<Component> tooltipLines(ItemStack stack, TooltipFlag flag) {
            return stack.getTooltipLines(Minecraft.getInstance().player, flag);
        }
    }

    static Object unwrapRecipe(Object recipe) {
        return recipe;
    }

    static void hideCraftingRecipes(IRecipeManager manager, Predicate<ResourceLocation> shouldHide) {
        var hidden = manager.createRecipeLookup(RecipeTypes.CRAFTING)
                .get()
                .filter(recipe -> shouldHide.test(recipe.getId()))
                .toList();
        if (!hidden.isEmpty()) {
            manager.hideRecipes(RecipeTypes.CRAFTING, hidden);
        }
    }

    static void registerCraftingLookup(IAdvancedRegistration registration, JeiCraftingLookup lookup) {
        registration.addTypedRecipeManagerPlugin(
                RecipeTypes.CRAFTING, new ISimpleRecipeManagerPlugin<CraftingRecipe>() {
                    @Override
                    public boolean isHandledInput(ITypedIngredient<?> input) {
                        return lookup.isHandledInput(input);
                    }

                    @Override
                    public boolean isHandledOutput(ITypedIngredient<?> output) {
                        return lookup.isHandledOutput(output);
                    }

                    @Override
                    public List<CraftingRecipe> getRecipesForInput(ITypedIngredient<?> input) {
                        return lookup.getRecipesForInput(input).stream()
                                .map(RecipeLookupCompat.CraftingEntry::recipe)
                                .toList();
                    }

                    @Override
                    public List<CraftingRecipe> getRecipesForOutput(ITypedIngredient<?> output) {
                        return lookup.getRecipesForOutput(output).stream()
                                .map(RecipeLookupCompat.CraftingEntry::recipe)
                                .toList();
                    }

                    @Override
                    public List<CraftingRecipe> getAllRecipes() {
                        return lookup.getAllRecipes().stream()
                                .map(RecipeLookupCompat.CraftingEntry::recipe)
                                .toList();
                    }
                });
    }

    abstract static class ScrollableEventListener implements IJeiGuiEventListener {
        protected abstract boolean onScroll(double y, double delta);

        @Override
        public boolean mouseScrolled(double x, double y, double delta) {
            return onScroll(y, delta);
        }
    }
}
