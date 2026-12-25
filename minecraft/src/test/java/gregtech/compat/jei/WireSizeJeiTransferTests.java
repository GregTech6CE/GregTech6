package gregtech.compat.jei;

import gregtech.content.recipe.WireMergeCraftingRecipe;
import gregtech.content.recipe.WireSizeRules;
import gregtech.content.recipe.WireSplitCraftingRecipe;
import gregtech.engine.inventory.menu.AdvancedCraftingMenu;
import gregtech.bridge.platform.LoaderHooks;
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
import mezz.jei.api.recipe.IFocus;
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
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** GameTests for {@link WireSizeJeiPlugin.WireTransferGuard} using real loaded crafting recipes. */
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
        Object plainRecipe = manager.byKey(ResourceLocation.fromNamespaceAndPath("gt6ce", "hand_material/craft/plate_tiny/copper"))
                .orElse(null);
        Object realMerge = manager.byKey(WireSizeRules.MERGE_RECIPE_ID).orElse(null);
        Object realSplit = manager.byKey(WireSizeRules.SPLIT_RECIPE_ID).orElse(null);

        helper.assertTrue(plainRecipe != null, "gt6ce:hand_material/craft/plate_tiny/copper recipe is loaded");
        helper.assertTrue(realMerge != null, "gt6ce:wires/merge recipe is loaded");
        helper.assertTrue(realSplit != null, "gt6ce:wires/split recipe is loaded");
        helper.assertFalse(
                WireSizeJeiPlugin.isDynamicWireRecipe(plainRecipe),
                "plate_tiny/copper is not recognized as dynamic wire");
        helper.assertTrue(
                WireSizeJeiPlugin.isDynamicWireRecipe(realMerge),
                "gt6ce:wires/merge is recognized as dynamic wire (" + realMerge.getClass().getSimpleName() + ")");
        helper.assertTrue(
                WireSizeJeiPlugin.isDynamicWireRecipe(realSplit),
                "gt6ce:wires/split is recognized as dynamic wire (" + realSplit.getClass().getSimpleName() + ")");
//? if >=1.21.1 {
        /*helper.assertTrue(
                realMerge instanceof RecipeHolder<?> h1 && h1.value() instanceof WireMergeCraftingRecipe,
                "1.21.1 merge recipe holder wraps WireMergeCraftingRecipe");
        helper.assertTrue(
                realSplit instanceof RecipeHolder<?> h2 && h2.value() instanceof WireSplitCraftingRecipe,
                "1.21.1 split recipe holder wraps WireSplitCraftingRecipe");
*///?} else {
        helper.assertTrue(
                realMerge instanceof WireMergeCraftingRecipe, "1.20.1 merge recipe is WireMergeCraftingRecipe");
        helper.assertTrue(
                realSplit instanceof WireSplitCraftingRecipe, "1.20.1 split recipe is WireSplitCraftingRecipe");
