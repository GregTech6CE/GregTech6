package gregtech.compat.jei;

import gregtech.content.recipe.WireMergeCraftingRecipe;
import gregtech.content.recipe.WireRecipePatterns;
import gregtech.content.recipe.WireSizeRules;
import gregtech.content.recipe.WireSplitCraftingRecipe;
import gregtech.engine.energy.WireSpec;
import gregtech.platform.LoaderHooks;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
*///?}

/**
 * JEI dynamic lookup and layout for {@link WireMergeCraftingRecipe} and
 * {@link WireSplitCraftingRecipe} in the vanilla crafting category.
 *
 * <p>Deterministic layouts (unique merge partitions such as {@code 2x = 1x + 1x}, and {@code >1x}
 * splits) populate real slot ingredients so JEI crafting transfer works natively. Multi-partition
 * dynamic layouts use {@code onDisplayedIngredientsUpdate} + {@code createDisplayOverrides()} so
 * each slot renders one stack (or stays blank) per cycle without candidate badges on empty cells or
 * duplicate stacks in slot hover tooltips.</p>
 */
final class WireSizeJeiPlugin {
    private static final ResourceLocation MERGE_ID = WireSizeRules.MERGE_RECIPE_ID;
    private static final ResourceLocation SPLIT_ID = WireSizeRules.SPLIT_RECIPE_ID;

    private enum MergeViewKind {
        FIXED_TARGET,
        FIXED_BASE
    }

    private record MergeView(MergeViewKind kind, String family, int size, List<int[]> partitions) {}

    private WireSizeJeiPlugin() {}

    static void registerPlugin(IAdvancedRegistration registration) {
        registration.addTypedRecipeManagerPlugin(RecipeTypes.CRAFTING, new Lookup());
    }

    /**
     * Registers crafting transfer handlers that keep deterministic wire pages ({@code 2x = 1x + 1x}
     * and {@code >1x} splits) transferable while disabling {@code +} on multi-partition rolling pages
     * and empty-focus bookmarks whose real input slots are intentionally empty.
     */
    static void registerTransferHandlers(IRecipeTransferRegistration registration) {
        var helper = registration.getTransferHelper();
        registration.addRecipeTransferHandler(
                new WireTransferGuard<>(
                        helper, helper.createUnregisteredRecipeTransferHandler(new AdvancedCraftingTransferInfo())),
                RecipeTypes.CRAFTING);
        if (LoaderHooks.isModLoaded("emi")) return;
        var craftingInfo = helper.createBasicRecipeTransferInfo(
                CraftingMenu.class, MenuType.CRAFTING, RecipeTypes.CRAFTING, 1, 9, 10, 36);
        registration.addRecipeTransferHandler(
                new WireTransferGuard<>(helper, helper.createUnregisteredRecipeTransferHandler(craftingInfo)),
                RecipeTypes.CRAFTING);
        var playerInfo = helper.createBasicRecipeTransferInfo(
                InventoryMenu.class, null, RecipeTypes.CRAFTING, 1, 4, 9, 36);
        registration.addRecipeTransferHandler(
                new WireTransferGuard<>(
                        helper,
                        new PlayerGridTransferAdapter<>(
                                helper, helper.createUnregisteredRecipeTransferHandler(playerInfo))),
                RecipeTypes.CRAFTING);
    }

    static void layoutMerge(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
        builder.setShapeless();
        MergeView view = resolveMergeView(focuses);
        if (view == null) {
            grid.createAndSetInputs(builder, Collections.nCopies(WireRecipePatterns.MAX_GRID_SLOTS, List.of()), 3, 3);
            grid.createAndSetOutputs(builder, List.of());
            return;
        }
        if (view.kind() == MergeViewKind.FIXED_TARGET) {
            Item resultItem = WireSizeRules.wireItem(view.family(), view.size());
            if (view.partitions().size() == 1) {
                grid.createAndSetInputs(builder, deterministicInputs(view.family(), view.partitions().get(0)), 0, 0);
            } else {
                grid.createAndSetInputs(
                        builder, Collections.nCopies(WireRecipePatterns.MAX_GRID_SLOTS, List.of()), 3, 3);
            }
            grid.createAndSetOutputs(builder, resultItem == null ? List.of() : List.of(new ItemStack(resultItem)));
            return;
        }
        grid.createAndSetInputs(builder, Collections.nCopies(WireRecipePatterns.MAX_GRID_SLOTS, List.of()), 3, 3);
        Item baseItem = WireSizeRules.wireItem(view.family(), view.size());
        if (baseItem != null) {
            builder.addInvisibleIngredients(RecipeIngredientRole.INPUT).addItemStack(new ItemStack(baseItem));
        }
        grid.createAndSetOutputs(builder, List.of());
    }

