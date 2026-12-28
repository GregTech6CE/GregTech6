package gregtech.compat.jei;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.engine.fluid.FluidAmount;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.inputs.IJeiGuiEventListener;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;

/** Thin JEI 19 protocol adapter for 1.21.1 NeoForge. */
final class JeiBridge {
    private JeiBridge() {}

    static IIngredientType<FluidStack> fluidStackType() {
        return NeoForgeTypes.FLUID_STACK;
    }

    static Optional<FluidAmount> fluidIngredient(ITypedIngredient<?> ingredient) {
        return ingredient.getIngredient(NeoForgeTypes.FLUID_STACK).map(FluidCompat::fromNative);
    }

    static void addFluidIngredient(IIngredientAcceptor<?> acceptor, FluidAmount fluid) {
        acceptor.addIngredient(NeoForgeTypes.FLUID_STACK, FluidCompat.toNative(fluid));
    }

    static IFocus<?> createFluidFocus(IFocusFactory factory, RecipeIngredientRole role, FluidAmount fluid) {
        return factory.createFocus(role, NeoForgeTypes.FLUID_STACK, FluidCompat.toNative(fluid));
    }

    static void setFluidTooltipIngredient(IIngredientManager manager, ITooltipBuilder tooltip, FluidAmount fluid) {
        manager.createTypedIngredient(NeoForgeTypes.FLUID_STACK, FluidCompat.toNative(fluid))
                .ifPresent(tooltip::setIngredient);
    }

    static void addFluidTooltipCallback(IRecipeSlotBuilder slot, BiConsumer<FluidAmount, List<Component>> callback) {
        slot.addTooltipCallback((view, tooltip) -> view.getDisplayedIngredient(NeoForgeTypes.FLUID_STACK)
                .ifPresent(shown -> callback.accept(FluidCompat.fromNative(shown), tooltip)));
    }

    static List<Component> tooltipLines(ItemStack stack, TooltipFlag flag) {
        return Client.tooltipLines(stack, flag);
    }

    private static final class Client {
        static List<Component> tooltipLines(ItemStack stack, TooltipFlag flag) {
            var client = Minecraft.getInstance();
            return stack.getTooltipLines(Item.TooltipContext.of(client.level), client.player, flag);
        }
    }

    static Object unwrapRecipe(Object recipe) {
        return recipe instanceof RecipeHolder<?> holder ? holder.value() : recipe;
    }

    static mezz.jei.api.recipe.transfer.IRecipeTransferInfo<
                    net.minecraft.world.inventory.CraftingMenu, RecipeHolder<CraftingRecipe>>
            vanillaCraftingTransferInfo() {
        return new mezz.jei.api.recipe.transfer.IRecipeTransferInfo<>() {
            @Override
            public Class<net.minecraft.world.inventory.CraftingMenu> getContainerClass() {
                return net.minecraft.world.inventory.CraftingMenu.class;
            }

            @Override
            public Optional<net.minecraft.world.inventory.MenuType<net.minecraft.world.inventory.CraftingMenu>>
                    getMenuType() {
                return Optional.of(net.minecraft.world.inventory.MenuType.CRAFTING);
            }

            @Override
            public mezz.jei.api.recipe.RecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
                return RecipeTypes.CRAFTING;
            }

            @Override
            public boolean canHandle(
                    net.minecraft.world.inventory.CraftingMenu container, RecipeHolder<CraftingRecipe> recipe) {
                return container.slots.size() >= 46 && !(recipe.value() instanceof DynamicSummaryJeiRecipe);
            }

            @Override
            public List<net.minecraft.world.inventory.Slot> getRecipeSlots(
                    net.minecraft.world.inventory.CraftingMenu container, RecipeHolder<CraftingRecipe> recipe) {
                return container.slots.size() >= 10 ? container.slots.subList(1, 10) : List.of();
            }

            @Override
            public List<net.minecraft.world.inventory.Slot> getInventorySlots(
                    net.minecraft.world.inventory.CraftingMenu container, RecipeHolder<CraftingRecipe> recipe) {
                return container.slots.size() >= 46 ? container.slots.subList(10, 46) : List.of();
            }
        };
    }

    static mezz.jei.api.recipe.transfer.IRecipeTransferHandler<
                    net.minecraft.world.inventory.InventoryMenu, RecipeHolder<CraftingRecipe>>
            playerCraftingTransferHandler(mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper helper) {
        var info = helper.createBasicRecipeTransferInfo(
                net.minecraft.world.inventory.InventoryMenu.class, null, RecipeTypes.CRAFTING, 1, 4, 9, 36);
        return helper.createUnregisteredRecipeTransferHandler(info);
    }

    static void hideCraftingRecipes(IRecipeManager manager, Predicate<ResourceLocation> shouldHide) {
        var hidden = manager.createRecipeLookup(RecipeTypes.CRAFTING)
                .get()
                .filter(holder -> shouldHide.test(holder.id()))
                .toList();
        if (!hidden.isEmpty()) {
            manager.hideRecipes(RecipeTypes.CRAFTING, hidden);
        }
    }

    static void registerCraftingLookup(IAdvancedRegistration registration, JeiCraftingLookup lookup) {
        registration.addTypedRecipeManagerPlugin(
                RecipeTypes.CRAFTING, new ISimpleRecipeManagerPlugin<RecipeHolder<CraftingRecipe>>() {
                    @Override
                    public boolean isHandledInput(ITypedIngredient<?> input) {
                        return lookup.isHandledInput(input);
                    }

                    @Override
                    public boolean isHandledOutput(ITypedIngredient<?> output) {
                        return lookup.isHandledOutput(output);
                    }

                    @Override
                    public List<RecipeHolder<CraftingRecipe>> getRecipesForInput(ITypedIngredient<?> input) {
                        return lookup.getRecipesForInput(input).stream()
                                .map(e -> new RecipeHolder<>(e.id(), e.recipe()))
                                .toList();
                    }

                    @Override
                    public List<RecipeHolder<CraftingRecipe>> getRecipesForOutput(ITypedIngredient<?> output) {
                        return lookup.getRecipesForOutput(output).stream()
                                .map(e -> new RecipeHolder<>(e.id(), e.recipe()))
                                .toList();
                    }

                    @Override
                    public List<RecipeHolder<CraftingRecipe>> getAllRecipes() {
                        return lookup.getAllRecipes().stream()
                                .map(e -> new RecipeHolder<>(e.id(), e.recipe()))
                                .toList();
                    }
                });
    }

    abstract static class ScrollableEventListener implements IJeiGuiEventListener {
        protected abstract boolean onScroll(double y, double delta);

        @Override
        public boolean mouseScrolled(double x, double y, double dx, double dy) {
            return onScroll(y, dy);
        }
    }
}
