package gregtech.content.recipe;

import com.mojang.logging.LogUtils;
import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.api.addon.platform.MachineRecipeDocumentProvider;
import gregtech.api.addon.recipe.FluidComponent;
import gregtech.api.addon.recipe.ItemComponent;
import gregtech.api.addon.recipe.ItemResult;
import gregtech.api.addon.recipe.MachineRecipeDocument;
import gregtech.api.addon.recipe.MachineRecipeDocumentTypes;
import gregtech.api.addon.recipe.MachineRecipeRemovalDocument;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.material.CraftingItemCompositions;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialGeneration;
import gregtech.engine.material.MaterialPublication;
import gregtech.engine.material.PackFormOverrides;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.recipe.data.MachineRecipeMatch;
import gregtech.engine.recipe.data.MachineRecipeMatch.Input;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.slf4j.Logger;

/**
 * Restores startup rows and rebuilds tag-owned rows before applying each map's removals and additions.
 * Manufacturing maps are finalized before composition and recovery are derived from them.
 */
public final class MachineRecipeOverlay {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final MachineRecipeOverlay PRODUCTION = new MachineRecipeOverlay(Hooks.PRODUCTION);

    interface MaterialScope extends AutoCloseable {
        void degrade();

        void publish();

        @Override
        void close();
    }

    record Hooks(
            Supplier<List<RecipeMap>> maps,
            Supplier<RecipeMap> furnaceMap,
            Supplier<List<RecipeMap>> productionMaps,
            Function<PackFormOverrides, MaterialScope> beginMaterials,
            Supplier<PackFormOverrides> publishedOverrides,
            Runnable clearMaterials,
            BiConsumer<RecipeManager, RegistryAccess> bindTagForms,
            Supplier<Set<Recipe>> baselineExclusions,
            Runnable rebuildProducers,
            BiConsumer<RecipeManager, RegistryAccess> rebuildCompositions,
            Runnable rebuildRecovery,
            Runnable recoverProducers,
            Runnable clearProducers,
            Supplier<MaterialPublication.Stamp> currentPublication,
            LongFunction<MaterialPublication.Stamp> candidatePublication,
            Consumer<MaterialPublication.Stamp> commitPublication,
            BiConsumer<RecipeManager, RegistryAccess> mirrorFurnace,
            Runnable afterOverlay) {
        static final Hooks PRODUCTION = new Hooks(
                () -> RecipeMap.RECIPE_MAP_LIST,
                () -> MachineRecipeMaps.Furnace,
                CraftingItemCompositions::machineMaps,
                overrides -> wrap(MaterialGeneration.begin(overrides)),
                MaterialGeneration::publishedOverrides,
                MaterialGeneration::clear,
                ExternalOreProcessing::bindTagForms,
                DynamicMachineRecipeProducers::baselineExclusions,
                DynamicMachineRecipeProducers::rebuild,
                CraftingItemCompositions::rebuild,
                DynamicMachineRecipeProducers::rebuildRecovery,
                DynamicMachineRecipeProducers::recover,
                DynamicMachineRecipeProducers::clear,
                MaterialPublication::current,
                current -> MaterialPublication.candidatePlatformGeneration(
                        ItemMaterialRegistry.compositionRevision(), current),
                MaterialPublication::commit,
                OvenRecipeBridge::mirror,
                RecipeDump::afterOverlay);

        private static MaterialScope wrap(MaterialGeneration materials) {
            return new MaterialScope() {
                @Override
                public void degrade() {
                    materials.degrade();
                }

                @Override
                public void publish() {
                    materials.publish();
                }

                @Override
                public void close() {
                    materials.close();
                }
            };
        }
    }

    private final Hooks hooks;
    private int logged;
    private int applications;
    private boolean overlayDumped;
    private volatile Result lastResult = Result.unchanged();
    private volatile MaterialPublication.Stamp lastPublication;
    private FurnaceChanges furnaceOverlay = FurnaceChanges.EMPTY;
    private FurnaceChanges furnaceMirror = FurnaceChanges.EMPTY;
    /** Bumped for every applied overlay; queued index builds compare it so an old pass cannot publish. */
    private volatile long generation;

    private MachineRecipeOverlay(Hooks hooks) {
        this.hooks = Objects.requireNonNull(hooks, "hooks");
        this.lastPublication = hooks.currentPublication().get();
    }

    static MachineRecipeOverlay production() {
        return PRODUCTION;
    }

    static MachineRecipeOverlay isolated(Hooks hooks) {
        return new MachineRecipeOverlay(hooks);
    }

