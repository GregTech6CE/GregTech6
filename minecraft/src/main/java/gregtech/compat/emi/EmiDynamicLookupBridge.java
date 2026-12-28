package gregtech.compat.emi;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.bridge.platform.Mc;
import gregtech.compat.common.ElectricToolModularCatalog;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.engine.fluid.FluidAmount;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/**
 * Bridges {@code EmiFocusHookMixin} callbacks to {@link DynamicLookupRegistry}.
 *
 * <p>Converts EMI item and fluid contexts (including {@link FluidDisplayEmiStack} and
 * {@link NativeFluidEmiStack}) to {@link FocusQuery}, swaps replaced static summary entries with
 * live {@link UnifiedCraftingEmiRecipe} specs, dispatches non-crafting category lookups, and
 * isolates faults with once-per-key warning logs so EMI lookups always degrade gracefully.</p>
 */
public final class EmiDynamicLookupBridge {
    private static final int MAX_LOGGED_FAILURE_KEYS = 128;
    private static final Set<String> LOGGED_FAILURES = ConcurrentHashMap.newKeySet();
    private static volatile Map<ResourceLocation, EmiRecipe> lastOutputRecipes = Map.of();

    private EmiDynamicLookupBridge() {}

    static void clearLastOutputRecipes() {
        lastOutputRecipes = Map.of();
    }

    /**
     * Returns the exact {@link EmiRecipe} instance produced during the most recent output lookup
     * ({@code pruneSources}) for {@code id}, so callers like {@link AtlasEmiRecipe} can focus the
     * live result instance via {@code EmiApi.focusRecipe(target)} without allocating a distinct
     * object that fails EMI's reference-equality check.
     */
    static @Nullable EmiRecipe lastOutputRecipe(@Nullable ResourceLocation id) {
        if (id == null || !EmiFocusHook.isEnabled()) {
            return null;
        }
        return lastOutputRecipes.get(id);
    }

    /** Hook entry point for {@code EmiApi#pruneSources} (output / R lookups). */
    public static @Nullable List<EmiRecipe> onLookupOutputs(
            @Nullable EmiStack context, @Nullable List<EmiRecipe> current) {
        clearLastOutputRecipes();
        if (current == null || context == null || context.isEmpty()) {
            return current;
        }
        try {
            ItemStack charged = ElectricToolModularCatalog.chargedLookupStack(context.getItemStack());
            List<EmiRecipe> base = current;
            FocusQuery query;
            if (!charged.isEmpty()) {
                var emiManager = EmiApi.getRecipeManager();
                if (emiManager != null) {
                    base = EmiDynamicSupport.mergeUniqueRecipes(
                            base, emiManager.getRecipesByOutput(EmiStack.of(charged)), EmiRecipe::getId);
                }
                query = FocusQuery.outputItem(charged);
            } else {
                query = toOutputQuery(context);
            }
            if (query.isEmpty()) {
                recordOutputRecipes(base);
                return base;
            }
            List<EmiRecipe> resolved =
                    dispatch(DynamicLookupRegistry.global(), query, currentRecipeManager(), currentRegistries(), base);
            recordOutputRecipes(resolved);
            return resolved;
        } catch (RuntimeException | LinkageError failure) {
            clearLastOutputRecipes();
            logFailureOnce("outputs", context.getId(), failure);
            return current;
        }
    }

    private static void recordOutputRecipes(List<EmiRecipe> recipes) {
        var byId = new HashMap<ResourceLocation, EmiRecipe>(recipes.size());
        for (EmiRecipe recipe : recipes) {
            ResourceLocation id = recipe.getId();
            if (id != null) {
                byId.putIfAbsent(id, recipe);
            }
        }
        lastOutputRecipes = byId.isEmpty() ? Map.of() : Map.copyOf(byId);
    }

