package gregtech.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.compat.dynamic.crafting.CraftingDisplaySpec;
import gregtech.compat.dynamic.crafting.GridShape;
import gregtech.compat.dynamic.crafting.SlotSpec;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.engine.inventory.menu.AdvancedCraftingMenu;
import gregtech.testjunit.VanillaTestBootstrap;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IIngredientConsumer;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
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
import mezz.jei.api.recipe.transfer.RecipeTransferResult;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for JEI crafting transfer guards ({@link UnifiedDynamicJeiPlugin.DynamicCraftingTransferGuard},
 * {@link UnifiedDynamicJeiPlugin.PlayerCraftingTransferGuard}) and 1x-split synchronized display-override
 * cycling ({@link UnifiedCraftingJeiExtension}).
 */
final class WireSizeJeiTransferTest {
    private static final IRecipeTransferError INTERNAL_ERROR = () -> IRecipeTransferError.Type.INTERNAL;
    private static final IRecipeTransferError USER_ERROR = () -> IRecipeTransferError.Type.USER_FACING;

    @BeforeAll
    static void initBootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void dynamicCraftingTransferGuardForwardsPlainAndDeterministicRecipesViaContextOnly() {
        var copper = new ItemStack(Items.COPPER_INGOT);
        var iron = new ItemStack(Items.IRON_INGOT);
        var gold = new ItemStack(Items.GOLD_INGOT);

        ShapelessRecipe plainRecipe = RecipeLookupCompat.shapeless(
                Mc.gregtechId("test/plain"),
                "",
                CraftingBookCategory.MISC,
                iron,
                NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.COPPER_INGOT)));
        ShapelessRecipe deterministicMerge = RecipeLookupCompat.shapeless(
                Mc.gregtechId("test/wire_merge_2x"),
                "",
                CraftingBookCategory.MISC,
                gold,
                NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.COPPER_INGOT), Ingredient.of(Items.COPPER_INGOT)));
        ShapelessRecipe deterministicSplit = RecipeLookupCompat.shapeless(
                Mc.gregtechId("test/wire_split_8x"),
                "",
                CraftingBookCategory.MISC,
                new ItemStack(Items.COPPER_INGOT, 8),
                NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.DIAMOND)));

        var mergeSummary = new DynamicSummaryJeiRecipe(new CraftingDisplaySpec(
                Mc.gregtechId("/wire_merge_r/test/4"),
                "wire_size",
                GridShape.shapeless(4),
                List.of(
                        new SlotSpec.Cycled(0, List.of(), false),
                        new SlotSpec.Cycled(1, List.of(), false),
                        new SlotSpec.Cycled(2, List.of(), false),
                        new SlotSpec.Cycled(3, List.of(), false)),
                iron,
                List.of(iron),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                new CycleSpec.CorrelatedFrames(List.of(
                        new CycleSpec.CorrelatedFrames.Frame(
                                List.of(gold, gold, ItemStack.EMPTY, ItemStack.EMPTY), iron),
                        new CycleSpec.CorrelatedFrames.Frame(List.of(copper, copper, copper, copper), iron))),
                null));
        var splitSummary = new DynamicSummaryJeiRecipe(splitSummarySpec());

        var helper = stubTransferHelper(true);
        var contextCalls = new AtomicInteger();
        var legacyCalls = new AtomicInteger();
        var completed = new AtomicReference<RecipeTransferResult>();
        var delegate = new RecordingHandler<AdvancedCraftingMenu, Object>(
                AdvancedCraftingMenu.class,
                contextCalls,
                legacyCalls,
                ctx -> ctx.completeRecipeTransfer(RecipeTransferResult.SUCCESS));
        var guard = new UnifiedDynamicJeiPlugin.DynamicCraftingTransferGuard<>(helper, delegate);

        // Plain recipe forwards via IRecipeTransferContext and preserves completion callback.
        IRecipeSlotsView plainSlots = () -> List.of(new StubSlotView(1));
        assertNull(guard.transferRecipe(new StubContext<>(42, plainRecipe, plainSlots, completed, false), true));
        assertEquals(1, contextCalls.get());
        assertEquals(0, legacyCalls.get());
        assertEquals(RecipeTransferResult.SUCCESS, completed.get());

        // Multi-partition merge summary and 1x split summary are rejected before calling delegate.
        IRecipeSlotsView emptyGrid = () -> List.of(new StubSlotView(0), new StubSlotView(0), new StubSlotView(0));
        assertSame(
                INTERNAL_ERROR,
                guard.transferRecipe(new StubContext<>(1, mergeSummary, emptyGrid, null, false), false));
        assertSame(
                INTERNAL_ERROR,
                guard.transferRecipe(new StubContext<>(2, splitSummary, emptyGrid, null, false), false));
        assertEquals(1, contextCalls.get());
        assertEquals(0, legacyCalls.get());

        // Deterministic 2x merge and 8x split forward via context overload.
        IRecipeSlotsView mergeSlots = () -> List.of(new StubSlotView(1), new StubSlotView(1));
        IRecipeSlotsView splitSlots = () -> List.of(new StubSlotView(1));
        assertNull(guard.transferRecipe(new StubContext<>(3, deterministicMerge, mergeSlots, null, true), true));
        assertNull(guard.transferRecipe(new StubContext<>(4, deterministicSplit, splitSlots, null, false), true));
        assertEquals(3, contextCalls.get());
        assertEquals(0, legacyCalls.get());
    }

    @Test
    void playerCraftingTransferGuardBlocksSummaryEnforcesServerSupportAndFilters2x2Slots() {
        var summary = new DynamicSummaryJeiRecipe(splitSummarySpec());
        ShapelessRecipe deterministicMerge = RecipeLookupCompat.shapeless(
                Mc.gregtechId("test/player_2x2"),
                "",
                CraftingBookCategory.MISC,
                new ItemStack(Items.GOLD_INGOT),
                NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.COPPER_INGOT), Ingredient.of(Items.COPPER_INGOT)));

        var contextCalls = new AtomicInteger();
        var legacyCalls = new AtomicInteger();
        var capturedSlots = new AtomicReference<List<IRecipeSlotView>>();
        var capturedTransferId = new AtomicInteger();
        var completed = new AtomicReference<RecipeTransferResult>();
        var delegate =
                new RecordingHandler<InventoryMenu, Object>(InventoryMenu.class, contextCalls, legacyCalls, ctx -> {
                    capturedTransferId.set(ctx.getTransferId());
                    capturedSlots.set(ctx.getRecipeSlots().getSlotViews(RecipeIngredientRole.INPUT));
                    ctx.completeRecipeTransfer(RecipeTransferResult.SUCCESS);
                });

        // Without server support, non-summary recipes return USER_ERROR and never reach delegate.
        var noServerGuard =
                new UnifiedDynamicJeiPlugin.PlayerCraftingTransferGuard<>(stubTransferHelper(false), delegate);
        assertSame(
                USER_ERROR,
                noServerGuard.transferRecipe(
                        new StubContext<>(10, deterministicMerge, nineSlotView(0, 1), null, false), false));
        assertEquals(0, contextCalls.get());

        var guard = new UnifiedDynamicJeiPlugin.PlayerCraftingTransferGuard<>(stubTransferHelper(true), delegate);

        // DynamicSummaryJeiRecipe is rejected before slot inspection.
        assertSame(
                INTERNAL_ERROR,
                guard.transferRecipe(new StubContext<>(30, summary, nineSlotView(), null, false), false));
        assertEquals(0, contextCalls.get());

        // Valid 2x2 slots ({0, 1, 3, 4} only) filter 9-slot view down to 4 slots and forward metadata.
        assertNull(guard.transferRecipe(
                new StubContext<>(31, deterministicMerge, nineSlotView(0, 4), completed, true), true));
        assertEquals(1, contextCalls.get());
        assertEquals(0, legacyCalls.get());
        assertEquals(31, capturedTransferId.get());
        assertEquals(RecipeTransferResult.SUCCESS, completed.get());
        assertEquals(4, capturedSlots.get().size());
        assertTrue(!capturedSlots.get().get(0).isEmpty());
        assertTrue(capturedSlots.get().get(1).isEmpty());
        assertTrue(capturedSlots.get().get(2).isEmpty());
        assertTrue(!capturedSlots.get().get(3).isEmpty());

        // Any slot outside the 2x2 grid (indices 2, 5, 6, 7, 8) fails with USER_ERROR.
        for (int outsideIndex : new int[] {2, 5, 6, 7, 8}) {
            assertSame(
                    USER_ERROR,
                    guard.transferRecipe(
                            new StubContext<>(
                                    40 + outsideIndex, deterministicMerge, nineSlotView(0, outsideIndex), null, false),
                            false),
                    "slot " + outsideIndex + " must be rejected by 2x2 player grid guard");
        }
        assertEquals(1, contextCalls.get());

        // Compact <=4 slot views pass through without truncation.
        IRecipeSlotsView compactTwoSlots = () -> List.of(new StubSlotView(1), new StubSlotView(1));
        assertNull(guard.transferRecipe(new StubContext<>(50, deterministicMerge, compactTwoSlots, null, false), true));
        assertEquals(2, contextCalls.get());
        assertEquals(2, capturedSlots.get().size());
    }

    @Test
    void oneXSplitSummaryKeepsRealSlotsEmptyAndCyclesAllFifteenWireSizesAtCenterSlot() {
        CraftingDisplaySpec spec = splitSummarySpec();
        var summary = new DynamicSummaryJeiRecipe(spec);

        var recordedInputs = new AtomicReference<List<List<ItemStack>>>(List.of());
        var recordedOutputs = new AtomicReference<List<ItemStack>>(List.of());
        var shapelessSet = new AtomicInteger();

        IRecipeLayoutBuilder builder = (IRecipeLayoutBuilder) Proxy.newProxyInstance(
                IRecipeLayoutBuilder.class.getClassLoader(),
                new Class<?>[] {IRecipeLayoutBuilder.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "setShapeless" -> {
                        shapelessSet.incrementAndGet();
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        ICraftingGridHelper grid = (ICraftingGridHelper) Proxy.newProxyInstance(
                ICraftingGridHelper.class.getClassLoader(),
                new Class<?>[] {ICraftingGridHelper.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "createAndSetInputs" -> {
                        @SuppressWarnings("unchecked")
                        var inputs = (List<List<ItemStack>>) args[1];
                        recordedInputs.set(inputs);
                        yield List.of();
                    }
                    case "createAndSetOutputs" -> {
                        @SuppressWarnings("unchecked")
                        var outputs = (List<ItemStack>) args[1];
                        recordedOutputs.set(outputs);
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        IFocusGroup emptyFocus = (IFocusGroup) Proxy.newProxyInstance(
                IFocusGroup.class.getClassLoader(),
                new Class<?>[] {IFocusGroup.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getItemStackFocuses" -> Stream.empty();
                    default -> throw new UnsupportedOperationException(method.getName());
                });

        UnifiedCraftingJeiExtension.layout(summary, builder, grid, emptyFocus);
        assertEquals(1, shapelessSet.get());
        assertEquals(1, recordedInputs.get().size());
        assertTrue(recordedInputs.get().get(0).isEmpty());
        assertTrue(recordedOutputs.get().isEmpty());

        var inputSlots = new ArrayList<SlotOverrideRecorder>(9);
        var drawables = new ArrayList<IRecipeSlotDrawable>(10);
        for (int i = 0; i < 9; i++) {
            var recorder = new SlotOverrideRecorder(RecipeIngredientRole.INPUT);
            inputSlots.add(recorder);
            drawables.add(recorder.proxy());
        }
        var outputRecorder = new SlotOverrideRecorder(RecipeIngredientRole.OUTPUT);
        drawables.add(outputRecorder.proxy());

        Item[] sizeItems = splitSizeItems();
        int seed = spec.id().hashCode();
        long baseStep = Math.floorMod(-Integer.toUnsignedLong(seed), 15L);
        for (int step = 0; step < 16; step++) {
            UnifiedCraftingJeiExtension.applyDisplayOverrides(spec, drawables, baseStep + step);
            int expectedSize = 2 + (step % 15);
            Item expectedInput = sizeItems[expectedSize - 2];

            assertEquals(expectedInput, inputSlots.get(4).overrideStack.getItem());
            assertEquals(1, inputSlots.get(4).overrideStack.getCount());
            for (int i = 0; i < 9; i++) {
                if (i != 4) {
                    assertTrue(inputSlots.get(i).overrideStack.isEmpty(), "non-center slot " + i + " must stay empty");
                }
            }
            assertEquals(Items.COPPER_INGOT, outputRecorder.overrideStack.getItem());
            assertEquals(expectedSize, outputRecorder.overrideStack.getCount());
        }
    }

    private static Item[] splitSizeItems() {
        return new Item[] {
            Items.IRON_INGOT,
            Items.GOLD_INGOT,
            Items.DIAMOND,
            Items.EMERALD,
            Items.LAPIS_LAZULI,
            Items.REDSTONE,
            Items.COAL,
            Items.CHARCOAL,
            Items.QUARTZ,
            Items.AMETHYST_SHARD,
            Items.NETHERITE_INGOT,
            Items.FLINT,
            Items.CLAY_BALL,
            Items.BRICK,
            Items.NETHER_BRICK
        };
    }

    private static CraftingDisplaySpec splitSummarySpec() {
        Item[] items = splitSizeItems();
        var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>(15);
        var largerStacks = new ArrayList<ItemStack>(15);
        for (int i = 0; i < 15; i++) {
            int size = i + 2;
            var in = new ItemStack(items[i]);
            largerStacks.add(in);
            frames.add(new CycleSpec.CorrelatedFrames.Frame(List.of(in), new ItemStack(Items.COPPER_INGOT, size)));
        }
        return new CraftingDisplaySpec(
                Mc.gregtechId("/wire_split_r/test"),
                "wire_size",
                GridShape.shapeless(1),
                List.of(new SlotSpec.Cycled(0, largerStacks, false)),
                frames.get(0).output(),
                List.of(new ItemStack(Items.COPPER_INGOT)),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                new CycleSpec.CorrelatedFrames(frames),
                null);
    }

    private static IRecipeSlotsView nineSlotView(int... populatedIndices) {
        var populated = new HashSet<Integer>();
        for (int idx : populatedIndices) populated.add(idx);
        var slots = new ArrayList<IRecipeSlotView>(9);
        for (int i = 0; i < 9; i++) {
            slots.add(new StubSlotView(populated.contains(i) ? 1 : 0));
        }
        return () -> slots;
    }

    private static IRecipeTransferHandlerHelper stubTransferHelper(boolean serverSupport) {
        return (IRecipeTransferHandlerHelper) Proxy.newProxyInstance(
                IRecipeTransferHandlerHelper.class.getClassLoader(),
                new Class<?>[] {IRecipeTransferHandlerHelper.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "createInternalError" -> INTERNAL_ERROR;
                    case "createUserErrorWithTooltip", "createUserErrorForMissingSlots" -> USER_ERROR;
                    case "createRecipeSlotsView" -> {
                        @SuppressWarnings("unchecked")
                        var views = (List<IRecipeSlotView>) args[0];
                        yield (IRecipeSlotsView) () -> views;
                    }
                    case "recipeTransferHasServerSupport" -> serverSupport;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static final class SlotOverrideRecorder {
        private final RecipeIngredientRole role;
        ItemStack overrideStack = ItemStack.EMPTY;

        SlotOverrideRecorder(RecipeIngredientRole role) {
            this.role = role;
        }

        IRecipeSlotDrawable proxy() {
            return (IRecipeSlotDrawable) Proxy.newProxyInstance(
                    IRecipeSlotDrawable.class.getClassLoader(),
                    new Class<?>[] {IRecipeSlotDrawable.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getRole" -> role;
                        case "clearDisplayOverrides" -> {
                            overrideStack = ItemStack.EMPTY;
                            yield null;
                        }
                        case "createDisplayOverrides" ->
                            (IIngredientConsumer) Proxy.newProxyInstance(
                                    IIngredientConsumer.class.getClassLoader(),
                                    new Class<?>[] {IIngredientConsumer.class},
                                    (cProxy, cMethod, cArgs) -> switch (cMethod.getName()) {
                                        case "addItemStack" -> {
                                            overrideStack = ((ItemStack) cArgs[0]).copy();
                                            yield cProxy;
                                        }
                                        case "addItemStacks" -> {
                                            @SuppressWarnings("unchecked")
                                            var list = (List<ItemStack>) cArgs[0];
                                            overrideStack = list.isEmpty()
                                                    ? ItemStack.EMPTY
                                                    : list.get(0).copy();
                                            yield cProxy;
                                        }
                                        default -> throw new UnsupportedOperationException(cMethod.getName());
                                    });
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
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

    private static final class StubContext<R, C extends AbstractContainerMenu> implements IRecipeTransferContext<R, C> {
        private final int transferId;
        private final R recipe;
        private final IRecipeSlotsView slots;
        private final AtomicReference<RecipeTransferResult> completed;
        private final boolean maxTransfer;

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

    private static final class StubSlotView implements IRecipeSlotView {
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
