package gregtech.compat.jei;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.RecipeTransferResult;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

final class WireSizeJeiTransferSupport {
    private WireSizeJeiTransferSupport() {}

    static final class RecordingHandler<C extends AbstractContainerMenu, R> implements IRecipeTransferHandler<C, R> {
        private final Class<C> containerClass;
        private final AtomicInteger contextCalls;
        private final AtomicInteger legacyCalls;
        private final Consumer<IRecipeTransferContext<R, C>> onContext;

        RecordingHandler(
                Class<C> containerClass,
                AtomicInteger contextCalls,
                AtomicInteger legacyCalls,
                Consumer<IRecipeTransferContext<R, C>> onContext) {
            this.containerClass = containerClass;
            this.contextCalls = contextCalls;
            this.legacyCalls = legacyCalls;
            this.onContext = onContext;
        }

        @Override
        public Class<? extends C> getContainerClass() {
            return containerClass;
        }

        @Override
        public Optional<MenuType<C>> getMenuType() {
            return Optional.empty();
        }

        @Override
        @SuppressWarnings("unchecked")
        public RecipeType<R> getRecipeType() {
            return (RecipeType<R>) (RecipeType<?>) RecipeTypes.CRAFTING;
        }

        @Override
        @SuppressWarnings("removal")
        public IRecipeTransferError transferRecipe(
                C container,
                R recipe,
                IRecipeSlotsView recipeSlots,
                Player player,
                boolean maxTransfer,
                boolean doTransfer) {
            legacyCalls.incrementAndGet();
            return null;
        }

        @Override
        public IRecipeTransferError transferRecipe(IRecipeTransferContext<R, C> context, boolean doTransfer) {
            contextCalls.incrementAndGet();
            onContext.accept(context);
            return null;
        }
    }

    static final class StubContext<R, C extends AbstractContainerMenu> implements IRecipeTransferContext<R, C> {
        private final int transferId;
        private final R recipe;
        private final IRecipeSlotsView slots;
        private final AtomicReference<RecipeTransferResult> completed;
        private final boolean maxTransfer;

        StubContext(int transferId, R recipe, IRecipeSlotsView slots, AtomicReference<RecipeTransferResult> completed) {
            this(transferId, recipe, slots, completed, false);
        }

        StubContext(
                int transferId,
                R recipe,
                IRecipeSlotsView slots,
                AtomicReference<RecipeTransferResult> completed,
                boolean maxTransfer) {
            this.transferId = transferId;
            this.recipe = recipe;
            this.slots = slots;
            this.completed = completed;
            this.maxTransfer = maxTransfer;
        }

        @Override
        public int getTransferId() {
            return transferId;
        }

        @Override
        public void completeRecipeTransfer(RecipeTransferResult result) {
            if (completed != null) completed.set(result);
        }

        @Override
        public R getRecipe() {
            return recipe;
        }

        @Override
        @SuppressWarnings("unchecked")
        public RecipeType<R> getRecipeType() {
            return (RecipeType<R>) (RecipeType<?>) RecipeTypes.CRAFTING;
        }

        @Override
        public C getContainer() {
            return null;
        }

        @Override
        public AbstractContainerScreen<C> getScreen() {
            return null;
        }

        @Override
        public IRecipeSlotsView getRecipeSlots() {
            return slots;
        }

        @Override
        public Player getPlayer() {
            return null;
        }

        @Override
        public boolean isMaxTransfer() {
            return maxTransfer;
        }
    }

    static class StubSlotView implements IRecipeSlotView {
        private final List<ITypedIngredient<?>> items;

        StubSlotView(int candidateCount) {
            var list = new ArrayList<ITypedIngredient<?>>(candidateCount);
            for (int i = 0; i < candidateCount; i++) {
                list.add(new StubIngredient());
            }
            this.items = list;
        }

        @Override
        public Stream<ITypedIngredient<?>> getAllIngredients() {
            return items.stream();
        }

        @Override
        public List<ITypedIngredient<?>> getAllIngredientsList() {
            return items;
        }

        @Override
        public Optional<ITypedIngredient<?>> getDisplayedIngredient() {
            return items.isEmpty() ? Optional.empty() : Optional.of(items.get(0));
        }

        @Override
        public Stream<ITypedIngredient<?>> getDisplayedIngredients() {
            return items.stream();
        }

        @Override
        public Optional<net.minecraft.tags.TagKey<?>> getTagKey() {
            return Optional.empty();
        }

        @Override
        public RecipeIngredientRole getRole() {
            return RecipeIngredientRole.INPUT;
        }

        @Override
        public void drawHighlight(GuiGraphics guiGraphics, int color) {}

        @Override
        public Optional<String> getSlotName() {
            return Optional.empty();
        }
    }

    private static final class StubIngredient implements ITypedIngredient<Object> {
        @Override
        public IIngredientType<Object> getType() {
            return () -> Object.class;
        }

        @Override
        public Object getIngredient() {
            return this;
        }

        @Override
        public ITypedIngredient<Object> normalize(IIngredientHelper<Object> ingredientHelper) {
            return this;
        }

        @Override
        public <V> Optional<V> getIngredient(IIngredientType<V> ingredientType) {
            return Optional.empty();
        }
    }
}