    public record Result(
            int removed,
            int added,
            int rejected,
            long restoreMillis,
            int baselineRows,
            boolean skipped,
            boolean failed) {
        public static Result unchanged() {
            return new Result(0, 0, 0, 0, 0, true, false);
        }
    }

    /** The generation of the last completed or failed overlay application. */
    public static long generation() {
        return PRODUCTION.currentGeneration();
    }

    long currentGeneration() {
        return generation;
    }

    public static int staticRows() {
        return PRODUCTION.currentStaticRows();
    }

    int currentStaticRows() {
        int rows = 0;
        for (var map : hooks.maps().get()) rows += map.recipeRows.size();
        return rows;
    }

    public static int baselineRows() {
        return PRODUCTION.currentBaselineRows();
    }

    int currentBaselineRows() {
        int rows = 0;
        for (var map : hooks.maps().get()) rows += map.baselineSize();
        return rows;
    }

    /** Times one full index rebuild of the captured baseline. The caller applies the overlay again afterwards. */
    public static long reindexMillis() {
        return PRODUCTION.reindexBaselines();
    }

    private long reindexBaselines() {
        ensureBaseline();
        long started = System.nanoTime();
        int rows = 0;
        for (var map : hooks.maps().get()) rows += map.reindexBaseline();
        long millis = (System.nanoTime() - started) / 1_000_000L;
        LOGGER.info("[gregtech] Machine recipe baseline reindexed {} rows in {} ms", rows, millis);
        return millis;
    }

    public static Result apply(RecipeManager manager, RegistryAccess access) {
        return PRODUCTION.applyOverlay(manager, access);
    }

    Result applyOverlay(RecipeManager manager, RegistryAccess access) {
        return build(manager, access, hooks.publishedOverrides().get(), () -> {}, () -> {}, false, false);
    }

    public static Result publishClient(RecipeManager manager, RegistryAccess access) {
        return PRODUCTION.publishClientOverlay(
                manager, access, PRODUCTION.hooks.publishedOverrides().get(), false);
    }

    public static Result publishClient(
            RecipeManager manager, RegistryAccess access, PackFormOverrides overrides, boolean degraded) {
        return PRODUCTION.publishClientOverlay(manager, access, overrides, degraded);
    }

    Result publishClientOverlay(
            RecipeManager manager, RegistryAccess access, PackFormOverrides overrides, boolean degraded) {
        return build(manager, access, overrides, () -> {}, () -> {}, true, degraded);
    }

    static Result publishPrepared(
            RecipeManager manager,
            RegistryAccess access,
            PackFormOverrides overrides,
            Runnable prepareRecipes,
            Runnable publishRecipes) {
        return PRODUCTION.publishPreparedOverlay(manager, access, overrides, prepareRecipes, publishRecipes);
    }

    Result publishPreparedOverlay(
            RecipeManager manager,
            RegistryAccess access,
            PackFormOverrides overrides,
            Runnable prepareRecipes,
            Runnable publishRecipes) {
        return build(manager, access, overrides, prepareRecipes, publishRecipes, true, false);
    }

    /**
     * The loader has already bound the incoming tags. Never recover a previous world's bindings.
     * Only a full publication includes the furnace bridge and commits a successful material stamp.
     */
    private synchronized Result build(
            RecipeManager manager,
            RegistryAccess access,
            PackFormOverrides overrides,
            Runnable prepareRecipes,
            Runnable publishRecipes,
            boolean fullPublication,
            boolean degraded) {
        try (var materials = hooks.beginMaterials().apply(overrides)) {
            long current = ++generation;
            ArcWelderRecipes.invalidateMaterials();
            try {
                ensureBaseline();
                hooks.bindTagForms().accept(manager, access);
                prepareRecipes.run();
            } catch (RuntimeException failure) {
                recover(materials, failure);
                materials.publish();
                throw failure;
            }

            RuntimeException overlayFailure = null;
            if (!degraded) {
                try {
                    applyGeneration(manager, access, current);
                } catch (RuntimeException failure) {
                    LOGGER.error(
                            "[gregtech] Machine overlay {} failed; keeping current tags and baseline only",
                            current,
                            failure);
                    overlayFailure = failure;
                    degraded = true;
                }
            }
            if (degraded) recover(materials, overlayFailure);

            try {
                if (fullPublication && !degraded) publishFurnaceOverlay(manager, access);
                publishRecipes.run();
            } catch (RuntimeException failure) {
                // Even a failed final manager swap must invalidate the old tag-derived caches.
                if (!degraded) recover(materials, failure);
                if (overlayFailure != null && overlayFailure != failure) failure.addSuppressed(overlayFailure);
                materials.publish();
                throw failure;
            }
            materials.publish();
            if (fullPublication && !degraded) hooks.commitPublication().accept(lastPublication);
            return lastResult;
        }
    }