    static void updateMerge(List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
        MergeView view = resolveMergeView(focuses);
        if (view == null) return;
        if (view.kind() == MergeViewKind.FIXED_TARGET && view.partitions().size() <= 1) return;

        var inputSlots = slotsWithRole(recipeSlots, RecipeIngredientRole.INPUT);
        var outputSlot = firstSlotWithRole(recipeSlots, RecipeIngredientRole.OUTPUT);
        if (inputSlots.size() < WireRecipePatterns.MAX_GRID_SLOTS || outputSlot == null) return;

        if (view.kind() == MergeViewKind.FIXED_TARGET) {
            int[] parts = view.partitions()
                    .get(ThreadLocalRandom.current().nextInt(view.partitions().size()));
            applyMergeInputs(inputSlots, view.family(), parts);
            return;
        }
        var sample = WireRecipePatterns.sampleMergeUsing(
                view.size(), familySizes(view.family()).keySet(), ThreadLocalRandom.current());
        if (sample == null) return;
        Item outItem = WireSizeRules.wireItem(view.family(), sample.outputSize());
        if (outItem != null && applyMergeInputs(inputSlots, view.family(), sample.inputs())) {
            outputSlot.clearDisplayOverrides();
            outputSlot.createDisplayOverrides().addItemStack(new ItemStack(outItem));
        }
    }

    static void layoutSplit(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
        builder.setShapeless();
        var inputSpec = focusedBareWire(focuses, RecipeIngredientRole.INPUT);
        if (inputSpec != null && inputSpec.size() > WireRecipePatterns.MIN_SIZE) {
            Item big = WireSizeRules.wireItem(inputSpec.id(), inputSpec.size());
            Item oneX = WireSizeRules.wireItem(inputSpec.id(), WireRecipePatterns.MIN_SIZE);
            if (big != null && oneX != null) {
                grid.createAndSetInputs(builder, List.of(List.of(new ItemStack(big))), 0, 0);
                grid.createAndSetOutputs(builder, List.of(new ItemStack(oneX, inputSpec.size())));
            }
            return;
        }
        var outputSpec = focusedBareWire(focuses, RecipeIngredientRole.OUTPUT);
        if (outputSpec == null) {
            grid.createAndSetInputs(builder, Collections.nCopies(WireRecipePatterns.MAX_GRID_SLOTS, List.of()), 3, 3);
            grid.createAndSetOutputs(builder, List.of());
            return;
        }
        String family = outputSpec.id();
        Item oneX = WireSizeRules.wireItem(family, WireRecipePatterns.MIN_SIZE);
        if (oneX == null) return;

        var inputs = new ArrayList<ItemStack>();
        int initialCount = 0;
        for (int size = WireRecipePatterns.MIN_SIZE + 1; size <= WireRecipePatterns.MAX_SIZE; size++) {
            Item big = WireSizeRules.wireItem(family, size);
            if (big == null) continue;
            inputs.add(new ItemStack(big));
            if (initialCount == 0) initialCount = size;
        }
        if (inputs.isEmpty()) return;
        // 3x3 keeps the 15 distinct larger wire inputs in slot 0 while output count tracks it via displayOverrides.
        grid.createAndSetInputs(builder, List.of(inputs), 3, 3);
        grid.createAndSetOutputs(builder, List.of(new ItemStack(oneX, initialCount)));
    }

