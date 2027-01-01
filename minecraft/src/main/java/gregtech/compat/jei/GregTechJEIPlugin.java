package gregtech.compat.jei;

import gregtech.bridge.platform.LoaderHooks;
import gregtech.bridge.platform.Mc;
import gregtech.client.MachineRecipeClient;
import gregtech.client.RecipeViewerRefresh;
import gregtech.client.gui.CreativeFluidTankScreen;
import gregtech.client.gui.MachineContainerScreen;
import gregtech.client.gui.RecipeViewerNavigation;
import gregtech.compat.common.CraftingTableDisplay;
import gregtech.compat.common.MaterialAtlas;
import gregtech.compat.common.MaterialUnitSources;
import gregtech.compat.common.MoldChiselDisplay;
import gregtech.compat.common.RecipeMachines;
import gregtech.compat.common.RecipeViewerIcons;
import gregtech.compat.common.WorkstationGroup;
import gregtech.compat.dynamic.DynamicLookupRegistry;
import gregtech.compat.dynamic.DynamicViewerFamilies;
import gregtech.compat.dynamic.ViewerSubtypeSpecs;
import gregtech.content.item.CatalogVisibility;
import gregtech.content.loot.LootViewerData;
import gregtech.content.recipe.MachineRecipeOverlay;
import gregtech.content.recipe.ToolAssemblyCatalog;
import gregtech.content.worldgen.OreGenerationSummary;
import gregtech.content.worldgen.OreSourceCatalog;
import gregtech.engine.fluid.FluidContainerDisplayBinding;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * JEI integration for GT6: one generic {@link RecipeMapCategory} per {@link RecipeMap}
 * that contains recipes, populated from the map's recipe list.
 *
 * <p>Fluid lookups use JEI's native fluid ingredients. Empty, water, and lava creative fluid tanks
 * are listed together in the fluid containers tab and viewer sidebars; all other fluids are
 * configured via drag-and-drop.</p>
 */
