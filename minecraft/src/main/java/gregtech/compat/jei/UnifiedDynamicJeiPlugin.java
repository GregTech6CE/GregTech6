package gregtech.compat.jei;

import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.ElectricToolModularCatalog;
import gregtech.compat.dynamic.DynamicLookupRegistry;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.CraftingDisplaySpec;
import gregtech.compat.dynamic.crafting.SyntheticRecipeFactory;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.engine.fluid.FluidAmount;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.RecipeTransferResult;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Unified JEI crafting lookup plugin bridging JEI focuses to {@link DynamicLookupRegistry#global()}.
 *
 * <p>Deterministic specs ({@link TransferPolicy#FULL_CRAFTING_AND_PATTERN}) materialize directly
 * into vanilla {@code ShapedRecipe}/{@code ShapelessRecipe} instances via
 * {@link SyntheticRecipeFactory} so native JEI {@code +} transfer and AE2/RS pattern encoding work
 * without extra extensions. {@link TransferPolicy#DISPLAY_ONLY} and cycled summary specs wrap in
 * {@link DynamicSummaryJeiRecipe} and are guarded from transfer by
 * {@link DynamicCraftingTransferGuard}.</p>
 */
public final class UnifiedDynamicJeiPlugin {
    private UnifiedDynamicJeiPlugin() {}

    static void registerPlugin(IAdvancedRegistration registration) {
        var registry = DynamicLookupRegistry.global();
        JeiBridge.registerCraftingLookup(registration, new Lookup(registry));
        for (var map : registry.machineMaps()) {
            if (!map.viewerAllowed) continue;
            registration.addTypedRecipeManagerPlugin(
                    RecipeMapCategory.recipeType(map), new JeiMachineLookup(registry, map));
        }
    }

    /**
     * Wraps GT's {@link AdvancedCraftingTransferInfo}, vanilla {@code CraftingMenu}, and the
     * 2x2 player {@link InventoryMenu} crafting transfer handlers so deterministic recipes
     * transfer normally while {@link DynamicSummaryJeiRecipe} previews disable {@code +} instead
     * of submitting empty transfers.
     */
    static void registerTransferHandlers(IRecipeTransferRegistration registration) {
        var helper = registration.getTransferHelper();
        registration.addRecipeTransferHandler(
                new DynamicCraftingTransferGuard<>(
                        helper, helper.createUnregisteredRecipeTransferHandler(new AdvancedCraftingTransferInfo())),
                RecipeTypes.CRAFTING);
        registration.addRecipeTransferHandler(
                new DynamicCraftingTransferGuard<>(
                        helper,
                        helper.createUnregisteredRecipeTransferHandler(JeiBridge.vanillaCraftingTransferInfo())),
                RecipeTypes.CRAFTING);
        registration.addRecipeTransferHandler(
                new PlayerCraftingTransferGuard<>(helper, JeiBridge.playerCraftingTransferHandler(helper)),
                RecipeTypes.CRAFTING);
    }

    static boolean isRejectedDynamicTransfer(Object recipe) {
        return JeiBridge.unwrapRecipe(recipe) instanceof DynamicSummaryJeiRecipe;
    }

    /**
     * Guarded 2x2 {@link InventoryMenu} crafting transfer handler mirroring JEI's built-in
     * {@code PlayerRecipeTransferHandler} via public JEI APIs while rejecting
     * {@link DynamicSummaryJeiRecipe} previews before slot inspection.
     */
    static final class PlayerCraftingTransferGuard<R> implements IRecipeTransferHandler<InventoryMenu, R> {
        private static final int[] PLAYER_GRID_INDEXES = {0, 1, 3, 4};

        private final IRecipeTransferHandlerHelper helper;
        private final IRecipeTransferHandler<InventoryMenu, R> delegate;

        PlayerCraftingTransferGuard(
                IRecipeTransferHandlerHelper helper, IRecipeTransferHandler<InventoryMenu, R> delegate) {
            this.helper = helper;
            this.delegate = delegate;
        }

        @Override
        public Class<? extends InventoryMenu> getContainerClass() {
            return InventoryMenu.class;
        }

        @Override
        public Optional<MenuType<InventoryMenu>> getMenuType() {
            return Optional.empty();
        }

        @Override
        public RecipeType<R> getRecipeType() {
            return delegate.getRecipeType();
        }

        @Override
        @SuppressWarnings("removal")
        public IRecipeTransferError transferRecipe(
                InventoryMenu container,
                R recipe,
                IRecipeSlotsView recipeSlots,
                Player player,
                boolean maxTransfer,
                boolean doTransfer) {
            if (isRejectedDynamicTransfer(recipe)) {
                return helper.createInternalError();
            }
            if (!helper.recipeTransferHasServerSupport()) {
                return helper.createUserErrorWithTooltip(
                        Component.translatable("jei.tooltip.error.recipe.transfer.no.server"));
            }
            List<IRecipeSlotView> inputSlots = recipeSlots.getSlotViews(RecipeIngredientRole.INPUT);
            if (!outsidePlayerGridEmpty(inputSlots)) {
                return helper.createUserErrorWithTooltip(
                        Component.translatable("jei.tooltip.error.recipe.transfer.too.large.player.inventory"));
            }
            IRecipeSlotsView filtered = helper.createRecipeSlotsView(filterPlayerGridSlots(inputSlots));
            return delegate.transferRecipe(container, recipe, filtered, player, maxTransfer, doTransfer);
        }

        @Override
        public IRecipeTransferError transferRecipe(
                IRecipeTransferContext<R, InventoryMenu> context, boolean doTransfer) {
            if (isRejectedDynamicTransfer(context.getRecipe())) {
                return helper.createInternalError();
            }
            if (!helper.recipeTransferHasServerSupport()) {
                return helper.createUserErrorWithTooltip(
                        Component.translatable("jei.tooltip.error.recipe.transfer.no.server"));
            }
            List<IRecipeSlotView> inputSlots = context.getRecipeSlots().getSlotViews(RecipeIngredientRole.INPUT);
            if (!outsidePlayerGridEmpty(inputSlots)) {
                return helper.createUserErrorWithTooltip(
                        Component.translatable("jei.tooltip.error.recipe.transfer.too.large.player.inventory"));
            }
            IRecipeSlotsView filtered = helper.createRecipeSlotsView(filterPlayerGridSlots(inputSlots));
            return delegate.transferRecipe(new FilteredSlotsTransferContext<>(context, filtered), doTransfer);
        }

        private static boolean isPlayerGridIndex(int index) {
            return index == 0 || index == 1 || index == 3 || index == 4;
        }

        private static boolean outsidePlayerGridEmpty(List<IRecipeSlotView> inputSlots) {
            if (inputSlots.size() <= 4) {
                return true;
            }
            for (int i = 0; i < inputSlots.size(); i++) {
                if (!isPlayerGridIndex(i) && !inputSlots.get(i).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        private static List<IRecipeSlotView> filterPlayerGridSlots(List<IRecipeSlotView> inputSlots) {
            if (inputSlots.size() <= 4) {
                return inputSlots;
            }
            var filtered = new ArrayList<IRecipeSlotView>(4);
            for (int idx : PLAYER_GRID_INDEXES) {
                if (idx < inputSlots.size()) {
                    filtered.add(inputSlots.get(idx));
                }
            }
            return filtered;
        }
    }

    private record FilteredSlotsTransferContext<R, C extends AbstractContainerMenu>(
            IRecipeTransferContext<R, C> delegate, IRecipeSlotsView filteredSlots)
            implements IRecipeTransferContext<R, C> {
        @Override
        public int getTransferId() {
            return delegate.getTransferId();
        }

        @Override
        public void completeRecipeTransfer(RecipeTransferResult result) {
            delegate.completeRecipeTransfer(result);
        }

        @Override
        public R getRecipe() {
            return delegate.getRecipe();
        }

        @Override
        public RecipeType<R> getRecipeType() {
            return delegate.getRecipeType();
        }

        @Override
        public C getContainer() {
            return delegate.getContainer();
        }

        @Override
        public AbstractContainerScreen<C> getScreen() {
            return delegate.getScreen();
        }

        @Override
        public IRecipeSlotsView getRecipeSlots() {
            return filteredSlots;
        }

        @Override
        public Player getPlayer() {
            return delegate.getPlayer();
        }

        @Override
        public boolean isMaxTransfer() {
            return delegate.isMaxTransfer();
        }
    }

    /** Hides/disables {@code +} on {@link DynamicSummaryJeiRecipe} display-only previews. */
    static final class DynamicCraftingTransferGuard<C extends AbstractContainerMenu, R>
            implements IRecipeTransferHandler<C, R> {
        private final IRecipeTransferHandlerHelper helper;
        private final IRecipeTransferHandler<C, R> delegate;

        DynamicCraftingTransferGuard(IRecipeTransferHandlerHelper helper, IRecipeTransferHandler<C, R> delegate) {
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
        @SuppressWarnings("removal")
        public IRecipeTransferError transferRecipe(
                C container,
                R recipe,
                IRecipeSlotsView recipeSlots,
                Player player,
                boolean maxTransfer,
                boolean doTransfer) {
            if (isRejectedDynamicTransfer(recipe)) {
                return helper.createInternalError();
            }
            return delegate.transferRecipe(container, recipe, recipeSlots, player, maxTransfer, doTransfer);
        }

        @Override
        public IRecipeTransferError transferRecipe(IRecipeTransferContext<R, C> context, boolean doTransfer) {
            if (isRejectedDynamicTransfer(context.getRecipe())) {
                return helper.createInternalError();
            }
            return delegate.transferRecipe(context, doTransfer);
        }
    }

    static FocusQuery toFocusQuery(FocusQuery.Role role, @Nullable ITypedIngredient<?> ingredient) {
        if (ingredient == null) {
            return FocusQuery.empty(role);
        }
        var item = ingredient.getIngredient(VanillaTypes.ITEM_STACK);
        if (item.isPresent()) {
            ItemStack stack = item.get();
            if (stack.isEmpty()) {
                return FocusQuery.empty(role);
            }
            ItemStack charged = ElectricToolModularCatalog.chargedLookupStack(stack);
            ItemStack effective = charged.isEmpty() ? stack : charged;
            return role == FocusQuery.Role.OUTPUT ? FocusQuery.outputItem(effective) : FocusQuery.inputItem(effective);
        }
        var fluid = JeiBridge.fluidIngredient(ingredient);
        if (fluid.isPresent()) {
            FluidAmount amount = fluid.get();
            if (amount.isEmpty()) {
                return FocusQuery.empty(role);
            }
            return role == FocusQuery.Role.OUTPUT ? FocusQuery.outputFluid(amount) : FocusQuery.inputFluid(amount);
        }
        return FocusQuery.empty(role);
    }

    static RecipeLookupCompat.CraftingEntry materialize(CraftingDisplaySpec spec) {
        Objects.requireNonNull(spec, "spec");
        CraftingRecipe recipe = SyntheticRecipeFactory.create(spec);
        if (recipe == null) {
            recipe = new DynamicSummaryJeiRecipe(spec);
        }
        return new RecipeLookupCompat.CraftingEntry(spec.id(), recipe);
    }

    static List<RecipeLookupCompat.CraftingEntry> chargedFallbackUses(
            @Nullable DynamicLookupRegistry registry, ItemStack charged, @Nullable RecipeManager manager) {
        if (charged.isEmpty() || manager == null) {
            return List.of();
        }
        return chargedFallbackUses(registry, charged, RecipeLookupCompat.craftingEntries(manager), manager);
    }

    static List<RecipeLookupCompat.CraftingEntry> chargedFallbackUses(
            @Nullable DynamicLookupRegistry registry,
            ItemStack charged,
            List<RecipeLookupCompat.CraftingEntry> entries,
            @Nullable RecipeManager manager) {
        if (charged.isEmpty() || entries.isEmpty()) {
            return List.of();
        }
        var matches = new ArrayList<RecipeLookupCompat.CraftingEntry>();
        for (RecipeLookupCompat.CraftingEntry entry : entries) {
            if (registry != null && registry.hidesNativeRecipeInJei(entry.id(), manager)) {
                continue;
            }
            for (Ingredient ing : entry.recipe().getIngredients()) {
                if (!ing.isEmpty() && ing.test(charged)) {
                    matches.add(entry);
                    break;
                }
            }
        }
        return matches.isEmpty() ? List.of() : List.copyOf(matches);
    }

    static List<RecipeLookupCompat.CraftingEntry> lookup(
            @Nullable DynamicLookupRegistry registry, @Nullable FocusQuery query, @Nullable RecipeManager manager) {
        return lookup(registry, query, manager, null);
    }

    static List<RecipeLookupCompat.CraftingEntry> lookup(
            @Nullable DynamicLookupRegistry registry,
            @Nullable FocusQuery query,
            @Nullable RecipeManager manager,
            @Nullable HolderLookup.Provider registries) {
        if (registry == null || query == null || query.isEmpty()) {
            return List.of();
        }
        var batch = registry.lookupCrafting(query, manager, false, registries);
        if (batch.specs().isEmpty()) {
            return List.of();
        }
        var result =
                new ArrayList<RecipeLookupCompat.CraftingEntry>(batch.specs().size());
        var seen = new HashSet<ResourceLocation>(batch.specs().size());
        for (CraftingDisplaySpec spec : batch.specs()) {
            if (seen.add(spec.id())) {
                result.add(materialize(spec));
            }
        }
        return result.isEmpty() ? List.of() : List.copyOf(result);
    }

    static final class Lookup implements JeiCraftingLookup {
        private record LastQuery(
                FocusQuery.Role role,
                ITypedIngredient<?> ingredient,
                @Nullable RecipeManager manager,
                @Nullable HolderLookup.Provider registries,
                long stateVersion,
                List<RecipeLookupCompat.CraftingEntry> entries) {}

        private final DynamicLookupRegistry registry;
        private final Supplier<@Nullable RecipeManager> managerSupplier;
        private final Supplier<HolderLookup.@Nullable Provider> registriesSupplier;
        private volatile @Nullable LastQuery lastQuery;

        Lookup(DynamicLookupRegistry registry) {
            this(registry, Lookup::clientRecipeManager, Lookup::clientRegistries);
        }

        Lookup(DynamicLookupRegistry registry, Supplier<@Nullable RecipeManager> managerSupplier) {
            this(registry, managerSupplier, () -> null);
        }

        Lookup(
                DynamicLookupRegistry registry,
                Supplier<@Nullable RecipeManager> managerSupplier,
                Supplier<HolderLookup.@Nullable Provider> registriesSupplier) {
            this.registry = Objects.requireNonNull(registry, "registry");
            this.managerSupplier = Objects.requireNonNull(managerSupplier, "managerSupplier");
            this.registriesSupplier = Objects.requireNonNull(registriesSupplier, "registriesSupplier");
        }

        private static @Nullable RecipeManager clientRecipeManager() {
            var client = Minecraft.getInstance();
            var level = client == null ? null : client.level;
            return level == null ? null : level.getRecipeManager();
        }

        private static @Nullable HolderLookup.Provider clientRegistries() {
            var client = Minecraft.getInstance();
            var level = client == null ? null : client.level;
            return level == null ? null : level.registryAccess();
        }

        private List<RecipeLookupCompat.CraftingEntry> resolve(FocusQuery.Role role, ITypedIngredient<?> ingredient) {
            if (registry.families().isEmpty()) {
                return List.of();
            }
            RecipeManager manager = managerSupplier.get();
            HolderLookup.Provider registries = DynamicLookupRegistry.nonNullRegistries(registriesSupplier.get());
            long stateVersion = registry.lookupStateVersion();
            LastQuery cached = lastQuery;
            if (cached != null
                    && cached.role() == role
                    && cached.ingredient() == ingredient
                    && cached.manager() == manager
                    && cached.registries() == registries
                    && cached.stateVersion() == stateVersion) {
                return cached.entries();
            }
            ItemStack charged = ItemStack.EMPTY;
            if (ingredient != null) {
                var item = ingredient.getIngredient(VanillaTypes.ITEM_STACK);
                if (item.isPresent()) {
                    charged = ElectricToolModularCatalog.chargedLookupStack(item.get());
                }
            }
            FocusQuery query = !charged.isEmpty()
                    ? (role == FocusQuery.Role.OUTPUT ? FocusQuery.outputItem(charged) : FocusQuery.inputItem(charged))
                    : toFocusQuery(role, ingredient);
            List<RecipeLookupCompat.CraftingEntry> entries = lookup(registry, query, manager, registries);
            if (role == FocusQuery.Role.INPUT && !charged.isEmpty() && manager != null) {
                var extra = chargedFallbackUses(registry, charged, manager);
                if (!extra.isEmpty()) {
                    var merged = new ArrayList<RecipeLookupCompat.CraftingEntry>(entries.size() + extra.size());
                    var seen = new HashSet<ResourceLocation>(entries.size() + extra.size());
                    for (var entry : entries) {
                        if (seen.add(entry.id())) {
                            merged.add(entry);
                        }
                    }
                    for (var entry : extra) {
                        if (seen.add(entry.id())) {
                            merged.add(entry);
                        }
                    }
                    entries = List.copyOf(merged);
                }
            }
            lastQuery = new LastQuery(role, ingredient, manager, registries, stateVersion, entries);
            return entries;
        }

        @Override
        public boolean isHandledInput(ITypedIngredient<?> input) {
            return !resolve(FocusQuery.Role.INPUT, input).isEmpty();
        }

        @Override
        public boolean isHandledOutput(ITypedIngredient<?> output) {
            return !resolve(FocusQuery.Role.OUTPUT, output).isEmpty();
        }

        @Override
        public List<RecipeLookupCompat.CraftingEntry> getRecipesForInput(ITypedIngredient<?> input) {
            return resolve(FocusQuery.Role.INPUT, input);
        }

        @Override
        public List<RecipeLookupCompat.CraftingEntry> getRecipesForOutput(ITypedIngredient<?> output) {
            return resolve(FocusQuery.Role.OUTPUT, output);
        }

        @Override
        public List<RecipeLookupCompat.CraftingEntry> getAllRecipes() {
            return List.of();
        }
    }
}