    static void updateSplit(List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
        var focusedInput = focusedBareWire(focuses, RecipeIngredientRole.INPUT);
        if (focusedInput != null && focusedInput.size() > WireRecipePatterns.MIN_SIZE) return;

        var inputSlot = firstSlotWithRole(recipeSlots, RecipeIngredientRole.INPUT);
        var outputSlot = firstSlotWithRole(recipeSlots, RecipeIngredientRole.OUTPUT);
        if (inputSlot == null || outputSlot == null) return;

        ItemStack displayed = inputSlot.getDisplayedItemStack().orElse(ItemStack.EMPTY);
        WireSpec spec = WireSizeRules.bareWireSpec(displayed);
        if (spec == null || spec.size() <= WireRecipePatterns.MIN_SIZE) return;
        Item oneX = WireSizeRules.wireItem(spec.id(), WireRecipePatterns.MIN_SIZE);
        if (oneX == null) return;

        outputSlot.clearDisplayOverrides();
        outputSlot.createDisplayOverrides().addItemStack(new ItemStack(oneX, spec.size()));
    }

    private static MergeView resolveMergeView(IFocusGroup focuses) {
        var outputSpec = focusedBareWire(focuses, RecipeIngredientRole.OUTPUT);
        if (outputSpec != null && outputSpec.size() > WireRecipePatterns.MIN_SIZE) {
            var partitions = WireRecipePatterns.mergePartitionsForTarget(
                    outputSpec.size(), familySizes(outputSpec.id()).keySet());
            return new MergeView(MergeViewKind.FIXED_TARGET, outputSpec.id(), outputSpec.size(), partitions);
        }
        var inputSpec = focusedBareWire(focuses, RecipeIngredientRole.INPUT);
        if (inputSpec != null && inputSpec.size() < WireRecipePatterns.MAX_SIZE) {
            return new MergeView(MergeViewKind.FIXED_BASE, inputSpec.id(), inputSpec.size(), List.of());
        }
        // Empty focus (e.g. JEI recipe bookmarks) cannot recover the material/size of a shared
        // dynamic recipe; avoid picking an arbitrary wire family for the player.
        return null;
    }

    private static List<List<ItemStack>> deterministicInputs(String family, int[] parts) {
        var slots = new ArrayList<List<ItemStack>>(parts.length);
        for (int part : parts) {
            Item wire = WireSizeRules.wireItem(family, part);
            slots.add(wire == null ? List.of() : List.of(new ItemStack(wire)));
        }
        return slots;
    }

    private static boolean applyMergeInputs(List<IRecipeSlotDrawable> inputSlots, String family, int[] parts) {
        Item[] items = new Item[parts.length];
        for (int i = 0; i < parts.length; i++) {
            Item wire = WireSizeRules.wireItem(family, parts[i]);
            if (wire == null) return false;
            items[i] = wire;
        }
        for (int slot = 0; slot < WireRecipePatterns.MAX_GRID_SLOTS; slot++) {
            var drawable = inputSlots.get(slot);
            drawable.clearDisplayOverrides();
            if (slot < items.length) {
                drawable.createDisplayOverrides().addItemStack(new ItemStack(items[slot]));
            }
        }
        return true;
    }

    private static List<IRecipeSlotDrawable> slotsWithRole(
            List<IRecipeSlotDrawable> recipeSlots, RecipeIngredientRole role) {
        var result = new ArrayList<IRecipeSlotDrawable>(WireRecipePatterns.MAX_GRID_SLOTS);
        for (var slot : recipeSlots) {
            if (slot.getRole() == role) result.add(slot);
        }
        return result;
    }

    private static IRecipeSlotDrawable firstSlotWithRole(
            List<IRecipeSlotDrawable> recipeSlots, RecipeIngredientRole role) {
        for (var slot : recipeSlots) {
            if (slot.getRole() == role) return slot;
        }
        return null;
    }

    private static WireSpec focusedBareWire(IFocusGroup focuses, RecipeIngredientRole role) {
        return focuses.getItemStackFocuses(role)
                .map(focus -> WireSizeRules.bareWireSpec(focus.getTypedValue().getIngredient()))
                .filter(spec -> spec != null)
                .findFirst()
                .orElse(null);
    }

    private static Map<Integer, Item> familySizes(String family) {
        Map<Integer, Item> sizes = WireSizeRules.bareWireFamilies().get(family);
        return sizes == null ? Map.of() : sizes;
    }

    private static boolean canSplitToOne(String family) {
        Map<Integer, Item> sizes = familySizes(family);
        if (!sizes.containsKey(WireRecipePatterns.MIN_SIZE)) return false;
        for (int size = WireRecipePatterns.MIN_SIZE + 1; size <= WireRecipePatterns.MAX_SIZE; size++) {
            if (sizes.containsKey(size)) return true;
        }
        return false;
    }