    /** Hook entry point for {@code EmiApi#pruneUses} (input / U lookups). */
    public static @Nullable List<EmiRecipe> onLookupInputs(
            @Nullable EmiIngredient context, @Nullable List<EmiRecipe> current) {
        clearLastOutputRecipes();
        if (current == null || context == null || context.isEmpty()) {
            return current;
        }
        try {
            ItemStack charged = singleUnpoweredElectricTool(context);
            List<EmiRecipe> base = current;
            FocusQuery query;
            if (!charged.isEmpty()) {
                var emiManager = EmiApi.getRecipeManager();
                if (emiManager != null) {
                    base = EmiDynamicSupport.mergeUniqueRecipes(
                            base, emiManager.getRecipesByInput(EmiStack.of(charged)), EmiRecipe::getId);
                }
                query = FocusQuery.inputItem(charged);
            } else {
                query = toInputQuery(context);
            }
            if (query.isEmpty()) {
                return base;
            }
            return dispatch(DynamicLookupRegistry.global(), query, currentRecipeManager(), currentRegistries(), base);
        } catch (RuntimeException | LinkageError failure) {
            logFailureOnce("inputs", describeIngredient(context), failure);
            return current;
        }
    }

    private static ItemStack singleUnpoweredElectricTool(EmiIngredient ingredient) {
        List<EmiStack> stacks = ingredient.getEmiStacks();
        if (stacks == null || stacks.size() != 1) {
            return ItemStack.EMPTY;
        }
        EmiStack single = stacks.get(0);
        return single == null || single.isEmpty()
                ? ItemStack.EMPTY
                : ElectricToolModularCatalog.chargedLookupStack(single.getItemStack());
    }

    static List<EmiRecipe> dispatch(
            DynamicLookupRegistry registry,
            FocusQuery query,
            @Nullable RecipeManager manager,
            List<EmiRecipe> current) {
        return dispatch(registry, query, manager, null, current);
    }

    static List<EmiRecipe> dispatch(
            DynamicLookupRegistry registry,
            FocusQuery query,
            @Nullable RecipeManager manager,
            @Nullable HolderLookup.Provider registries,
            List<EmiRecipe> current) {
        List<EmiRecipe> working = current;
        DynamicLookupRegistry.CraftingLookupBatch batch = registry.lookupCrafting(query, manager, true, registries);
        if (!batch.isEmpty()) {
            working = applyCraftingBatch(working, batch);
        }
        return registry.applyCategoryLookups(query, manager, EmiRecipe.class, working);
    }

    static FocusQuery toOutputQuery(@Nullable EmiStack stack) {
        if (stack == null || stack.isEmpty()) {
            return FocusQuery.empty(FocusQuery.Role.OUTPUT);
        }
        FluidAmount fluid = extractFluid(stack);
        if (fluid != null) {
            return FocusQuery.outputFluid(fluid);
        }
        ItemStack itemStack = stack.getItemStack();
        if (!itemStack.isEmpty()) {
            return FocusQuery.outputItem(itemStack);
        }
        return FocusQuery.empty(FocusQuery.Role.OUTPUT);
    }

    static FocusQuery toInputQuery(@Nullable EmiIngredient ingredient) {
        if (ingredient == null || ingredient.isEmpty()) {
            return FocusQuery.empty(FocusQuery.Role.INPUT);
        }
        List<EmiStack> stacks = ingredient.getEmiStacks();
        if (stacks == null || stacks.isEmpty()) {
            return FocusQuery.empty(FocusQuery.Role.INPUT);
        }
        if (stacks.size() == 1) {
            EmiStack single = stacks.get(0);
            FluidAmount fluid = extractFluid(single);
            if (fluid != null) {
                return FocusQuery.inputFluid(fluid);
            }
            ItemStack item = single.getItemStack();
            return item.isEmpty() ? FocusQuery.empty(FocusQuery.Role.INPUT) : FocusQuery.inputItem(item);
        }
        var items = new ArrayList<ItemStack>(stacks.size());
        FluidAmount firstFluid = null;
        for (EmiStack stack : stacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            FluidAmount fluid = extractFluid(stack);
            if (fluid != null) {
                if (firstFluid == null) {
                    firstFluid = fluid;
                }
                continue;
            }
            ItemStack item = stack.getItemStack();
            if (!item.isEmpty()) {
                items.add(item);
            }
        }
        if (!items.isEmpty()) {
            return FocusQuery.inputItems(items);
        }
        if (firstFluid != null) {
            return FocusQuery.inputFluid(firstFluid);
        }
        return FocusQuery.empty(FocusQuery.Role.INPUT);
    }

