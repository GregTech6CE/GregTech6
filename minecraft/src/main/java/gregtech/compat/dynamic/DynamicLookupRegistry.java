package gregtech.compat.dynamic;

import gregtech.bridge.platform.Mc;
import gregtech.compat.dynamic.crafting.CraftingDisplaySpec;
import gregtech.compat.dynamic.crafting.DynamicCraftingFamily;
import gregtech.compat.dynamic.machine.DynamicMachineFamily;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Thread-safe, reload-safe registry and focus dispatch bus for dynamic crafting families
 * ({@link DynamicCraftingFamily}), dynamic machine families ({@link DynamicMachineFamily}), and
 * non-crafting {@link DynamicCategoryLookup} hooks.
 */
public final class DynamicLookupRegistry {
    private static final DynamicLookupRegistry GLOBAL = new DynamicLookupRegistry();
    private static final RegistryAccess.Frozen BUILTIN_REGISTRIES =
            RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

    private record OrderedCategoryLookup(long order, DynamicCategoryLookup<?> lookup) {}

    private record Snapshot(
            List<DynamicCraftingFamily> families,
            Map<String, DynamicCraftingFamily> familiesById,
            List<DynamicMachineFamily> machineFamilies,
            Map<String, DynamicMachineFamily> machineFamiliesById,
            Map<RecipeMap, List<DynamicMachineFamily>> machineFamiliesByMap,
            List<RecipeMap> machineMaps,
            List<DynamicCategoryLookup<?>> categoryLookups) {
        static final Snapshot EMPTY =
                new Snapshot(List.of(), Map.of(), List.of(), Map.of(), Map.of(), List.of(), List.of());
    }

    /** Aggregated crafting lookup output paired with the families whose static summaries should be replaced. */
    public record CraftingLookupBatch(List<CraftingDisplaySpec> specs, Set<String> replacedFamilyIds) {
        public static final CraftingLookupBatch EMPTY = new CraftingLookupBatch(List.of(), Set.of());

        public CraftingLookupBatch {
            specs = List.copyOf(specs);
            replacedFamilyIds = Set.copyOf(replacedFamilyIds);
        }

        public boolean isEmpty() {
            return specs.isEmpty() && replacedFamilyIds.isEmpty();
        }
    }

    private final Object lock = new Object();
    private final Map<String, DynamicCraftingFamily> mutableFamilies = new LinkedHashMap<>();
    private final Map<String, DynamicMachineFamily> mutableMachineFamilies = new LinkedHashMap<>();
    private final Map<String, OrderedCategoryLookup> mutableCategoryLookups = new LinkedHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong cacheEpoch = new java.util.concurrent.atomic.AtomicLong();
    private long nextCategoryOrder;
    private volatile Snapshot snapshot = Snapshot.EMPTY;

    public DynamicLookupRegistry() {}

    /** Global registry shared by runtime EMI and JEI adapters. */
    public static DynamicLookupRegistry global() {
        return GLOBAL;
    }

    /** Registers or replaces a crafting recipe family keyed by {@link DynamicCraftingFamily#familyId()}. */
    public void registerFamily(DynamicCraftingFamily family) {
        Objects.requireNonNull(family, "family");
        String id = Objects.requireNonNull(family.familyId(), "familyId");
        if (id.isBlank()) {
            throw new IllegalArgumentException("familyId must not be blank");
        }
        synchronized (lock) {
            mutableFamilies.put(id, family);
            rebuildSnapshotLocked();
        }
    }

    /** Removes a previously registered crafting recipe family, if present. */
    public boolean unregisterFamily(String familyId) {
        Objects.requireNonNull(familyId, "familyId");
        synchronized (lock) {
            boolean removed = mutableFamilies.remove(familyId) != null;
            if (removed) {
                rebuildSnapshotLocked();
            }
            return removed;
        }
    }

    /** Registers or replaces a machine recipe family keyed by {@link DynamicMachineFamily#familyId()}. */
    public void registerMachineFamily(DynamicMachineFamily family) {
        Objects.requireNonNull(family, "family");
        String id = Objects.requireNonNull(family.familyId(), "familyId");
        if (id.isBlank()) {
            throw new IllegalArgumentException("familyId must not be blank");
        }
        Objects.requireNonNull(family.recipeMap(), "recipeMap");
        synchronized (lock) {
            mutableMachineFamilies.put(id, family);
            rebuildSnapshotLocked();
        }
    }