    private Result applyGeneration(RecipeManager manager, RegistryAccess access, long current) {
        clearFurnace();
        long started = System.nanoTime();
        int moved = restoreBaselines();
        long restoreMillis = (System.nanoTime() - started) / 1_000_000L;
        gregtech.engine.recipe.MaterialUnitRecipes.discardUnregistered();
        long producersStarted = System.nanoTime();
        hooks.rebuildProducers().run();
        logged = 0;
        var markers = markers(manager);
        var productionMaps = hooks.productionMaps().get();
        var production = new ArrayList<Marker>();
        var remaining = new ArrayList<Marker>();
        for (var marker : markers) {
            var map = RecipeMap.RECIPE_MAPS.get(marker.mapName());
            if (map != null && productionMaps.contains(map)) production.add(marker);
            else remaining.add(marker);
        }
        // Derive from the final manufacturing rows, then let recovery markers target the derived rows.
        var tally = applyMarkers(production);
        hooks.rebuildCompositions().accept(manager, access);
        hooks.rebuildRecovery().run();
        long producersMillis =
                (System.nanoTime() - producersStarted) / 1_000_000L - tally.removeMillis - tally.installMillis;
        var furnace = hooks.furnaceMap().get();
        var furnaceBefore = furnaceRows(furnace);
        tally.merge(applyMarkers(remaining));
        furnaceOverlay = FurnaceChanges.since(furnace, furnaceBefore);
        LOGGER.info(
                "[gregtech] Machine recipe overlay baseline {} rows, restore {} ms, producers {} ms, moved {}, "
                        + "removed {} ({} ms), added {} ({} ms), prioritized {}, rejected {}",
                currentBaselineRows(),
                restoreMillis,
                producersMillis,
                moved,
                tally.removed,
                tally.removeMillis,
                tally.added,
                tally.installMillis,
                tally.priority,
                tally.rejected);
        if (generation != current) return lastResult;
        lastPublication = hooks.candidatePublication().apply(current);
        lastResult = new Result(
                tally.removed, tally.added, tally.rejected, restoreMillis, currentBaselineRows(), false, false);
        applications++;
        if (!overlayDumped) {
            overlayDumped = true;
            hooks.afterOverlay().run();
        }
        return lastResult;
    }

    private void recover(MaterialScope materials, RuntimeException cause) {
        try {
            restoreBaselineOnly(materials);
        } catch (RuntimeException recoveryFailure) {
            if (cause == null || cause == recoveryFailure) throw recoveryFailure;
            cause.addSuppressed(recoveryFailure);
            throw cause;
        }
    }

    /** Drops every overlay-owned row and returns the maps to their captured baseline. */
    private void restoreBaselineOnly(MaterialScope materials) {
        materials.degrade();
        ArcWelderRecipes.invalidateMaterials();
        lastPublication = hooks.currentPublication().get();
        lastResult = new Result(0, 0, 0, 0, currentBaselineRows(), false, true);
        clearFurnace();
        restoreBaselines();
        gregtech.engine.recipe.MaterialUnitRecipes.discardUnregistered();
        hooks.recoverProducers().run();
        invalidateLookups();
    }

    public static int applications() {
        return PRODUCTION.applicationCount();
    }

    int applicationCount() {
        return applications;
    }

    public static Result lastResult() {
        return PRODUCTION.latestResult();
    }

    Result latestResult() {
        return lastResult;
    }

    public static MaterialPublication.Stamp lastPublication() {
        return PRODUCTION.latestPublication();
    }

    MaterialPublication.Stamp latestPublication() {
        return lastPublication;
    }

    public static void clearClient() {
        clear();
    }

    static void clear() {
        PRODUCTION.clearOverlay();
    }

    synchronized void clearOverlay() {
        ++generation;
        clearFurnace();
        restoreBaselines();
        gregtech.engine.recipe.MaterialUnitRecipes.discardUnregistered();
        hooks.clearProducers().run();
        hooks.clearMaterials().run();
        ArcWelderRecipes.invalidateMaterials();
        lastResult = Result.unchanged();
        invalidateLookups();
    }

