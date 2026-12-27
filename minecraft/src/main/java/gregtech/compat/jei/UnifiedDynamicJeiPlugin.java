package gregtech.compat.jei;

import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.ElectricToolModularCatalog;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.SyntheticRecipeFactory;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.engine.fluid.FluidAmount;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IAdvancedRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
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
 * {@link DynamicSummaryJeiRecipe}.</p>
 */
public final class UnifiedDynamicJeiPlugin {
    private UnifiedDynamicJeiPlugin() {}

    static void registerPlugin(IAdvancedRegistration registration) {
        JeiBridge.registerCraftingLookup(registration, new Lookup(DynamicLookupRegistry.global()));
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
            if (registry != null && registry.hidesNativeRecipe(entry.id(), manager)) {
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
        if (registry == null || query == null || query.isEmpty()) {
            return List.of();
        }
        var batch = registry.lookupCrafting(query, manager);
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
                long epoch,
                List<RecipeLookupCompat.CraftingEntry> entries) {}

        private final DynamicLookupRegistry registry;
        private final Supplier<@Nullable RecipeManager> managerSupplier;
        private volatile @Nullable LastQuery lastQuery;

        Lookup(DynamicLookupRegistry registry) {
            this(registry, Lookup::clientRecipeManager);
        }

        Lookup(DynamicLookupRegistry registry, Supplier<@Nullable RecipeManager> managerSupplier) {
            this.registry = Objects.requireNonNull(registry, "registry");
            this.managerSupplier = Objects.requireNonNull(managerSupplier, "managerSupplier");
        }

        private static @Nullable RecipeManager clientRecipeManager() {
            var client = Minecraft.getInstance();
            var level = client == null ? null : client.level;
            return level == null ? null : level.getRecipeManager();
        }

        private List<RecipeLookupCompat.CraftingEntry> resolve(FocusQuery.Role role, ITypedIngredient<?> ingredient) {
            if (registry.families().isEmpty()) {
                return List.of();
            }
            RecipeManager manager = managerSupplier.get();
            long epoch = registry.cacheEpoch();
            LastQuery cached = lastQuery;
            if (cached != null
                    && cached.role() == role
                    && cached.ingredient() == ingredient
                    && cached.manager() == manager
                    && cached.epoch() == epoch) {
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
            List<RecipeLookupCompat.CraftingEntry> entries = lookup(registry, query, manager);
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
            lastQuery = new LastQuery(role, ingredient, manager, epoch, entries);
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