    private static boolean canMergeTo(String family, int target) {
        return WireRecipePatterns.hasMergePartitionForTarget(target, familySizes(family).keySet());
    }

    private static boolean canMergeUsing(String family, int base) {
        return WireRecipePatterns.hasMergeUsing(base, familySizes(family).keySet());
    }

    private static boolean canSplitFrom(String family, int size) {
        return size > WireRecipePatterns.MIN_SIZE && familySizes(family).containsKey(WireRecipePatterns.MIN_SIZE);
    }

    private static boolean isDynamicWireRecipe(Object recipe) {
//? if >=1.21.1 {
        /*Object unwrapped = recipe instanceof RecipeHolder<?> holder ? holder.value() : recipe;
        return unwrapped instanceof WireMergeCraftingRecipe || unwrapped instanceof WireSplitCraftingRecipe;
*///?} else {
        return recipe instanceof WireMergeCraftingRecipe || recipe instanceof WireSplitCraftingRecipe;
//?}
    }

    private static boolean hasAnyRealInput(IRecipeSlotsView recipeSlots) {
        for (IRecipeSlotView slot : recipeSlots.getSlotViews(RecipeIngredientRole.INPUT)) {
            if (!slot.isEmpty()) return true;
        }
        return false;
    }

    /** Hides/disables {@code +} on dynamic wire views that intentionally leave real input slots empty. */
    private static final class WireTransferGuard<C extends AbstractContainerMenu, R>
            implements IRecipeTransferHandler<C, R> {
        private final IRecipeTransferHandlerHelper helper;
        private final IRecipeTransferHandler<C, R> delegate;

        WireTransferGuard(IRecipeTransferHandlerHelper helper, IRecipeTransferHandler<C, R> delegate) {
            this.helper = helper;
            this.delegate = delegate;
        }

        @Override
        public Class<? extends C> getContainerClass() {
            return delegate.getContainerClass();
        }

        @Override
        public Optional<MenuType<C>> getMenuType() {
            return delegate.getMenuType();
        }

        @Override
        public RecipeType<R> getRecipeType() {
            return delegate.getRecipeType();
        }

        @Override
        public IRecipeTransferError transferRecipe(
                C container,
                R recipe,
                IRecipeSlotsView recipeSlots,
                Player player,
                boolean maxTransfer,
                boolean doTransfer) {
            if (isDynamicWireRecipe(recipe) && !hasAnyRealInput(recipeSlots)) {
                return helper.createInternalError();
            }
            return delegate.transferRecipe(container, recipe, recipeSlots, player, maxTransfer, doTransfer);
        }
    }

    /**
     * Mirrors JEI's {@code PlayerRecipeTransferHandler}: JEI's {@code CraftingGridHelper} places
     * 1..4-input shapeless recipes and 2x2 shaped recipes into indices {@code {0, 1, 3, 4}} of the
     * 3x3 display grid, so non-empty slots outside that set do not fit in {@link InventoryMenu}.
     */
    private static final class PlayerGridTransferAdapter<R> implements IRecipeTransferHandler<InventoryMenu, R> {
        private static final int[] PLAYER_GRID_SLOTS = {0, 1, 3, 4};

        private final IRecipeTransferHandlerHelper helper;
        private final IRecipeTransferHandler<InventoryMenu, R> delegate;

        PlayerGridTransferAdapter(
                IRecipeTransferHandlerHelper helper, IRecipeTransferHandler<InventoryMenu, R> delegate) {
            this.helper = helper;
            this.delegate = delegate;
        }

        @Override
        public Class<? extends InventoryMenu> getContainerClass() {
            return delegate.getContainerClass();
        }

        @Override
        public Optional<MenuType<InventoryMenu>> getMenuType() {
            return delegate.getMenuType();
        }

        @Override
        public RecipeType<R> getRecipeType() {
            return delegate.getRecipeType();
        }