    /** Imports and exports smelting before applying machine-only Furnace markers to the imported rows. */
    public static void publishFurnace(RecipeManager manager, RegistryAccess access) {
        PRODUCTION.publishFurnaceOverlay(manager, access);
    }

    void publishFurnaceOverlay(RecipeManager manager, RegistryAccess access) {
        clearFurnace();
        var furnace = hooks.furnaceMap().get();
        var beforeMirror = furnaceRows(furnace);
        try {
            hooks.mirrorFurnace().accept(manager, access);
            furnaceMirror = FurnaceChanges.since(furnace, beforeMirror);
            if (lastResult.failed()) return;
            var beforeMarkers = furnaceRows(furnace);
            String furnaceName = furnace.internalName;
            applyMarkers(markers(manager).stream()
                    .filter(marker -> furnaceName.equals(marker.mapName()))
                    .toList());
            furnaceOverlay = FurnaceChanges.since(furnace, beforeMarkers);
        } catch (RuntimeException failure) {
            FurnaceChanges.since(furnace, beforeMirror).restore(furnace);
            furnaceMirror = FurnaceChanges.EMPTY;
            OvenRecipeBridge.clearReport();
            throw failure;
        }
    }

    private void clearFurnace() {
        var furnace = hooks.furnaceMap().get();
        // Undo in reverse order so mirror recovery cannot resurrect an old datapack row.
        furnaceOverlay.restore(furnace);
        furnaceOverlay = FurnaceChanges.EMPTY;
        furnaceMirror.restore(furnace);
        furnaceMirror = FurnaceChanges.EMPTY;
        OvenRecipeBridge.clearReport();
    }

    private static Set<Recipe> furnaceRows(RecipeMap furnace) {
        var rows = Collections.newSetFromMap(new IdentityHashMap<Recipe, Boolean>());
        rows.addAll(furnace.recipeRows);
        return rows;
    }

    private record FurnaceChanges(List<Recipe> added, List<Recipe> removed) {
        private static final FurnaceChanges EMPTY = new FurnaceChanges(List.of(), List.of());

        static FurnaceChanges since(RecipeMap furnace, Set<Recipe> before) {
            var after = furnaceRows(furnace);
            var added = new ArrayList<Recipe>();
            for (var recipe : after) if (!before.contains(recipe)) added.add(recipe);
            var removed = new ArrayList<Recipe>();
            for (var recipe : before) if (!after.contains(recipe)) removed.add(recipe);
            return new FurnaceChanges(added, removed);
        }

        void restore(RecipeMap furnace) {
            furnace.removeAll(added);
            for (var recipe : removed) if (!furnace.recipeRows.contains(recipe)) furnace.add(recipe);
        }
    }

    private void ensureBaseline() {
        var maps = hooks.maps().get();
        if (maps.stream().allMatch(RecipeMap::hasBaseline)) return;
        var exclude = hooks.baselineExclusions().get();
        // Maps created after the first reload still get one baseline. A captured map keeps its first snapshot.
        for (var map : maps) map.captureBaseline(exclude);
    }

    private int restoreBaselines() {
        int moved = 0;
        for (var map : hooks.maps().get()) if (map.hasBaseline()) moved += map.restoreBaseline();
        return moved;
    }

    private void invalidateLookups() {
        for (var map : hooks.maps().get()) map.invalidateLookup();
    }

    private record Marker(String id, MachineRecipeDocument addition, MachineRecipeRemovalDocument removal) {
        String mapName() {
            return addition != null ? addition.map() : removal.map();
        }
    }

    private List<Marker> markers(RecipeManager manager) {
        var markers = new ArrayList<Marker>();
        for (var entry : RecipeLookupCompat.entries(manager)) {
            var recipe = entry.recipe();
            if (recipe instanceof MachineDatapackRecipe marker)
                markers.add(new Marker(entry.id().toString(), marker.addition(), marker.removal()));
            else addProviderMarker(markers, recipe);
        }
        markers.sort(Comparator.comparing(Marker::id));
        return markers;
    }

    /** Addon recipe objects carry their own document; the registered type validates it. */
    private void addProviderMarker(List<Marker> markers, Object recipe) {
        if (!(recipe instanceof MachineRecipeDocumentProvider provider)) return;
        var type = MachineRecipeDocumentTypes.find(provider.documentType());
        if (type == null) {
            problem("unregistered document type " + provider.documentType() + " from " + provider.documentId());
            return;
        }
        try {
            Map<String, Object> json = provider.document();
            var addition = type.addition(json);
            var removal = type.removal(json);
            if ((addition == null) == (removal == null))
                throw new IllegalArgumentException("document type must return exactly one of an addition or a removal");
            markers.add(new Marker(provider.documentId(), addition, removal));
        } catch (RuntimeException failure) {
            problem(provider.documentId() + " " + failure.getMessage());
        }
    }