    private static @Nullable FluidAmount extractFluid(@Nullable EmiStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        // Check fluid key before getItemStack(): FluidDisplayEmiStack and cheat-mode
        // NativeFluidEmiStack also expose a display/carrier ItemStack while representing fluids.
        if (stack.getKey() instanceof Fluid fluid && fluid != Fluids.EMPTY) {
            int amount = stack.getAmount() > 0 ? (int) Math.min(stack.getAmount(), Integer.MAX_VALUE) : 1000;
            FluidAmount converted = EmiBridge.toFluidAmount(fluid, amount, stack);
            return converted.isEmpty() ? null : converted;
        }
        return null;
    }

    static List<EmiRecipe> applyCraftingBatch(
            List<EmiRecipe> current, DynamicLookupRegistry.CraftingLookupBatch batch) {
        return EmiDynamicSupport.applyCraftingBatch(
                current,
                batch,
                recipe -> recipe instanceof UnifiedCraftingEmiRecipe unified && unified.isStaticSummary(),
                recipe -> recipe instanceof UnifiedCraftingEmiRecipe unified ? unified.familyId() : null,
                EmiRecipe::getId,
                UnifiedCraftingEmiRecipe::dynamic,
                (spec, failure) -> logFailureOnce("spec:" + spec.familyId(), spec.id(), failure));
    }

    /**
     * Rebuilds one exact dynamic crafting row by id for callers that link to rows EMI never
     * registered statically (for example Material Atlas tool previews). Works with or without the
     * focus hook; returns {@code null} when no family resolves {@code id} for {@code output}.
     */
    static @Nullable EmiRecipe resolveDynamicCrafting(@Nullable ResourceLocation id, @Nullable ItemStack output) {
        if (id == null || output == null || output.isEmpty()) {
            return null;
        }
        try {
            var batch = DynamicLookupRegistry.global()
                    .lookupCrafting(FocusQuery.outputItem(output), currentRecipeManager(), false, currentRegistries());
            for (CraftingDisplaySpec spec : batch.specs()) {
                if (id.equals(spec.id())) {
                    return UnifiedCraftingEmiRecipe.dynamic(spec);
                }
            }
        } catch (RuntimeException | LinkageError failure) {
            logFailureOnce("resolve", id, failure);
        }
        return null;
    }

    private static @Nullable RecipeManager currentRecipeManager() {
        var level = Minecraft.getInstance().level;
        return level == null ? null : level.getRecipeManager();
    }

    private static HolderLookup.Provider currentRegistries() {
        var level = Minecraft.getInstance().level;
        return DynamicLookupRegistry.nonNullRegistries(level == null ? null : level.registryAccess());
    }

    private static Object describeIngredient(EmiIngredient ingredient) {
        var stacks = ingredient.getEmiStacks();
        if (stacks != null && !stacks.isEmpty() && stacks.get(0) != null) {
            return stacks.get(0).getId();
        }
        return ingredient.getClass().getSimpleName();
    }

    private static void logFailureOnce(String phase, @Nullable Object detail, Throwable failure) {
        String key = phase + ":" + detail + ":" + failure.getClass().getName();
        if (LOGGED_FAILURES.size() < MAX_LOGGED_FAILURE_KEYS && LOGGED_FAILURES.add(key)) {
            Mc.logger()
                    .warn(
                            "[gregtech] EMI dynamic focus lookup failed ({}); falling back to static recipes",
                            key,
                            failure);
        }
    }
}