    /** Removes a previously registered machine recipe family, if present. */
    public boolean unregisterMachineFamily(String familyId) {
        Objects.requireNonNull(familyId, "familyId");
        synchronized (lock) {
            boolean removed = mutableMachineFamilies.remove(familyId) != null;
            if (removed) {
                rebuildSnapshotLocked();
            }
            return removed;
        }
    }

    /** Registers or replaces a non-crafting category focus hook keyed by {@link DynamicCategoryLookup#lookupId()}. */
    public void registerCategoryLookup(DynamicCategoryLookup<?> lookup) {
        Objects.requireNonNull(lookup, "lookup");
        String id = Objects.requireNonNull(lookup.lookupId(), "lookupId");
        if (id.isBlank()) {
            throw new IllegalArgumentException("lookupId must not be blank");
        }
        synchronized (lock) {
            OrderedCategoryLookup existing = mutableCategoryLookups.get(id);
            long order = existing != null ? existing.order() : nextCategoryOrder++;
            mutableCategoryLookups.put(id, new OrderedCategoryLookup(order, lookup));
            rebuildSnapshotLocked();
        }
    }

    /** Removes a previously registered non-crafting category focus hook, if present. */
    public boolean unregisterCategoryLookup(String lookupId) {
        Objects.requireNonNull(lookupId, "lookupId");
        synchronized (lock) {
            boolean removed = mutableCategoryLookups.remove(lookupId) != null;
            if (removed) {
                rebuildSnapshotLocked();
            }
            return removed;
        }
    }

    /** Removes all category focus hooks whose {@code lookupId()} starts with {@code prefix}. */
    public int unregisterCategoryLookupsWithPrefix(String prefix) {
        Objects.requireNonNull(prefix, "prefix");
        synchronized (lock) {
            int removed = 0;
            var it = mutableCategoryLookups.keySet().iterator();
            while (it.hasNext()) {
                if (it.next().startsWith(prefix)) {
                    it.remove();
                    removed++;
                }
            }
            if (removed > 0) {
                rebuildSnapshotLocked();
            }
            return removed;
        }
    }

    /** Clears all registered families and category lookups. */
    public void clear() {
        synchronized (lock) {
            mutableFamilies.clear();
            mutableMachineFamilies.clear();
            mutableCategoryLookups.clear();
            nextCategoryOrder = 0L;
            snapshot = Snapshot.EMPTY;
            cacheEpoch.incrementAndGet();
        }
    }

    public List<DynamicCraftingFamily> families() {
        return snapshot.families();
    }

    public @Nullable DynamicCraftingFamily family(String familyId) {
        return snapshot.familiesById().get(familyId);
    }

    public List<DynamicMachineFamily> machineFamilies() {
        return snapshot.machineFamilies();
    }

    public @Nullable DynamicMachineFamily machineFamily(String familyId) {
        return snapshot.machineFamiliesById().get(familyId);
    }

    public List<DynamicMachineFamily> machineFamiliesFor(@Nullable RecipeMap map) {
        if (map == null) {
            return List.of();
        }
        return snapshot.machineFamiliesByMap().getOrDefault(map, List.of());
    }

    public boolean hasMachineFamilies(@Nullable RecipeMap map) {
        return !machineFamiliesFor(map).isEmpty();
    }

    public List<RecipeMap> machineMaps() {
        return snapshot.machineMaps();
    }

    public List<DynamicCategoryLookup<?>> categoryLookups() {
        return snapshot.categoryLookups();
    }

    /** Returns {@code true} if any registered family requests hiding {@code recipeId} in EMI. */
    public boolean hidesNativeRecipe(@Nullable ResourceLocation recipeId, @Nullable RecipeManager manager) {
        if (recipeId == null) {
            return false;
        }
        for (DynamicCraftingFamily family : snapshot.families()) {
            try {
                if (family.hidesNativeRecipe(recipeId, manager)) {
                    return true;
                }
            } catch (RuntimeException failure) {
                Mc.logger()
                        .warn(
                                "[gregtech] DynamicCraftingFamily '{}' failed hidesNativeRecipe({})",
                                family.familyId(),
                                recipeId,
                                failure);
            }
        }
        return false;
    }

    /** Returns {@code true} if any registered family requests hiding {@code recipeId} in JEI. */
    public boolean hidesNativeRecipeInJei(@Nullable ResourceLocation recipeId, @Nullable RecipeManager manager) {
        if (recipeId == null) {
            return false;
        }
        for (DynamicCraftingFamily family : snapshot.families()) {
            try {
                if (family.hidesNativeRecipeInJei(recipeId, manager)) {
                    return true;
                }
            } catch (RuntimeException failure) {
                Mc.logger()
                        .warn(
                                "[gregtech] DynamicCraftingFamily '{}' failed hidesNativeRecipeInJei({})",
                                family.familyId(),
                                recipeId,
                                failure);
            }
        }
        return false;
    }