    private Tally applyMarkers(List<Marker> markers) {
        var tally = new Tally();
        long start = System.nanoTime();
        removeMarkers(markers, tally);
        tally.removeMillis = (System.nanoTime() - start) / 1_000_000L;
        start = System.nanoTime();
        for (var marker : markers) if (marker.addition() != null) install(marker.id(), marker.addition(), tally);
        tally.installMillis = (System.nanoTime() - start) / 1_000_000L;
        return tally;
    }

    private void install(String id, MachineRecipeDocument spec, Tally tally) {
        var map = RecipeMap.RECIPE_MAPS.get(spec.map());
        if (map == null) {
            tally.rejected++;
            problem(id + " unknown recipe map " + spec.map());
            return;
        }
        List<List<ItemStack>> slots;
        try {
            slots = itemSlots(spec.itemInputs());
            if (spec.materialInput() != null)
                slots.add(0, List.of(gregtech.engine.recipe.MaterialUnitRecipes.display(spec.materialInput())));
        } catch (IllegalArgumentException failure) {
            tally.rejected++;
            problem(id + " " + failure.getMessage());
            return;
        }
        FluidAmount[] fluidInputs;
        FluidAmount[] fluidOutputs;
        ItemStack[] outputs;
        try {
            fluidInputs = fluids(spec.fluidInputs(), true);
            fluidOutputs = fluids(spec.fluidOutputs(), false);
            outputs = outputs(spec.itemOutputs());
        } catch (IllegalArgumentException failure) {
            tally.rejected++;
            problem(id + " " + failure.getMessage());
            return;
        }
        var chances = new long[spec.itemOutputs().size()];
        for (int i = 0; i < chances.length; i++)
            chances[i] = spec.itemOutputs().get(i).chance();
        var items = new ItemStack[slots.size()];
        // A tag slot's first member is only the representative that carries the count; add() marks
        // the slot with the tag itself, so every member stays accepted instead of just this one.
        for (int i = 0; i < slots.size(); i++) items[i] = slots.get(i).get(0).copy();
        add(map, items, outputs, chances, fluidInputs, fluidOutputs, spec, tally, "datapack:" + id);
    }

    private void add(
            RecipeMap map,
            ItemStack[] items,
            ItemStack[] outputs,
            long[] chances,
            FluidAmount[] fluidInputs,
            FluidAmount[] fluidOutputs,
            MachineRecipeDocument spec,
            Tally tally,
            String source) {
        if (gregtech.engine.addon.ExclusiveOutputMaps.enabled(map)
                && !gregtech.engine.addon.ExclusiveOutputRules.isPair(
                        outputs.length, gregtech.engine.addon.ExclusiveOutputMaps.nonEmptyItems(outputs))) {
            tally.rejected++;
            problem(spec.map() + " exclusive outputs need exactly 2 item outputs: "
                    + gregtech.engine.addon.ExclusiveOutputMaps.nonEmptyItems(outputs));
            return;
        }
        var copiedOutputs = new ItemStack[outputs.length];
        for (int i = 0; i < outputs.length; i++) copiedOutputs[i] = outputs[i].copy();
        var recipe = new Recipe(
                        items,
                        copiedOutputs,
                        chances,
                        fluidInputs.clone(),
                        fluidOutputs.clone(),
                        spec.duration(),
                        gregtech.content.data.FuelRecipeMaps.storedEu(map, spec.euPerTick()),
                        spec.special())
                .withPriority(spec.priority());
        for (int i = 0; i < spec.itemInputs().size(); i++)
            if (spec.itemInputs().get(i).tag() != null)
                recipe.withItemTagInput(
                        i + (spec.materialInput() == null ? 0 : 1),
                        ResourceLocation.parse(spec.itemInputs().get(i).tag()));
        for (int i = 0; i < spec.fluidInputs().size(); i++)
            if (spec.fluidInputs().get(i).tag() != null)
                recipe.withFluidTagInput(
                        i, ResourceLocation.parse(spec.fluidInputs().get(i).tag()));
        recipe.withPresenceFluidInputs(
                java.util.stream.IntStream.range(0, spec.fluidInputs().size())
                        .filter(i -> spec.fluidInputs().get(i).amount() == 0)
                        .toArray());
        if (spec.materialInput() != null) {
            try {
                Recipe added = gregtech.engine.recipe.MachineRecipeAdapter.addMaterial(
                        map, recipe, 0, spec.materialInput(), source);
                if (added == null) {
                    tally.rejected++;
                    problem(spec.map() + " material rule was not registered");
                } else {
                    tally.added++;
                    if (spec.priority() != 0) tally.priority++;
                }
            } catch (IllegalArgumentException failure) {
                tally.rejected++;
                problem(spec.map() + " " + failure.getMessage());
            }
            return;
        }
        if (gregtech.engine.recipe.MachineRecipeAdapter.addStatic(
                        map, recipe, source, RecipeMap.Registration.DEFAULT.withLogErrors(false))
                == null) tally.rejected++;
        else {
            tally.added++;
            if (spec.priority() != 0) tally.priority++;
        }
    }