@JeiPlugin
public final class GregTechJEIPlugin implements IModPlugin {
    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        this.runtime = runtime;
        active = this;
        RecipeViewerNavigation.registerJei(map -> {
            if (!categories.containsKey(map)) return false;
            runtime.getRecipesGui().showTypes(List.of(RecipeMapCategory.recipeType(map)));
            return true;
        });
        if (!waitingForTags) applyVisibility();
    }

    private void applyVisibility() {
        removeHiddenIngredients(runtime.getIngredientManager());
        if (!LoaderHooks.isModLoaded("emi")) {
            DynamicViewerFamilies.ensureRegistered();
            var level = Minecraft.getInstance().level;
            var recipeManager = level == null ? null : level.getRecipeManager();
            JeiBridge.hideCraftingRecipes(
                    runtime.getRecipeManager(),
                    id -> DynamicLookupRegistry.global().hidesNativeRecipeInJei(id, recipeManager));
        }
    }

    static void removeHiddenIngredients(mezz.jei.api.runtime.IIngredientManager ingredients) {
        var hidden = ingredients.getAllIngredients(VanillaTypes.ITEM_STACK).stream()
                .filter(stack -> (gregtech.engine.fluid.CreativeFluidTankData.hasFluid(stack)
                                && !gregtech.engine.fluid.CreativeFluidTankData.isDefaultCatalogTank(stack))
                        || (stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric
                                && !electric.hasHead(stack)
                                && !gregtech.content.tool.ElectricToolAssembly.isCanonicalChassisItem(electric))
                        || !CatalogVisibility.visible(stack))
                .toList();
        if (!hidden.isEmpty()) {
            ingredients.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, hidden);
        }
    }

    @Override
    public void onRuntimeUnavailable() {
        if (active == this) active = null;
        runtime = null;
        waitingForTags = false;
        atlasPages.forEach(Pages::clear);
        RecipeViewerNavigation.clearJei();
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGenericGuiContainerHandler(
                MachineContainerScreen.class, new IGuiContainerHandler<MachineContainerScreen<?>>() {
                    @Override
                    public List<Rect2i> getGuiExtraAreas(MachineContainerScreen<?> screen) {
                        var tab = screen.titleBounds();
                        return tab.getWidth() > 0 ? List.of(tab) : List.of();
                    }
                });
        registration.addGhostIngredientHandler(CreativeFluidTankScreen.class, new CreativeTankJeiGhostHandler());
    }

    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        ToolCraftingDisplay.register(registration);
    }

    /** Categories created in {@link #registerCategories}, reused in {@link #registerRecipes}. */
    private final Map<RecipeMap, RecipeMapCategory> categories = new LinkedHashMap<>();

    private static volatile GregTechJEIPlugin active;
    private IJeiRuntime runtime;
    private final Map<RecipeMap, List<Recipe>> shownRows = new LinkedHashMap<>();
    private final Map<RecipeMap, Set<Recipe>> knownRows = new LinkedHashMap<>();

    record AtlasKey(OreGenerationSummary summary, OreSourceCatalog catalog) {}

    private final List<Pages<AtlasKey, ?>> atlasPages = List.of(
            new Pages<>(WorldgenInfoCategories.VEIN_TYPE, key -> WorldgenInfoCategories.buildVeins(key.summary())),
            new Pages<>(
                    WorldgenInfoCategories.SMALL_ORE_TYPE, key -> WorldgenInfoCategories.buildSmallOres(key.summary())),
            new Pages<>(
                    WorldgenInfoCategories.BEDROCK_TYPE,
                    key -> WorldgenInfoCategories.buildBedrockOres(key.summary())));

    /** JEI retains hidden recipes. Reuse registered instances when a server returns to an earlier configuration. */
    static final class Pages<K, T> {
        private final RecipeType<T> type;
        private final Function<K, List<T>> build;
        private final Map<K, List<T>> registered = new HashMap<>();
        private List<T> visible = List.of();

        Pages(RecipeType<T> type, Function<K, List<T>> build) {
            this.type = type;
            this.build = build;
        }

        void clear() {
            registered.clear();
            visible = List.of();
        }

        void register(IRecipeRegistration registration, K key) {
            register(registration::addRecipes, key);
        }

        void register(BiConsumer<RecipeType<T>, List<T>> add, K key) {
            clear();
            visible = build.apply(key);
            registered.put(key, visible);
            add.accept(type, visible);
        }

        void show(IRecipeManager manager, K key) {
            show(manager::hideRecipes, manager::unhideRecipes, manager::addRecipes, key);
        }

        void show(
                BiConsumer<RecipeType<T>, List<T>> hide,
                BiConsumer<RecipeType<T>, List<T>> unhide,
                BiConsumer<RecipeType<T>, List<T>> add,
                K key) {
            List<T> next = registered.get(key);
            if (next == visible) return;
            boolean known = next != null;
            if (!known) next = build.apply(key);
            hide.accept(type, visible);
            if (known) {
                unhide.accept(type, next);
            } else {
                add.accept(type, next);
                registered.put(key, next);
            }
            visible = next;
        }
    }

    private static boolean refreshPages() {
        var plugin = active;
        if (plugin == null || plugin.runtime == null) return false;
        var build = RecipeViewerRefresh.beginBuild();
        var manager = plugin.runtime.getRecipeManager();
        var atlasKey = new AtlasKey(build.summary(), build.catalog());
        for (var pages : plugin.atlasPages) pages.show(manager, atlasKey);
        RecipeViewerRefresh.finishBuild(build, GregTechJEIPlugin::refreshPages);
        return true;
    }

    @Override
    public void registerAdvanced(mezz.jei.api.registration.IAdvancedRegistration registration) {
        for (var kind : MaterialAtlas.Kind.values()) {
            registration.addTypedRecipeManagerPlugin(
                    AtlasCategory.type(kind), new AtlasVariantLookup(kind, () -> atlas));
        }
        if (!LoaderHooks.isModLoaded("emi")) {
            DynamicViewerFamilies.ensureRegistered();
            UnifiedDynamicJeiPlugin.registerPlugin(registration);
        }
    }

    private final java.util.Set<MaterialAtlas.Page> knownOrePages = new java.util.LinkedHashSet<>();
    private MaterialAtlas atlas;

    private boolean waitingForTags;

    /** Forge can start JEI from the recipe event before the first play-state tag packet. */
    public static void overlayChanged() {
        var plugin = active;
        if (plugin == null || !plugin.waitingForTags || plugin.runtime == null) return;
        plugin.waitingForTags = false;
        plugin.registerMaterialRecipes(plugin.runtime.getRecipeManager()::addRecipes);
        plugin.applyVisibility();
    }

    /** Replace old machine rows when an overlay has fallen back to its baseline. */
    public static void overlayFailed() {
        var plugin = active;
        if (plugin != null && plugin.waitingForTags) {
            overlayChanged();
            return;
        }
        long generation = MachineRecipeOverlay.generation();
        if (plugin == null) return;
        Minecraft.getInstance().execute(() -> {
            if (active != plugin || plugin.runtime == null || generation != MachineRecipeOverlay.generation()) return;
            var manager = plugin.runtime.getRecipeManager();
            if (plugin.atlas == null) return;
            plugin.atlas.clearMachineRecipes();
            for (var entry : plugin.shownRows.entrySet()) {
                var map = entry.getKey();
                var category = plugin.categories.get(map);
                var type = category.getRecipeType();
                List<Recipe> now = new ArrayList<>();
                map.visitDisplayRows((row, index) -> {
                    now.add(row);
                    plugin.atlas.accept(map, row, index);
                });
                var removed = new ArrayList<>(entry.getValue());
                removed.removeAll(new HashSet<>(now));
                manager.hideRecipes(type, removed);
                var known = plugin.knownRows.get(map);
                var added = now.stream().filter(row -> !known.contains(row)).toList();
                if (!added.isEmpty()) category.indexRecipes(() -> manager.addRecipes(type, added));
                manager.unhideRecipes(type, now);
                known.addAll(now);
                entry.setValue(now);
            }
            var type = AtlasCategory.type(MaterialAtlas.Kind.ORE);
            var pages = plugin.atlas.pages(MaterialAtlas.Kind.ORE);
            var current = java.util.Set.copyOf(pages);
            // JEI indexes ingredients at registration. Hide or restore the original indexed page.
            manager.hideRecipes(
                    type,
                    plugin.knownOrePages.stream()
                            .filter(p -> !current.contains(p))
                            .toList());
            manager.unhideRecipes(
                    type,
                    plugin.knownOrePages.stream().filter(current::contains).toList());
            var added = pages.stream()
                    .filter(p -> !plugin.knownOrePages.contains(p))
                    .toList();
            if (!added.isEmpty()) manager.addRecipes(type, added);
            plugin.knownOrePages.addAll(added);
        });
    }

    private Map<RecipeMap, List<WorkstationGroup>> machines = Map.of();

    @Override
    public ResourceLocation getPluginUid() {
        return Mc.gregtechId("jei_plugin");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        categories.clear();
        waitingForTags = MachineRecipeClient.waitingForTags() && !LoaderHooks.isModLoaded("emi");
        DynamicViewerFamilies.ensureRegistered();
        var dynamicRegistry = DynamicLookupRegistry.global();
        machines = RecipeMachines.collectGroups();
        IGuiHelper guiHelper = registration.getJeiHelpers().getGuiHelper();
        for (var family : MaterialUnitCategory.FAMILIES)
            registration.addRecipeCategories(new MaterialUnitCategory(guiHelper, family));
        for (RecipeMap map : RecipeMap.RECIPE_MAP_LIST) {
            if (!map.viewerAllowed
                    || !waitingForTags
                            && map.recipeRows.stream().noneMatch(recipe -> recipe.enabled && !recipe.hidden)
                            && !map.hasDynamicEnumeration()
                            && !dynamicRegistry.hasMachineFamilies(map)) continue;
            var category = new RecipeMapCategory(guiHelper, map, iconFor(map));
            registration.addRecipeCategories(category);
            categories.put(map, category);
        }
        registration.addRecipeCategories(
                new LootInfoCategories.Category(guiHelper, false), new LootInfoCategories.Category(guiHelper, true));
        registration.addRecipeCategories(new MoldChiselCategory(guiHelper));
        registration.addRecipeCategories(
                new WorldgenInfoCategories.VeinCategory(guiHelper),
                new WorldgenInfoCategories.SmallOreCategory(guiHelper),
                new WorldgenInfoCategories.BedrockCategory(guiHelper));
        for (var kind : gregtech.compat.common.MaterialAtlas.Kind.values())
            registration.addRecipeCategories(new AtlasCategory(guiHelper, kind, () -> runtime));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (var group : MoldChiselDisplay.moldGroups()) addCatalyst(registration, MoldChiselCategory.TYPE, group);
        for (var group : CraftingTableDisplay.tableGroups()) addCatalyst(registration, RecipeTypes.CRAFTING, group);
        machines.forEach((map, groups) -> {
            if (!categories.containsKey(map)) return;
            var type = RecipeMapCategory.recipeType(map);
            for (var group : groups) addCatalyst(registration, type, group);
        });
    }

    private static void addCatalyst(
            IRecipeCatalystRegistration registration, RecipeType<?> type, WorkstationGroup group) {
        if (!group.isCycling()) {
            registration.addRecipeCatalyst(group.representative(), type);
            return;
        }
        List<ItemStack> stacks = group.stacks();
        registration.addRecipeCatalyst(type, acceptor -> acceptor.addItemStacks(stacks));
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        UnifiedDynamicJeiPlugin.registerTransferHandlers(registration);
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        for (var entry : ViewerSubtypeSpecs.allEntries()) {
            registration.registerSubtypeInterpreter(entry.item(), (stack, context) -> entry.key(stack));
        }
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        atlas = null;
        knownOrePages.clear();
        shownRows.clear();
        knownRows.clear();
        FluidContainerDisplayBinding.invalidate();
        DynamicLookupRegistry.global().invalidateCaches();
        long started = System.nanoTime();
        int shown = 0;
        try {
            // EMI registers its own pages and otherwise imports a second copy through the JEI bridge.
            if (LoaderHooks.isModLoaded("emi")) return;
            registration.addRecipes(LootInfoCategories.LOOT, LootViewerData.lootGroups());
            registration.addRecipes(LootInfoCategories.MOBS, LootViewerData.mobGroups());
            var build = RecipeViewerRefresh.beginBuild();
            var atlasKey = new AtlasKey(build.summary(), build.catalog());
            for (var pages : atlasPages) pages.register(registration, atlasKey);
            RecipeViewerRefresh.finishBuild(build, GregTechJEIPlugin::refreshPages);
            if (!waitingForTags) shown = registerMaterialRecipes(registration::addRecipes);
        } finally {
            if (Integer.getInteger("gregtech.materialScale", 0) > 0) {
                Runtime runtime = Runtime.getRuntime();
                Mc.logger()
                        .info(
                                "JEI_SCALE recipes {} ms {} items {} heapMb {}",
                                shown,
                                (System.nanoTime() - started) / 1_000_000L,
                                Mc.itemStream().count(),
                                (runtime.totalMemory() - runtime.freeMemory()) / 1_048_576L);
            }
        }
    }

    @FunctionalInterface
    private interface RecipeSink {
        <T> void addRecipes(RecipeType<T> type, List<T> rows);
    }

    private int registerMaterialRecipes(RecipeSink registration) {
        int shown = 0;
        var level = Minecraft.getInstance().level;
        var recipeManager = level == null ? null : level.getRecipeManager();
        var activeAssemblies = ToolAssemblyCatalog.build().stream()
                .filter(row -> gregtech.compat.dynamic.crafting.families.ManualToolCraftingFamily.isRowActive(
                        row, recipeManager))
                .toList();
        atlas = new MaterialAtlas(activeAssemblies, machines);
        registration.addRecipes(MoldChiselCategory.TYPE, MoldChiselDisplay.recipes());
        var unitSources = MaterialUnitSources.entries();
        for (var family : MaterialUnitCategory.FAMILIES)
            registration.addRecipes(MaterialUnitCategory.type(family), MaterialUnitCategory.pages(family, unitSources));
        for (Map.Entry<RecipeMap, RecipeMapCategory> entry : categories.entrySet()) {
            List<Recipe> recipes = new ArrayList<>();
            entry.getKey().visitDisplayRows((row, index) -> {
                recipes.add(row);
                atlas.accept(entry.getKey(), row, index);
            });
            shownRows.put(entry.getKey(), List.copyOf(recipes));
            var known = Collections.newSetFromMap(new IdentityHashMap<Recipe, Boolean>());
            known.addAll(recipes);
            knownRows.put(entry.getKey(), known);
            if (!recipes.isEmpty()) {
                var category = entry.getValue();
                category.fitRecipes(recipes);
                category.indexRecipes(() -> registration.addRecipes(category.getRecipeType(), recipes));
                shown += recipes.size();
            }
        }
        for (var kind : MaterialAtlas.Kind.values()) {
            var pages = atlas.pages(kind);
            registration.addRecipes(AtlasCategory.type(kind), pages);
            if (kind == MaterialAtlas.Kind.ORE) knownOrePages.addAll(pages);
        }
        return shown;
    }

    /** Prefer the machine itself; fall back to a recipe output for maps without a registered machine. */
    private ItemStack iconFor(RecipeMap map) {
        return RecipeViewerIcons.category(map, machines);
    }
}
