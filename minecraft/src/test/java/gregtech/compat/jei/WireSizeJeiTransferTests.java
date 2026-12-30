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
 * GameTests for {@link UnifiedDynamicJeiPlugin.DynamicCraftingTransferGuard} and unified
 * {@link WireSizeRecipeFamily} JEI materialization / lockstep display-override cycling.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class WireSizeJeiTransferTests {
    private static final String BATCH = "wire_jei_transfer";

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
            helper.assertTrue(
                    copper1x != null && copper2x != null && copper4x != null && copper8x != null,
                    "copper 1x/2x/4x/8x wires exist");

            // 1x R -> DynamicSummaryJeiRecipe (DISPLAY_ONLY lockstep 2x..16x split).
            var oneXOut = UnifiedDynamicJeiPlugin.lookup(
                    registry, FocusQuery.outputItem(new ItemStack(copper1x)), manager);
            helper.assertTrue(
                    oneXOut.size() == 1 && oneXOut.get(0).recipe() instanceof DynamicSummaryJeiRecipe,
                    "1x wire R materializes as DynamicSummaryJeiRecipe");
            var splitSummary = (DynamicSummaryJeiRecipe) oneXOut.get(0).recipe();

            // 4x R -> DynamicSummaryJeiRecipe (multi-partition merge summary).
            var fourXOut = UnifiedDynamicJeiPlugin.lookup(
                    registry, FocusQuery.outputItem(new ItemStack(copper4x)), manager);
            helper.assertTrue(
                    fourXOut.size() == 1 && fourXOut.get(0).recipe() instanceof DynamicSummaryJeiRecipe,
                    "4x wire R materializes as DynamicSummaryJeiRecipe");
            var mergeSummary = (DynamicSummaryJeiRecipe) fourXOut.get(0).recipe();

            // 2x R -> deterministic ShapelessRecipe (1x + 1x -> 2x).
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

            // 8x U -> deterministic ShapelessRecipe (8x -> 8 x 1x) + DynamicSummaryJeiRecipe merge summary.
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

            var helperStub = new StubHelper(true);
            var contextCalls = new AtomicInteger();
            var legacyCalls = new AtomicInteger();
            var completed = new AtomicReference<RecipeTransferResult>();

            var delegate = new RecordingHandler<AdvancedCraftingMenu, Object>(
                    AdvancedCraftingMenu.class,
                    contextCalls,
                    legacyCalls,
                    ctx -> ctx.completeRecipeTransfer(RecipeTransferResult.SUCCESS));
            var guard = new UnifiedDynamicJeiPlugin.DynamicCraftingTransferGuard<>(helperStub, delegate);

            // 1) Plain recipe keeps JEI's IRecipeTransferContext contract & completion callback.
            IRecipeSlotsView plainSlots = () -> List.of(new StubSlotView(1));
            var plainCtx = new StubContext<Object, AdvancedCraftingMenu>(42, plainRecipe, plainSlots, completed);
            helper.assertTrue(guard.transferRecipe(plainCtx, true) == null, "plain recipe transfers cleanly");
            helper.assertTrue(
                    contextCalls.get() == 1 && legacyCalls.get() == 0,
                    "plain recipe forwards via IRecipeTransferContext overload");
            helper.assertTrue(
                    completed.get() == RecipeTransferResult.SUCCESS,
                    "afterRecipeTransfer completion reaches original context");

            // 2) DynamicSummaryJeiRecipe views (multi-partition merge & multi-size 1x split) -> blocked.
            IRecipeSlotsView emptyGrid = () -> List.of(new StubSlotView(0), new StubSlotView(0), new StubSlotView(0));
            helper.assertTrue(
                    guard.transferRecipe(new StubContext<>(1, mergeSummary, emptyGrid, null), false) == INTERNAL_ERROR,
                    "multi-partition merge summary is blocked");
            helper.assertTrue(
                    guard.transferRecipe(new StubContext<>(2, splitSummary, emptyGrid, null), false) == INTERNAL_ERROR,
                    "1x split summary is blocked");
            // Also verify RecipeHolder wrapping on 1.21.1.
            Object wrappedSummary = wrapForJei(splitSummary.specId(), splitSummary);
            helper.assertTrue(
                    guard.transferRecipe(new StubContext<>(20, wrappedSummary, emptyGrid, null), false)
                            == INTERNAL_ERROR,
                    "wrapped DynamicSummaryJeiRecipe is blocked");

            // 3) Deterministic 2x = 1x + 1x merge and 8x -> 8 x 1x split -> forwarded via context.
            IRecipeSlotsView detMergeSlots = () -> List.of(new StubSlotView(1), new StubSlotView(1));
            helper.assertTrue(
                    guard.transferRecipe(
                                    new StubContext<>(
                                            3, wrapForJei(twoXOut.get(0).id(), deterministicMerge), detMergeSlots, null),
                                    true)
                            == null,
                    "deterministic 2x merge forwards via context");

            IRecipeSlotsView detSplitSlots = () -> List.of(new StubSlotView(1));
            helper.assertTrue(
                    guard.transferRecipe(
                                    new StubContext<>(
                                            4,
                                            wrapForJei(eightXUses.get(0).id(), deterministicSplit),
                                            detSplitSlots,
                                            null),
                                    true)
                            == null,
                    "deterministic 8x split forwards via context");

            helper.assertTrue(
                    contextCalls.get() == 3 && legacyCalls.get() == 0,
                    "expected 3 context transfers and 0 legacy calls, got " + contextCalls.get() + " / "
                            + legacyCalls.get());

            // 3b) Player 2x2 InventoryMenu guard blocks DynamicSummaryJeiRecipe, forwards valid 2x2, rejects 3x3.
            var playerContextCalls = new AtomicInteger();
            var playerLegacyCalls = new AtomicInteger();
            var playerFilteredCount = new AtomicInteger();
            var playerDelegate = new RecordingHandler<InventoryMenu, Object>(
                    InventoryMenu.class,
                    playerContextCalls,
                    playerLegacyCalls,
                    ctx -> playerFilteredCount.set(
                            ctx.getRecipeSlots().getSlotViews(RecipeIngredientRole.INPUT).size()));
            var playerGuard = new UnifiedDynamicJeiPlugin.PlayerCraftingTransferGuard<>(helperStub, playerDelegate);
            IRecipeSlotsView emptyNine = () -> List.of(
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0));
            helper.assertTrue(
                    playerGuard.transferRecipe(new StubContext<>(30, wrappedSummary, emptyNine, null), false)
                            == INTERNAL_ERROR,
                    "player 2x2 guard blocks wrapped DynamicSummaryJeiRecipe");
            IRecipeSlotsView validTwoByTwo = () -> List.of(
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
                                    new StubContext<>(
                                            31, wrapForJei(twoXOut.get(0).id(), deterministicMerge), validTwoByTwo, null),
                                    true)
                            == null,
                    "player 2x2 guard forwards deterministic 2x2 merge");
            helper.assertTrue(
                    playerContextCalls.get() == 1 && playerFilteredCount.get() == 4,
                    "player 2x2 guard filters 9-slot view down to 4 player grid slots");
            IRecipeSlotsView threeByThree = () -> List.of(
                    new StubSlotView(1),
                    new StubSlotView(0),
                    new StubSlotView(1),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0),
                    new StubSlotView(0));
            helper.assertTrue(
                    playerGuard.transferRecipe(new StubContext<>(32, plainRecipe, threeByThree, null), false)
                            == USER_ERROR,
                    "player 2x2 guard rejects recipes using slots outside 2x2");

            // 4) 1x split R summary leaves real input slots empty and cycles paired 2x..16x display overrides.
            var splitRecorder = new SplitGridRecorder();
            IFocusGroup emptyFocus = emptyFocusGroup();
            UnifiedCraftingJeiExtension.layout(splitSummary, splitRecorder.builder(), splitRecorder.grid(), emptyFocus);
            helper.assertTrue(
                    splitRecorder.inputs.size() == 1 && splitRecorder.inputs.get(0).isEmpty(),
                    "1x split R summary must keep real input slot empty, got " + splitRecorder.inputs);
            helper.assertTrue(
                    splitRecorder.outputs.isEmpty(),
                    "1x split R summary keeps real output empty for synchronized display overrides");

            var inputSlots = new ArrayList<StubSlotDrawable>(9);
            var drawables = new ArrayList<IRecipeSlotDrawable>(10);
            for (int i = 0; i < 9; i++) {
                var slot = new StubSlotDrawable(RecipeIngredientRole.INPUT);
                inputSlots.add(slot);
                drawables.add(slot);
            }
            var centerInputSlot = inputSlots.get(4);
            var outputSlot = new StubSlotDrawable(RecipeIngredientRole.OUTPUT);
            drawables.add(outputSlot);
            int seed = splitSummary.specId().hashCode();
            long baseStep = Math.floorMod(-Integer.toUnsignedLong(seed), 15L);
            for (int step = 0; step < 16; step++) {
                UnifiedCraftingJeiExtension.applyDisplayOverrides(splitSummary.spec(), drawables, baseStep + step);
                int expectedSize = 2 + (step % 15);
                Item expectedWire = WireSizeRules.wireItem("copper", expectedSize);
                helper.assertTrue(expectedWire != null, "wire item exists for copper " + expectedSize + "x");
                helper.assertTrue(
                        centerInputSlot.overrideStack.is(expectedWire) && centerInputSlot.overrideStack.getCount() == 1,
                        "1x split R step " + step + " center input override expected " + expectedSize
                                + "x copper, got " + centerInputSlot.overrideStack);
                for (int i = 0; i < 9; i++) {
                    if (i != 4) {
                        helper.assertTrue(
                                inputSlots.get(i).overrideStack.isEmpty(),
                                "1x split R step " + step + " non-center slot " + i + " must remain empty");
                    }
                }
                helper.assertTrue(
                        outputSlot.overrideStack.is(copper1x) && outputSlot.overrideStack.getCount() == expectedSize,
                        "1x split R step " + step + " output override expected " + expectedSize + "x 1x copper, got "
                                + outputSlot.overrideStack);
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

        private static IFocusGroup emptyFocusGroup() {
            return (IFocusGroup) Proxy.newProxyInstance(
                    IFocusGroup.class.getClassLoader(),
                    new Class<?>[] {IFocusGroup.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getItemStackFocuses" -> Stream.empty();
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }

        private static final class SplitGridRecorder {
            List<List<ItemStack>> inputs = List.of();
            List<ItemStack> outputs = List.of();

            IRecipeLayoutBuilder builder() {
                return (IRecipeLayoutBuilder) Proxy.newProxyInstance(
                        IRecipeLayoutBuilder.class.getClassLoader(),
                        new Class<?>[] {IRecipeLayoutBuilder.class},
                        (proxy, method, args) -> switch (method.getName()) {
                            case "setShapeless" -> null;
                            default -> throw new UnsupportedOperationException(method.getName());
                        });
            }

            @SuppressWarnings("unchecked")
            ICraftingGridHelper grid() {
                return (ICraftingGridHelper) Proxy.newProxyInstance(
                        ICraftingGridHelper.class.getClassLoader(),
                        new Class<?>[] {ICraftingGridHelper.class},
                        (proxy, method, args) -> switch (method.getName()) {
                            case "createAndSetInputs" -> {
                                inputs = (List<List<ItemStack>>) args[1];
                                yield List.of();
                            }
                            case "createAndSetOutputs" -> {
                                outputs = (List<ItemStack>) args[1];
                                yield null;
                            }
                            default -> throw new UnsupportedOperationException(method.getName());
                        });
            }
        }

        private static final class StubSlotDrawable extends StubSlotView implements IRecipeSlotDrawable {
            private final RecipeIngredientRole role;
            ItemStack overrideStack = ItemStack.EMPTY;
            List<ItemStack> overrideStacks = List.of();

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
                                overrideStacks = List.of(overrideStack);
                                yield proxy;
                            }
                            case "addItemStacks" -> {
                                @SuppressWarnings("unchecked")
                                List<ItemStack> stacks = (List<ItemStack>) args[0];
                                overrideStacks = stacks.stream().map(ItemStack::copy).toList();
                                overrideStack = overrideStacks.isEmpty() ? ItemStack.EMPTY : overrideStacks.get(0);
                                yield proxy;
                            }
                            default -> throw new UnsupportedOperationException(method.getName());
                        });
            }

            @Override
            public void clearDisplayOverrides() {
                overrideStack = ItemStack.EMPTY;
                overrideStacks = List.of();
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
        private final boolean serverSupport;

        StubHelper(boolean serverSupport) {
            this.serverSupport = serverSupport;
        }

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
            return serverSupport;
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