    /**
     * Applies every datapack removal marker. One map's rows are compared once against all of that
     * map's markers, in the markers' original order, so each row builds one comparison view and the
     * first matching marker keeps the attribution.
     */
    private void removeMarkers(List<Marker> markers, Tally tally) {
        var perMap = new java.util.LinkedHashMap<RecipeMap, List<MachineRecipeRemovalDocument>>();
        for (var marker : markers) {
            if (marker.removal() == null) continue;
            var map = RecipeMap.RECIPE_MAPS.get(marker.removal().map());
            if (map == null) {
                tally.rejected++;
                problem(marker.id() + " unknown recipe map " + marker.removal().map());
                continue;
            }
            perMap.computeIfAbsent(map, unused -> new ArrayList<>()).add(marker.removal());
        }
        for (var entry : perMap.entrySet()) {
            var removals = entry.getValue();
            // Expand only the input groups queried by this map's removal rules, once per row.
            boolean checkItems =
                    removals.stream().anyMatch(rule -> !rule.itemInputs().isEmpty());
            boolean checkFluids =
                    removals.stream().anyMatch(rule -> !rule.fluidInputs().isEmpty());
            var drop = new ArrayList<Recipe>();
            for (var recipe : entry.getKey().recipeRows) {
                var view = view(recipe, checkItems, checkFluids);
                for (var rule : removals)
                    if (MachineRecipeMatch.matches(rule, view, TAG_QUERY)) {
                        drop.add(recipe);
                        break;
                    }
            }
            tally.removed += gregtech.engine.recipe.MachineRecipeAdapter.remove(entry.getKey(), drop);
        }
    }

