package gregtech.compat.jei;

import gregtech.bridge.recipe.RecipeLookupCompat;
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
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Unified JEI crafting lookup plugin bridging JEI focuses to {@link DynamicLookupRegistry#global()}.
 *
 * <p>Deterministic specs ({@link TransferPolicy#FULL_CRAFTING_AND_PATTERN} and
 * {@link TransferPolicy#FILL_ONLY_NO_BOM}) materialize directly into vanilla
 * {@code ShapedRecipe}/{@code ShapelessRecipe} instances via {@link SyntheticRecipeFactory} so
 * native JEI {@code +} transfer and AE2/RS pattern encoding work without extra extensions.
 * {@link TransferPolicy#DISPLAY_ONLY} and cycled summary specs wrap in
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
            return role == FocusQuery.Role.OUTPUT ? FocusQuery.outputItem(stack) : FocusQuery.inputItem(stack);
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
        CraftingRecipe recipe = null;
        if (spec.transferPolicy() != TransferPolicy.DISPLAY_ONLY) {
            recipe = SyntheticRecipeFactory.createForTransfer(spec);
        }
        if (recipe == null) {
            recipe = new DynamicSummaryJeiRecipe(spec);
        }
        return new RecipeLookupCompat.CraftingEntry(spec.id(), recipe);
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
        private final DynamicLookupRegistry registry;
        private final Supplier<@Nullable RecipeManager> managerSupplier;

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

        @Override
        public boolean isHandledInput(ITypedIngredient<?> input) {
            if (registry.families().isEmpty()) {
                return false;
            }
            FocusQuery query = toFocusQuery(FocusQuery.Role.INPUT, input);
            return !query.isEmpty()
                    && !registry.lookupCrafting(query, managerSupplier.get())
                            .specs()
                            .isEmpty();
        }

        @Override
        public boolean isHandledOutput(ITypedIngredient<?> output) {
            if (registry.families().isEmpty()) {
                return false;
            }
            FocusQuery query = toFocusQuery(FocusQuery.Role.OUTPUT, output);
            return !query.isEmpty()
                    && !registry.lookupCrafting(query, managerSupplier.get())
                            .specs()
                            .isEmpty();
        }

        @Override
        public List<RecipeLookupCompat.CraftingEntry> getRecipesForInput(ITypedIngredient<?> input) {
            if (registry.families().isEmpty()) {
                return List.of();
            }
            return lookup(registry, toFocusQuery(FocusQuery.Role.INPUT, input), managerSupplier.get());
        }

        @Override
        public List<RecipeLookupCompat.CraftingEntry> getRecipesForOutput(ITypedIngredient<?> output) {
            if (registry.families().isEmpty()) {
                return List.of();
            }
            return lookup(registry, toFocusQuery(FocusQuery.Role.OUTPUT, output), managerSupplier.get());
        }

        @Override
        public List<RecipeLookupCompat.CraftingEntry> getAllRecipes() {
            return List.of();
        }
    }
}