//?}

        var helperStub = new StubHelper(true);
        var contextCalls = new AtomicInteger();
        var legacyCalls = new AtomicInteger();
        var completed = new AtomicReference<RecipeTransferResult>();

        var delegate = new RecordingHandler<AdvancedCraftingMenu, Object>(
                AdvancedCraftingMenu.class,
                contextCalls,
                legacyCalls,
                ctx -> ctx.completeRecipeTransfer(RecipeTransferResult.SUCCESS));
        var guard = new WireSizeJeiPlugin.WireTransferGuard<>(helperStub, delegate);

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

        // 2) Multi-partition merge / empty bookmark (all real slots empty) -> blocked.
        IRecipeSlotsView emptyGrid = () -> List.of(new StubSlotView(0), new StubSlotView(0), new StubSlotView(0));
        helper.assertFalse(
                WireSizeJeiPlugin.hasDeterministicSingleCandidateInputs(emptyGrid),
                "empty wire view is not deterministic");
        helper.assertTrue(
                guard.transferRecipe(new StubContext<>(1, realMerge, emptyGrid, null), false) == INTERNAL_ERROR,
                "empty dynamic merge view is blocked");

        // 3) 1x split R page (15 candidates 2x..16x) -> blocked.
        IRecipeSlotsView rollingSplitGrid = () -> List.of(new StubSlotView(15));
        helper.assertFalse(
                WireSizeJeiPlugin.hasDeterministicSingleCandidateInputs(rollingSplitGrid),
                "15-candidate split view is not deterministic");
        helper.assertTrue(
                guard.transferRecipe(new StubContext<>(2, realSplit, rollingSplitGrid, null), false) == INTERNAL_ERROR,
                "15-candidate dynamic split view is blocked");

        // 4) Deterministic 2x = 1x + 1x merge and >1x split -> forwarded via context.
        IRecipeSlotsView deterministicMerge = () -> List.of(new StubSlotView(1), new StubSlotView(1));
        helper.assertTrue(
                WireSizeJeiPlugin.hasDeterministicSingleCandidateInputs(deterministicMerge),
                "deterministic merge view is transferable");
        helper.assertTrue(
                guard.transferRecipe(new StubContext<>(3, realMerge, deterministicMerge, null), true) == null,
                "deterministic merge forwards via context");

        IRecipeSlotsView deterministicSplit = () -> List.of(new StubSlotView(1));
        helper.assertTrue(
                WireSizeJeiPlugin.hasDeterministicSingleCandidateInputs(deterministicSplit),
                "deterministic split view is transferable");
        helper.assertTrue(
                guard.transferRecipe(new StubContext<>(4, realSplit, deterministicSplit, null), true) == null,
                "deterministic split forwards via context");

        helper.assertTrue(
                contextCalls.get() == 3 && legacyCalls.get() == 0,
                "expected 3 context transfers and 0 legacy calls, got " + contextCalls.get() + " / " + legacyCalls.get());

        // 5) 1x split R page leaves all 9 real input slots empty (no multi-size candidate bag
        //    exposed to vanilla JEI transfer handlers) and cycles paired 2x..16x display overrides.
        Item copper1x = WireSizeRules.wireItem("copper", 1);
        Item copper8x = WireSizeRules.wireItem("copper", 8);
        helper.assertTrue(copper1x != null && copper8x != null, "copper 1x and 8x wires exist");

        var splitOneXRecorder = new SplitGridRecorder();
        IFocusGroup oneXOutputFocus = focusGroup(RecipeIngredientRole.OUTPUT, new ItemStack(copper1x));
        WireSizeJeiPlugin.layoutSplit(splitOneXRecorder.builder(), splitOneXRecorder.grid(), oneXOutputFocus);
        helper.assertTrue(
                splitOneXRecorder.inputs.size() == 9
                        && splitOneXRecorder.inputs.stream().allMatch(List::isEmpty),
                "1x split R page must keep all 9 real input slots empty, got " + splitOneXRecorder.inputs);
        helper.assertTrue(
                splitOneXRecorder.outputs.size() == 1
                        && splitOneXRecorder.outputs.get(0).is(copper1x)
                        && splitOneXRecorder.outputs.get(0).getCount() == 2,
                "1x split R initial output expected 2x wire_01_copper, got " + splitOneXRecorder.outputs);

        // Simulate JEI's real RecipeLayout#updateDisplayedIngredients lifecycle: every cycle clears
        // all slot displayOverrides BEFORE invoking onDisplayedIngredientsUpdate -> updateSplit.
        var inputSlot = new StubSlotDrawable(RecipeIngredientRole.INPUT);
        var outputSlot = new StubSlotDrawable(RecipeIngredientRole.OUTPUT);
        List<IRecipeSlotDrawable> drawables = List.of(inputSlot, outputSlot);
        for (int step = 0; step < 16; step++) {
            if (step > 0) {
                inputSlot.clearDisplayOverrides();
                outputSlot.clearDisplayOverrides();
            }
            WireSizeJeiPlugin.updateSplit(drawables, oneXOutputFocus);
            int expectedSize = 2 + (step % 15);
            Item expectedWire = WireSizeRules.wireItem("copper", expectedSize);
            helper.assertTrue(expectedWire != null, "wire item exists for copper " + expectedSize + "x");
            helper.assertTrue(
                    inputSlot.overrideStack.is(expectedWire) && inputSlot.overrideStack.getCount() == 1,
                    "1x split R step " + step + " input override expected " + expectedSize + "x copper, got "
                            + inputSlot.overrideStack);
            helper.assertTrue(
                    outputSlot.overrideStack.is(copper1x) && outputSlot.overrideStack.getCount() == expectedSize,
                    "1x split R step " + step + " output override expected " + expectedSize + "x 1x copper, got "
                            + outputSlot.overrideStack);
        }

        // 6) Specific >1x split U page keeps its deterministic single-candidate real input slot.
        var splitEightXRecorder = new SplitGridRecorder();
        IFocusGroup eightXInputFocus = focusGroup(RecipeIngredientRole.INPUT, new ItemStack(copper8x));
        WireSizeJeiPlugin.layoutSplit(splitEightXRecorder.builder(), splitEightXRecorder.grid(), eightXInputFocus);
        helper.assertTrue(
                splitEightXRecorder.inputs.size() == 1
                        && splitEightXRecorder.inputs.get(0).size() == 1
                        && splitEightXRecorder.inputs.get(0).get(0).is(copper8x),
                "8x split U page must keep single deterministic real input, got " + splitEightXRecorder.inputs);
        helper.assertTrue(
                splitEightXRecorder.outputs.size() == 1
                        && splitEightXRecorder.outputs.get(0).is(copper1x)
                        && splitEightXRecorder.outputs.get(0).getCount() == 8,
                "8x split U page output expected 8x wire_01_copper, got " + splitEightXRecorder.outputs);

        helper.succeed();
        }

        @SuppressWarnings("unchecked")
        private static IFocusGroup focusGroup(RecipeIngredientRole role, ItemStack stack) {
            ITypedIngredient<ItemStack> typed = (ITypedIngredient<ItemStack>) Proxy.newProxyInstance(
                    ITypedIngredient.class.getClassLoader(),
                    new Class<?>[] {ITypedIngredient.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getIngredient" -> stack;
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            IFocus<ItemStack> focus = (IFocus<ItemStack>) Proxy.newProxyInstance(
                    IFocus.class.getClassLoader(),
                    new Class<?>[] {IFocus.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getTypedValue" -> typed;
                        case "getRole" -> role;
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            return (IFocusGroup) Proxy.newProxyInstance(
                    IFocusGroup.class.getClassLoader(),
                    new Class<?>[] {IFocusGroup.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getItemStackFocuses" -> args != null && args.length == 1 && args[0] == role
                                ? Stream.of(focus)
                                : Stream.empty();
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