    private static boolean itemInTag(String itemId, String tagId) {
        var item = item(itemId);
        var tag = ResourceLocation.tryParse(tagId);
        return item != null && tag != null && item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, tag));
    }

    private static final MachineRecipeMatch.TagQuery TAG_QUERY = new MachineRecipeMatch.TagQuery() {
        public boolean itemInTag(String item, String tag) {
            return MachineRecipeOverlay.itemInTag(item, tag);
        }

        public boolean fluidInTag(String fluid, String tag) {
            return BuiltInRegistries.FLUID
                    .get(ResourceLocation.parse(fluid))
                    .builtInRegistryHolder()
                    .is(TagKey.create(Registries.FLUID, ResourceLocation.parse(tag)));
        }

        public boolean itemTagsOverlap(String a, String b) {
            if (a.equals(b)) return true;
            var other = TagKey.create(Registries.ITEM, ResourceLocation.parse(b));
            for (var holder :
                    BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, ResourceLocation.parse(a))))
                if (holder.is(other)) return true;
            return false;
        }

        public boolean fluidTagsOverlap(String a, String b) {
            if (a.equals(b)) return true;
            var other = TagKey.create(Registries.FLUID, ResourceLocation.parse(b));
            for (var holder :
                    BuiltInRegistries.FLUID.getTagOrEmpty(TagKey.create(Registries.FLUID, ResourceLocation.parse(a))))
                if (holder.is(other)) return true;
            return false;
        }

        public String materialItem(String material, String form) {
            try {
                return materialItemId(material, form);
            } catch (IllegalArgumentException unknown) {
                PRODUCTION.problem("removal material " + material + "/" + form + " " + unknown.getMessage());
                return null;
            }
        }
    };

    static boolean matchesRemoval(MachineRecipeRemovalDocument spec, Recipe recipe) {
        var view =
                view(recipe, !spec.itemInputs().isEmpty(), !spec.fluidInputs().isEmpty());
        return MachineRecipeMatch.matches(spec, view, TAG_QUERY);
    }

    private static <T> Input removalInput(Registry<T> registry, T representative, InputChoices<T> choices, int amount) {
        if (choices == null)
            return new Input(List.of(registry.getKey(representative).toString()), null, amount);
        var tag = choices.singleTag();
        if (tag != null) return new Input(List.of(), tag.location().toString(), amount);
        var ids = choices.members(registry).stream()
                .map(member -> registry.getKey(member).toString())
                .toList();
        return new Input(ids, null, amount);
    }

    private static MachineRecipeMatch.RecipeView view(Recipe recipe, boolean checkItems, boolean checkFluids) {
        var items = new ArrayList<Input>();
        if (checkItems)
            for (int i = 0; i < recipe.itemInputs.length; i++) {
                var stack = recipe.itemInputs[i];
                if (stack == null || stack.isEmpty()) continue;
                items.add(
                        removalInput(BuiltInRegistries.ITEM, stack.getItem(), recipe.itemChoices(i), stack.getCount()));
            }
        var fluids = new ArrayList<Input>();
        if (checkFluids)
            for (int i = 0; i < recipe.fluidInputs.length; i++) {
                var fluid = recipe.fluidInputs[i];
                if (fluid == null || fluid.isEmpty()) continue;
                int amount = recipe.isPresenceFluidInput(i) ? 0 : fluid.amountInt();
                fluids.add(removalInput(BuiltInRegistries.FLUID, fluid.fluid(), recipe.fluidChoices(i), amount));
            }
        var outputs = new ArrayList<ItemStack>();
        var chances = new ArrayList<Integer>();
        for (int i = 0; i < recipe.itemOutputs.length; i++) {
            var stack = recipe.itemOutputs[i];
            if (stack == null || stack.isEmpty()) continue;
            outputs.add(stack);
            chances.add(recipe.getOutputChance(i));
        }
        var fluidOutputs = new ArrayList<FluidAmount>();
        for (var fluid : recipe.fluidOutputs) if (fluid != null && !fluid.isEmpty()) fluidOutputs.add(fluid);
        return new MachineRecipeMatch.RecipeView() {
            public int inputItems() {
                return items.size();
            }

            public Input inputItem(int index) {
                return items.get(index);
            }

            public int inputFluids() {
                return fluids.size();
            }

            public Input inputFluid(int index) {
                return fluids.get(index);
            }

            public int outputItems() {
                return outputs.size();
            }

            public String outputItem(int index) {
                return BuiltInRegistries.ITEM
                        .getKey(outputs.get(index).getItem())
                        .toString();
            }

            public int outputItemCount(int index) {
                return outputs.get(index).getCount();
            }

            public int outputItemChance(int index) {
                return chances.get(index);
            }

            public int outputFluids() {
                return fluidOutputs.size();
            }

            public String outputFluid(int index) {
                return fluidKey(fluidOutputs.get(index));
            }

            public long outputFluidAmount(int index) {
                return fluidOutputs.get(index).amount();
            }
        };
    }

    private static List<List<ItemStack>> itemSlots(List<ItemComponent> inputs) {
        var slots = new ArrayList<List<ItemStack>>();
        for (var input : inputs) {
            if (input.material() != null) {
                slots.add(List.of(materialStack(input.material(), input.form(), input.count())));
                continue;
            }
            if (input.item() != null) {
                var item = item(input.item());
                if (item == null) throw new IllegalArgumentException("unknown item " + input.item());
                slots.add(List.of(new ItemStack(item, input.count())));
                continue;
            }
            var tagId = ResourceLocation.tryParse(input.tag());
            if (tagId == null) throw new IllegalArgumentException("bad tag " + input.tag());
            var choices = new ArrayList<ItemStack>();
            for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, tagId)))
                choices.add(new ItemStack(holder.value(), input.count()));
            if (choices.isEmpty()) throw new IllegalArgumentException("empty tag " + input.tag());
            choices.sort(Comparator.comparing(
                    stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
            slots.add(choices);
        }
        return slots;
    }

    private static ItemStack[] outputs(List<ItemResult> results) {
        var stacks = new ItemStack[results.size()];
        for (int i = 0; i < results.size(); i++) {
            var result = results.get(i);
            if (result.material() != null) {
                stacks[i] = materialStack(result.material(), result.form(), result.count());
                continue;
            }
            if (result.tag() != null) {
                stacks[i] = new ItemStack(representative(result.tag()), result.count());
                continue;
            }
            var item = item(result.item());
            if (item == null) throw new IllegalArgumentException("unknown item " + result.item());
            stacks[i] = new ItemStack(item, result.count());
        }
        return stacks;
    }

    /** The alphabetically first member is the one concrete output a tag can produce. */
    private static Item representative(String tag) {
        var tagId = ResourceLocation.tryParse(tag);
        if (tagId == null) throw new IllegalArgumentException("bad tag " + tag);
        var choices = new ArrayList<Item>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, tagId)))
            choices.add(holder.value());
        if (choices.isEmpty()) throw new IllegalArgumentException("empty tag " + tag);
        choices.sort(Comparator.comparing(
                value -> BuiltInRegistries.ITEM.getKey(value).toString()));
        return choices.get(0);
    }

    private static ItemStack materialStack(String materialId, String formName, int count) {
        var registered = GTMaterialRegistry.registeredNameIgnoringCase(materialId);
        var material = registered == null ? null : GTMaterialRegistry.get(registered);
        if (material == null || !material.isValid())
            throw new IllegalArgumentException("unknown material " + materialId);
        for (var prefix : gregtech.engine.prefix.PrefixRegistry.all()) {
            if (!prefix.getName().equalsIgnoreCase(formName)) continue;
            var stack = GTItems.getStack(prefix, material, count);
            if (!stack.isEmpty()) return stack;
        }
        for (var entry : MaterialPrefixes.all().entrySet()) {
            if (!entry.getKey().equalsIgnoreCase(formName) || !entry.getValue().isBlock()) continue;
            var stack = GTBlocks.getStack(entry.getValue().getBlockDelegate(), material);
            if (!stack.isEmpty()) return stack.copyWithCount(count);
        }
        throw new IllegalArgumentException("unknown material form " + formName + " for " + materialId);
    }

    private static String materialItemId(String materialId, String formName) {
        return BuiltInRegistries.ITEM
                .getKey(materialStack(materialId, formName, 1).getItem())
                .toString();
    }

    private static FluidAmount[] fluids(List<FluidComponent> components, boolean input) {
        var stacks = new FluidAmount[components.size()];
        for (int i = 0; i < components.size(); i++) {
            if (components.get(i).tag() != null) {
                var tag = TagKey.create(
                        Registries.FLUID,
                        ResourceLocation.parse(components.get(i).tag()));
                Fluid representative = null;
                for (var holder : BuiltInRegistries.FLUID.getTagOrEmpty(tag)) {
                    if (holder.value() == Fluids.EMPTY) continue;
                    if (representative == null
                            || BuiltInRegistries.FLUID
                                            .getKey(holder.value())
                                            .toString()
                                            .compareTo(BuiltInRegistries.FLUID
                                                    .getKey(representative)
                                                    .toString())
                                    < 0) representative = holder.value();
                }
                if (representative == null)
                    throw new IllegalArgumentException(
                            "empty fluid tag " + components.get(i).tag());
                stacks[i] = FluidAmount.of(
                        representative, Math.max(1L, components.get(i).amount()));
                continue;
            }
            var parsed = ResourceLocation.tryParse(components.get(i).fluid());
            Fluid fluid = parsed == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(parsed);
            if (fluid == null || fluid == Fluids.EMPTY)
                throw new IllegalArgumentException(
                        "unknown fluid " + components.get(i).fluid());
            stacks[i] = FluidAmount.of(
                    fluid,
                    input
                            ? Math.max(1L, components.get(i).amount())
                            : components.get(i).amount());
        }
        return stacks;
    }

    private static Item item(String id) {
        var parsed = ResourceLocation.tryParse(id);
        if (parsed == null) return null;
        var item = BuiltInRegistries.ITEM.get(parsed);
        return item == null || item == Items.AIR ? null : item;
    }

    private static String fluidKey(FluidAmount fluid) {
        return Mc.fluidId(fluid.fluid()).toString();
    }

    private void problem(String message) {
        if (logged++ < 20) LOGGER.warn("[gregtech] Machine recipe overlay {}", message);
    }

    private static final class Tally {
        private int removed;
        private int added;
        private int rejected;
        private int priority;
        private long removeMillis;
        private long installMillis;

        private void merge(Tally other) {
            removed += other.removed;
            added += other.added;
            rejected += other.rejected;
            priority += other.priority;
            removeMillis += other.removeMillis;
            installMillis += other.installMillis;
        }
    }
}
