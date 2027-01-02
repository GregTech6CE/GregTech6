package gregtech.compat.jei;

import gregtech.bridge.platform.LoaderHooks;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.families.WireSizeRecipeFamily;
import gregtech.content.recipe.WireSizeRules;
import gregtech.engine.inventory.menu.AdvancedCraftingMenu;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IIngredientConsumer;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import mezz.jei.api.recipe.transfer.RecipeTransferResult;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * Runtime smoke GameTest verifying live {@link WireSizeRecipeFamily} JEI materialization,
 * {@link UnifiedDynamicJeiPlugin.DynamicCraftingTransferGuard} /
 * {@link UnifiedDynamicJeiPlugin.PlayerCraftingTransferGuard} menu-wiring (including 1.21.1
 * {@code RecipeHolder} unwrapping), and live copper wire display-override cycling. Detailed guard
 * slot-filtering and 15-step cycling matrices live in {@code WireSizeJeiTransferTest}.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class WireSizeJeiTransferTests {
    private static final String BATCH = "dynamic_recipe_families";

    private WireSizeJeiTransferTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void guardPreservesContextForPlainRecipesAndFiltersDynamicWireViews(GameTestHelper helper) {
        if (!LoaderHooks.isModLoaded("jei")) {
            helper.succeed();
            return;
        }
        JeiChecks.run(helper);
    }

    /** Isolated behind {@link LoaderHooks#isModLoaded} so JEI types never initialize when JEI is absent. */
    private static final class JeiChecks {
        private static final IRecipeTransferError INTERNAL_ERROR = () -> IRecipeTransferError.Type.INTERNAL;
        private static final IRecipeTransferError USER_ERROR = () -> IRecipeTransferError.Type.USER_FACING;

        private JeiChecks() {}

        static void run(GameTestHelper helper) {
            var manager = helper.getLevel().getRecipeManager();
            var access = helper.getLevel().registryAccess();
            Object plainRecipe = manager.byKey(
                            ResourceLocation.fromNamespaceAndPath("gt6ce", "hand/axle/axle_steel_1"))
                    .orElse(null);
            helper.assertTrue(plainRecipe != null, "gt6ce:hand/axle/axle_steel_1 recipe is loaded");

            var registry = new DynamicLookupRegistry();
            registry.registerFamily(new WireSizeRecipeFamily());

            Item copper1x = WireSizeRules.wireItem("copper", 1);
            Item copper2x = WireSizeRules.wireItem("copper", 2);
            Item copper4x = WireSizeRules.wireItem("copper", 4);
            Item copper8x = WireSizeRules.wireItem("copper", 8);
            Item copper16x = WireSizeRules.wireItem("copper", 16);
            helper.assertTrue(
                    copper1x != null && copper2x != null && copper4x != null && copper8x != null && copper16x != null,
                    "copper 1x/2x/4x/8x/16x wires exist");

            // Materialize live WireSizeRecipeFamily entries through UnifiedDynamicJeiPlugin.
            var oneXOut = UnifiedDynamicJeiPlugin.lookup(
                    registry, FocusQuery.outputItem(new ItemStack(copper1x)), manager);
            helper.assertTrue(
                    oneXOut.size() == 1 && oneXOut.get(0).recipe() instanceof DynamicSummaryJeiRecipe,
                    "1x wire R materializes as DynamicSummaryJeiRecipe");
            var splitSummary = (DynamicSummaryJeiRecipe) oneXOut.get(0).recipe();

            var fourXOut = UnifiedDynamicJeiPlugin.lookup(
                    registry, FocusQuery.outputItem(new ItemStack(copper4x)), manager);
            helper.assertTrue(
                    fourXOut.size() == 1 && fourXOut.get(0).recipe() instanceof DynamicSummaryJeiRecipe,
                    "4x wire R materializes as DynamicSummaryJeiRecipe");
            var mergeSummary = (DynamicSummaryJeiRecipe) fourXOut.get(0).recipe();

            var twoXOut = UnifiedDynamicJeiPlugin.lookup(
                    registry, FocusQuery.outputItem(new ItemStack(copper2x)), manager);
            helper.assertTrue(
                    twoXOut.size() == 1 && twoXOut.get(0).recipe() instanceof ShapelessRecipe,
                    "2x wire R materializes as deterministic ShapelessRecipe");
            var deterministicMerge = twoXOut.get(0).recipe();
            helper.assertTrue(
                    deterministicMerge.getIngredients().size() == 2
                            && deterministicMerge.getResultItem(access).is(copper2x),
                    "2x wire R is 1x + 1x -> 2x");

            var eightXUses = UnifiedDynamicJeiPlugin.lookup(
                    registry, FocusQuery.inputItem(new ItemStack(copper8x)), manager);
            var deterministicSplit = eightXUses.stream()
                    .map(e -> e.recipe())
                    .filter(ShapelessRecipe.class::isInstance)
                    .findFirst()
                    .orElse(null);
            helper.assertTrue(
                    deterministicSplit != null
                            && deterministicSplit.getIngredients().size() == 1
                            && deterministicSplit.getResultItem(access).is(copper1x)
                            && deterministicSplit.getResultItem(access).getCount() == 8,
                    "8x wire U includes deterministic 8x -> 8 x 1x ShapelessRecipe");

            // Menu-wiring smoke for AdvancedCraftingMenu and InventoryMenu guards (including wrapped RecipeHolder).
            var helperStub = new StubHelper();
            var contextCalls = new AtomicInteger();
            var legacyCalls = new AtomicInteger();
            var completed = new AtomicReference<RecipeTransferResult>();
            var guard = new UnifiedDynamicJeiPlugin.DynamicCraftingTransferGuard<>(
                    helperStub,
                    new RecordingHandler<AdvancedCraftingMenu, Object>(
                            AdvancedCraftingMenu.class,
                            contextCalls,
                            legacyCalls,
                            ctx -> ctx.completeRecipeTransfer(RecipeTransferResult.SUCCESS)));

            IRecipeSlotsView oneSlot = () -> List.of(new StubSlotView(1));
            IRecipeSlotsView emptySlots = () -> List.of(new StubSlotView(0));
            helper.assertTrue(
                    guard.transferRecipe(new StubContext<>(42, plainRecipe, oneSlot, completed), true) == null
                            && completed.get() == RecipeTransferResult.SUCCESS,
                    "plain recipe transfers cleanly and completes context");
            helper.assertTrue(
                    guard.transferRecipe(new StubContext<>(1, mergeSummary, emptySlots, null), false) == INTERNAL_ERROR
                            && guard.transferRecipe(
                                            new StubContext<>(
                                                    20,
                                                    wrapForJei(splitSummary.specId(), splitSummary),
                                                    emptySlots,
                                                    null),
                                            false)
                                    == INTERNAL_ERROR,
                    "raw and wrapped DynamicSummaryJeiRecipe views are blocked");
            helper.assertTrue(
                    guard.transferRecipe(
                                            new StubContext<>(
                                                    3,
                                                    wrapForJei(twoXOut.get(0).id(), deterministicMerge),
                                                    () -> List.of(new StubSlotView(1), new StubSlotView(1)),
                                                    null),
                                            true)
                                    == null
                            && guard.transferRecipe(
                                            new StubContext<>(
                                                    4,
                                                    wrapForJei(eightXUses.get(0).id(), deterministicSplit),
                                                    oneSlot,
                                                    null),
                                            true)
                                    == null,
                    "deterministic 2x merge and 8x split forward via context");
            helper.assertTrue(
                    contextCalls.get() == 3 && legacyCalls.get() == 0,
                    "expected 3 context transfers and 0 legacy calls, got " + contextCalls.get() + " / "
                            + legacyCalls.get());

            var playerCalls = new AtomicInteger();
            var playerLegacyCalls = new AtomicInteger();
            var playerSlotsCount = new AtomicInteger();
            var playerGuard = new UnifiedDynamicJeiPlugin.PlayerCraftingTransferGuard<>(
                    helperStub,
                    new RecordingHandler<InventoryMenu, Object>(
                            InventoryMenu.class,
                            playerCalls,
                            playerLegacyCalls,
                            ctx -> playerSlotsCount.set(
                                    ctx.getRecipeSlots().getSlotViews(RecipeIngredientRole.INPUT).size())));
            IRecipeSlotsView valid2x2 = () -> List.of(
                    new StubSlotView(1),
                    new StubSlotView(1),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0));
            helper.assertTrue(
                    playerGuard.transferRecipe(
                                    new StubContext<>(30, wrapForJei(splitSummary.specId(), splitSummary), valid2x2, null),
                                    false)
                            == INTERNAL_ERROR,
                    "player 2x2 guard blocks wrapped DynamicSummaryJeiRecipe");
            helper.assertTrue(
                    playerGuard.transferRecipe(
                                    new StubContext<>(
                                            31, wrapForJei(twoXOut.get(0).id(), deterministicMerge), valid2x2, null),
                                    true)
                            == null,
                    "player 2x2 guard forwards deterministic 2x2 wire merge");
            helper.assertTrue(
                    playerCalls.get() == 1 && playerLegacyCalls.get() == 0 && playerSlotsCount.get() == 4,
                    "player 2x2 guard filters 9-slot view down to 4 slots");

            // Real copper 1x split summary overrides render real 2x and 16x copper wires at center slot 4.
            var inputsRef = new AtomicReference<List<List<ItemStack>>>(List.of());
            UnifiedCraftingJeiExtension.layout(
                    splitSummary,
                    (IRecipeLayoutBuilder) Proxy.newProxyInstance(
                            IRecipeLayoutBuilder.class.getClassLoader(),
                            new Class<?>[] {IRecipeLayoutBuilder.class},
                            (p, m, a) -> null),
                    (ICraftingGridHelper) Proxy.newProxyInstance(
                            ICraftingGridHelper.class.getClassLoader(),
                            new Class<?>[] {ICraftingGridHelper.class},
                            (p, m, a) -> {
                                if ("createAndSetInputs".equals(m.getName())) {
                                    @SuppressWarnings("unchecked")
                                    var list = (List<List<ItemStack>>) a[1];
                                    inputsRef.set(list);
                                    return List.of();
                                }
                                return null;
                            }),
                    (IFocusGroup) Proxy.newProxyInstance(
                            IFocusGroup.class.getClassLoader(),
                            new Class<?>[] {IFocusGroup.class},
                            (p, m, a) -> Stream.empty()));
            helper.assertTrue(
                    inputsRef.get().size() == 1 && inputsRef.get().get(0).isEmpty(),
                    "1x split R summary keeps real input slot empty");

            var inputSlots = new ArrayList<StubSlotDrawable>(9);
            var drawables = new ArrayList<IRecipeSlotDrawable>(10);
            for (int i = 0; i < 9; i++) {
                var slot = new StubSlotDrawable(RecipeIngredientRole.INPUT);
                inputSlots.add(slot);
                drawables.add(slot);
            }
            var outputSlot = new StubSlotDrawable(RecipeIngredientRole.OUTPUT);
            drawables.add(outputSlot);

            int seed = splitSummary.specId().hashCode();
            long baseStep = Math.floorMod(-Integer.toUnsignedLong(seed), 15L);
            for (int step : new int[] {0, 14}) {
                UnifiedCraftingJeiExtension.applyDisplayOverrides(splitSummary.spec(), drawables, baseStep + step);
                int expectedSize = 2 + step;
                Item expectedWire = WireSizeRules.wireItem("copper", expectedSize);
                helper.assertTrue(
                        inputSlots.get(4).overrideStack.is(expectedWire)
                                && outputSlot.overrideStack.is(copper1x)
                                && outputSlot.overrideStack.getCount() == expectedSize,
                        "1x split step " + step + " renders " + expectedSize + "x copper wire -> " + expectedSize
                                + "x 1x copper");
            }

            helper.succeed();
        }

        private static Object wrapForJei(ResourceLocation id, CraftingRecipe recipe) {
//? if >=1.21.1 {
            /*return new RecipeHolder<>(id, recipe);
*///?} else {
            return recipe;
//?}
        }

        /** Concrete stub avoids JDK Proxy eager resolution of client-only method types on DEDICATED_SERVER. */
        private static final class StubSlotDrawable extends StubSlotView implements IRecipeSlotDrawable {
            private final RecipeIngredientRole role;
            ItemStack overrideStack = ItemStack.EMPTY;

            StubSlotDrawable(RecipeIngredientRole role) {
                super(0);
                this.role = role;
            }

            @Override
            public RecipeIngredientRole getRole() {
                return role;
            }

            @Override
            public Optional<ItemStack> getDisplayedItemStack() {
                return overrideStack.isEmpty() ? Optional.empty() : Optional.of(overrideStack);
            }

            @Override
            public IIngredientConsumer createDisplayOverrides() {
                return (IIngredientConsumer) Proxy.newProxyInstance(
                        IIngredientConsumer.class.getClassLoader(),
                        new Class<?>[] {IIngredientConsumer.class},
                        (proxy, method, args) -> switch (method.getName()) {
                            case "addItemStack" -> {
                                overrideStack = ((ItemStack) args[0]).copy();
                                yield proxy;
                            }
                            case "addItemStacks" -> {
                                @SuppressWarnings("unchecked")
                                List<ItemStack> stacks = (List<ItemStack>) args[0];
                                overrideStack = stacks.isEmpty() ? ItemStack.EMPTY : stacks.get(0).copy();
                                yield proxy;
                            }
                            default -> throw new UnsupportedOperationException(method.getName());
                        });
            }

            @Override
            public void clearDisplayOverrides() {
                overrideStack = ItemStack.EMPTY;
            }

            @Override
            public void draw(GuiGraphics guiGraphics) {}

            @Override
            public void drawHoverOverlays(GuiGraphics guiGraphics) {}

            @Override
            @SuppressWarnings("removal")
            public List<Component> getTooltip() {
                return List.of();
            }

            @Override
            public void getTooltip(ITooltipBuilder tooltip) {}

            @Override
            public void drawTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {}

            @Override
            public boolean isMouseOver(double mouseX, double mouseY) {
                return false;
            }

            @Override
            public void setPosition(int x, int y) {}

            @Override
            public Rect2i getRect() {
                return null;
            }

            @Override
            public Rect2i getAreaIncludingBackground() {
                return null;
            }
        }
    }

    private static final class RecordingHandler<C extends AbstractContainerMenu, R>
            implements IRecipeTransferHandler<C, R> {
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

    private static final class StubHelper implements IRecipeTransferHandlerHelper {
        @Override
        public IRecipeTransferError createInternalError() {
            return JeiChecks.INTERNAL_ERROR;
        }

        @Override
        public IRecipeTransferError createUserErrorWithTooltip(Component tooltipMessage) {
            return JeiChecks.USER_ERROR;
        }

        @Override
        public IRecipeTransferError createUserErrorForMissingSlots(
                Component tooltipMessage, Collection<IRecipeSlotView> missingItemSlots) {
            return JeiChecks.USER_ERROR;
        }

        @Override
        public <C extends AbstractContainerMenu, R> IRecipeTransferInfo<C, R> createBasicRecipeTransferInfo(
                Class<? extends C> containerClass,
                MenuType<C> menuType,
                RecipeType<R> recipeType,
                int recipeSlotStart,
                int recipeSlotCount,
                int inventorySlotStart,
                int inventorySlotCount) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <C extends AbstractContainerMenu, R>
                IRecipeTransferHandler<C, R> createUnregisteredRecipeTransferHandler(
                        IRecipeTransferInfo<C, R> recipeTransferInfo) {
            throw new UnsupportedOperationException();
        }

        @Override
        public IRecipeSlotsView createRecipeSlotsView(List<IRecipeSlotView> slotViews) {
            return () -> slotViews;
        }

        @Override
        public boolean recipeTransferHasServerSupport() {
            return true;
        }

//? if >=1.21.1 {
        /*@Override
        public Map<Integer, Ingredient> getGuiSlotIndexToIngredientMap(RecipeHolder<CraftingRecipe> recipe) {
            throw new UnsupportedOperationException();
        }
*///?} else {
        @Override
        public Map<Integer, Ingredient> getGuiSlotIndexToIngredientMap(CraftingRecipe recipe) {
            throw new UnsupportedOperationException();
        }
//?}
    }

    private static final class StubContext<R, C extends AbstractContainerMenu> implements IRecipeTransferContext<R, C> {
        private final int transferId;
        private final R recipe;
        private final IRecipeSlotsView slots;
        private final AtomicReference<RecipeTransferResult> completed;

        StubContext(int transferId, R recipe, IRecipeSlotsView slots, AtomicReference<RecipeTransferResult> completed) {
            this.transferId = transferId;
            this.recipe = recipe;
            this.slots = slots;
            this.completed = completed;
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
            return false;
        }
    }

    private static class StubSlotView implements IRecipeSlotView {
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
        public Optional<TagKey<?>> getTagKey() {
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