        @Override
        public IRecipeTransferError transferRecipe(
                InventoryMenu container,
                R recipe,
                IRecipeSlotsView recipeSlots,
                Player player,
                boolean maxTransfer,
                boolean doTransfer) {
            if (!helper.recipeTransferHasServerSupport()) {
                return helper.createUserErrorWithTooltip(
                        Component.translatable("jei.tooltip.error.recipe.transfer.no.server"));
            }
            List<IRecipeSlotView> inputSlots = recipeSlots.getSlotViews(RecipeIngredientRole.INPUT);
            for (int i = 0; i < inputSlots.size(); i++) {
                if (i != 0 && i != 1 && i != 3 && i != 4 && !inputSlots.get(i).isEmpty()) {
                    return helper.createUserErrorWithTooltip(
                            Component.translatable("jei.tooltip.error.recipe.transfer.too.large.player.inventory"));
                }
            }
            var filtered = new ArrayList<IRecipeSlotView>(4);
            for (int index : PLAYER_GRID_SLOTS) {
                if (index < inputSlots.size()) filtered.add(inputSlots.get(index));
            }
            return delegate.transferRecipe(
                    container, recipe, helper.createRecipeSlotsView(filtered), player, maxTransfer, doTransfer);
        }
    }

    private abstract static class BaseLookup<R> implements ISimpleRecipeManagerPlugin<R> {
        protected abstract R resolve(ResourceLocation id, Class<? extends CraftingRecipe> type);

        @Override
        public boolean isHandledInput(ITypedIngredient<?> input) {
            WireSpec spec = specOf(input);
            return spec != null && (canMergeUsing(spec.id(), spec.size()) || canSplitFrom(spec.id(), spec.size()));
        }

        @Override
        public boolean isHandledOutput(ITypedIngredient<?> output) {
            WireSpec spec = specOf(output);
            if (spec == null) return false;
            return spec.size() == WireRecipePatterns.MIN_SIZE
                    ? canSplitToOne(spec.id())
                    : canMergeTo(spec.id(), spec.size());
        }

        @Override
        public List<R> getRecipesForInput(ITypedIngredient<?> input) {
            WireSpec spec = specOf(input);
            if (spec == null) return List.of();
            var result = new ArrayList<R>(2);
            if (canMergeUsing(spec.id(), spec.size())) {
                R merge = resolve(MERGE_ID, WireMergeCraftingRecipe.class);
                if (merge != null) result.add(merge);
            }
            if (canSplitFrom(spec.id(), spec.size())) {
                R split = resolve(SPLIT_ID, WireSplitCraftingRecipe.class);
                if (split != null) result.add(split);
            }
            return result;
        }

        @Override
        public List<R> getRecipesForOutput(ITypedIngredient<?> output) {
            WireSpec spec = specOf(output);
            if (spec == null) return List.of();
            if (spec.size() == WireRecipePatterns.MIN_SIZE) {
                if (!canSplitToOne(spec.id())) return List.of();
                R split = resolve(SPLIT_ID, WireSplitCraftingRecipe.class);
                return split == null ? List.of() : List.of(split);
            }
            if (!canMergeTo(spec.id(), spec.size())) return List.of();
            R merge = resolve(MERGE_ID, WireMergeCraftingRecipe.class);
            return merge == null ? List.of() : List.of(merge);
        }

        @Override
        public List<R> getAllRecipes() {
            return List.of();
        }

        private static WireSpec specOf(ITypedIngredient<?> ingredient) {
            return ingredient
                    .getIngredient(VanillaTypes.ITEM_STACK)
                    .map(WireSizeRules::bareWireSpec)
                    .orElse(null);
        }
    }

    private static final class Lookup
//? if >=1.21.1 {
            /*extends BaseLookup<RecipeHolder<CraftingRecipe>> {
        @SuppressWarnings("unchecked")
        @Override
        protected RecipeHolder<CraftingRecipe> resolve(ResourceLocation id, Class<? extends CraftingRecipe> type) {
            var level = Minecraft.getInstance().level;
            if (level == null) return null;
            var holder = level.getRecipeManager().byKey(id).orElse(null);
            if (holder == null || !type.isInstance(holder.value())) return null;
            return (RecipeHolder<CraftingRecipe>) holder;
        }
*///?} else {
            extends BaseLookup<CraftingRecipe> {
        @Override
        protected CraftingRecipe resolve(ResourceLocation id, Class<? extends CraftingRecipe> type) {
            var level = Minecraft.getInstance().level;
            if (level == null) return null;
            var recipe = level.getRecipeManager().byKey(id).orElse(null);
            return type.isInstance(recipe) ? (CraftingRecipe) recipe : null;
        }
//?}
    }
}