    /** Monotonic epoch incremented on cache invalidation or family registration changes. */
    public long cacheEpoch() {
        return cacheEpoch.get();
    }

    /**
     * Combined cache-validity version folding {@link #cacheEpoch()} with every registered family's
     * {@link DynamicCraftingFamily#stateVersion()}, so live rule/filter updates invalidate viewer
     * hot caches immediately without requiring a full reload.
     */
    public long lookupStateVersion() {
        var current = snapshot;
        long version = cacheEpoch.get();
        for (DynamicCraftingFamily family : current.families()) {
            version = 31L * version + family.stateVersion();
        }
        for (DynamicMachineFamily family : current.machineFamilies()) {
            version = 31L * version + family.stateVersion();
        }
        return version;
    }

    /** Returns {@code registries} when non-null, otherwise a live built-in {@link RegistryAccess}. */
    public static HolderLookup.Provider nonNullRegistries(@Nullable HolderLookup.Provider registries) {
        return registries != null ? registries : BUILTIN_REGISTRIES;
    }

    /** Invalidates per-reload lookup caches across all registered crafting and machine families. */
    public void invalidateCaches() {
        cacheEpoch.incrementAndGet();
        var current = snapshot;
        for (DynamicCraftingFamily family : current.families()) {
            try {
                family.invalidateCache();
            } catch (RuntimeException failure) {
                Mc.logger()
                        .warn(
                                "[gregtech] DynamicCraftingFamily '{}' failed invalidateCache",
                                family.familyId(),
                                failure);
            }
        }
        for (DynamicMachineFamily family : current.machineFamilies()) {
            try {
                family.invalidateCache();
            } catch (RuntimeException failure) {
                Mc.logger()
                        .warn(
                                "[gregtech] DynamicMachineFamily '{}' failed invalidateCache",
                                family.familyId(),
                                failure);
            }
        }
        gregtech.content.recipe.CraftingTools.clearCache();
        gregtech.content.recipe.HandMaterialRules.invalidateCache();
        gregtech.content.recipe.OriginalHandCraftingRules.invalidateCache();
    }

    /** Collects all static EMI fallback/core specs across registered crafting families. */
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        return staticEmiSpecs(manager, null);
    }

    /** Collects all static EMI fallback/core specs with an active {@link HolderLookup.Provider}. */
    public List<CraftingDisplaySpec> staticEmiSpecs(
            @Nullable RecipeManager manager, @Nullable HolderLookup.Provider registries) {
        var current = snapshot.families();
        if (current.isEmpty()) {
            return List.of();
        }
        HolderLookup.Provider activeRegistries = nonNullRegistries(registries);
        var collected = new ArrayList<CraftingDisplaySpec>();
        for (DynamicCraftingFamily family : current) {
            try {
                var specs = family.staticEmiSpecs(manager, activeRegistries);
                if (specs != null && !specs.isEmpty()) {
                    collected.addAll(specs);
                }
            } catch (RuntimeException failure) {
                Mc.logger()
                        .warn(
                                "[gregtech] DynamicCraftingFamily '{}' failed staticEmiSpecs",
                                family.familyId(),
                                failure);
            }
        }
        return collected.isEmpty() ? List.of() : List.copyOf(collected);
    }

    /** Dispatches a focus query across all registered crafting families in registration order. */
    public CraftingLookupBatch lookupCrafting(FocusQuery query, @Nullable RecipeManager manager) {
        return lookupCrafting(query, manager, false, null);
    }

    /**
     * Dispatches a focus query across registered crafting families, optionally skipping families
     * whose {@link DynamicCraftingFamily#staticSpecsAreComplete()} is {@code true} (used by EMI
     * focus hooks so complete static BoM registrations are never duplicated or overridden).
     */
    public CraftingLookupBatch lookupCrafting(
            FocusQuery query, @Nullable RecipeManager manager, boolean skipCompleteStaticFamilies) {
        return lookupCrafting(query, manager, skipCompleteStaticFamilies, null);
    }

    /** Dispatches a focus query with an explicit {@link HolderLookup.Provider}. */
    public CraftingLookupBatch lookupCrafting(
            FocusQuery query,
            @Nullable RecipeManager manager,
            boolean skipCompleteStaticFamilies,
            @Nullable HolderLookup.Provider registries) {
        Objects.requireNonNull(query, "query");
        var current = snapshot.families();
        if (current.isEmpty() || query.isEmpty()) {
            return CraftingLookupBatch.EMPTY;
        }
        HolderLookup.Provider activeRegistries = nonNullRegistries(registries);
        var specs = new ArrayList<CraftingDisplaySpec>();
        var replaced = new LinkedHashSet<String>();
        for (DynamicCraftingFamily family : current) {
            if (skipCompleteStaticFamilies && family.staticSpecsAreComplete()) {
                continue;
            }
            try {
                var result = family.lookup(query, manager, activeRegistries);
                if (result == null || result.isEmpty()) {
                    continue;
                }
                specs.addAll(result.specs());
                if (result.replaceStaticSummaries()) {
                    replaced.add(family.familyId());
                }
            } catch (RuntimeException failure) {
                Mc.logger()
                        .warn(
                                "[gregtech] DynamicCraftingFamily '{}' failed focus lookup ({})",
                                family.familyId(),
                                query.role(),
                                failure);
            }
        }
        if (specs.isEmpty()) {
            return CraftingLookupBatch.EMPTY;
        }
        return new CraftingLookupBatch(specs, replaced);
    }

    /**
     * Applies all registered non-crafting {@link DynamicCategoryLookup} hooks matching
     * {@code recipeType} in priority order (ties broken by registration order). Failures in an
     * individual hook are logged and skipped.
     */
    public <R> List<R> applyCategoryLookups(
            FocusQuery query, @Nullable RecipeManager manager, Class<R> recipeType, List<R> currentRecipes) {
        Objects.requireNonNull(query, "query");
        Objects.requireNonNull(recipeType, "recipeType");
        Objects.requireNonNull(currentRecipes, "currentRecipes");
        var hooks = snapshot.categoryLookups();
        if (hooks.isEmpty()) {
            return currentRecipes;
        }
        List<R> working = currentRecipes;
        for (DynamicCategoryLookup<?> hook : hooks) {
            if (hook.recipeType() != recipeType) {
                continue;
            }
            try {
                List<R> next = applyTyped(hook, query, manager, working);
                if (next != null) {
                    working = next;
                }
            } catch (RuntimeException failure) {
                Mc.logger()
                        .warn(
                                "[gregtech] DynamicCategoryLookup '{}' failed ({})",
                                hook.lookupId(),
                                query.role(),
                                failure);
            }
        }
        return working;
    }

    @SuppressWarnings("unchecked")
    private static <R> @Nullable List<R> applyTyped(
            DynamicCategoryLookup<?> hook, FocusQuery query, @Nullable RecipeManager manager, List<R> working) {
        return ((DynamicCategoryLookup<R>) hook).transform(query, manager, working);
    }

    private void rebuildSnapshotLocked() {
        cacheEpoch.incrementAndGet();
        var familiesCopy = List.copyOf(mutableFamilies.values());
        var familiesMap = Map.copyOf(mutableFamilies);
        var machineFamiliesCopy = List.copyOf(mutableMachineFamilies.values());
        var machineFamiliesMap = Map.copyOf(mutableMachineFamilies);
        var byMapMutable = new IdentityHashMap<RecipeMap, List<DynamicMachineFamily>>();
        var mapsOrdered = new ArrayList<RecipeMap>();
        for (DynamicMachineFamily family : machineFamiliesCopy) {
            var bucket = byMapMutable.get(family.recipeMap());
            if (bucket == null) {
                bucket = new ArrayList<>();
                byMapMutable.put(family.recipeMap(), bucket);
                mapsOrdered.add(family.recipeMap());
            }
            bucket.add(family);
        }
        var byMapFrozen = new IdentityHashMap<RecipeMap, List<DynamicMachineFamily>>(byMapMutable.size());
        for (var entry : byMapMutable.entrySet()) {
            byMapFrozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        var ordered = new ArrayList<>(mutableCategoryLookups.values());
        ordered.sort(Comparator.comparingInt(
                        (OrderedCategoryLookup entry) -> entry.lookup().priority())
                .thenComparingLong(OrderedCategoryLookup::order));
        var hooksCopy = new ArrayList<DynamicCategoryLookup<?>>(ordered.size());
        for (OrderedCategoryLookup entry : ordered) {
            hooksCopy.add(entry.lookup());
        }
        snapshot = new Snapshot(
                familiesCopy,
                familiesMap,
                machineFamiliesCopy,
                machineFamiliesMap,
                Collections.unmodifiableMap(byMapFrozen),
                List.copyOf(mapsOrdered),
                List.copyOf(hooksCopy));
    }
}
