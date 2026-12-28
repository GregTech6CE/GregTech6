package gregtech.compat.emi;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiInitRegistry;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiPatternCraftingRecipe;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.client.gui.MachineContainerScreen;
import gregtech.client.gui.RecipeViewerNavigation;
import gregtech.compat.common.CraftingTableDisplay;
import gregtech.compat.common.RecipeMachines;
import gregtech.compat.common.RecipeViewerIcons;
import gregtech.compat.common.WorkstationGroup;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.DynamicViewerFamilies;
import gregtech.compat.common.dynamic.ViewerSubtypeSpecs;
import gregtech.content.book.GTBooks;
import gregtech.content.item.CatalogVisibility;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.GuideBookCraftingRecipe;
import gregtech.content.registry.GTMenuTypes;
import gregtech.content.worldgen.OreGenerationSummary;
import gregtech.engine.fluid.FluidContainerDisplayBinding;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Native EMI integration: machine maps are independent of the vanilla RecipeManager and JEI. */
@EmiEntrypoint
public final class GregTechEMIPlugin implements EmiPlugin {
    private static int overlayGeneration;

    @Override
    public void initialize(EmiInitRegistry registry) {
        registry.addIngredientSerializer(FluidDisplayEmiStack.class, new FluidDisplayEmiStack.Serializer());
        registry.addIngredientSerializer(NativeFluidEmiStack.class, new NativeFluidEmiStack.Serializer());
    }

    /** The client overlay calls this before EMI re-registers, so this pass reads the live maps. */
    public static void overlayChanged() {
        overlayGeneration++;
    }

    public static int overlayGeneration() {
        return overlayGeneration;
    }

    @Override
    public void register(EmiRegistry registry) {
        RecipeViewerNavigation.registerEmi(map -> {
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", map.internalName.toLowerCase(Locale.ROOT));
            var manager = EmiApi.getRecipeManager();
            for (var category : manager.getCategories()) {
                if (id.equals(category.getId()) && !manager.getRecipes(category).isEmpty()) {
                    EmiApi.displayRecipeCategory(category);
                    return true;
                }
            }
            return false;
        });
        registry.addGenericExclusionArea((screen, areas) -> {
            if (screen instanceof MachineContainerScreen<?> machine) {
                var tab = machine.titleBounds();
                if (tab.getWidth() > 0)
                    areas.accept(new Bounds(tab.getX(), tab.getY(), tab.getWidth(), tab.getHeight()));
            }
        });
        FluidContainerDisplayBinding.invalidate();
        FluidScreenStackProvider.register(registry);
        VesselCraftingEmiRecipe.register(registry);
        registerGuideBookRecipe(registry);
        DynamicFillTransferHandler.register(registry);
        registry.addRecipeHandler(GTMenuTypes.ADVANCED_CRAFTING.get(), new AdvancedCraftingEmiHandler());
        DynamicViewerFamilies.ensureRegistered();
        var dynamicRegistry = DynamicLookupRegistry.global();
        dynamicRegistry.invalidateCaches();
        VesselEmiFocusLookup.install(dynamicRegistry);
        EmiDynamicLookupBridge.clearLastOutputRecipes();
        var manager = registry.getRecipeManager();
        var level = net.minecraft.client.Minecraft.getInstance().level;
        var registries = DynamicLookupRegistry.nonNullRegistries(level == null ? null : level.registryAccess());
        var allAssemblies = gregtech.content.recipe.ToolAssemblyCatalog.build();
        var activeAssemblies = allAssemblies.stream()
                .filter(row -> gregtech.compat.common.dynamic.families.ManualToolRecipeFamily.isRowActive(row, manager))
                .toList();
        for (var family : dynamicRegistry.families()) {
            var specs = family instanceof gregtech.compat.common.dynamic.families.ManualToolRecipeFamily manual
                    ? manual.staticEmiSpecs(manager, activeAssemblies)
                    : family.staticEmiSpecs(manager, registries);
            for (var spec : specs) {
                registry.addRecipe(UnifiedCraftingEmiRecipe.staticSummary(spec));
            }
        }
        registry.removeRecipes(recipe -> {
            if (recipe instanceof UnifiedCraftingEmiRecipe) return false;
            return dynamicRegistry.hidesNativeRecipe(recipe.getId(), manager);
        });
        for (var group : CraftingTableDisplay.tableGroups())
            addWorkstation(registry, VanillaEmiRecipeCategories.CRAFTING, group);
        EmiCatalogRepair.apply(registry);
        // Native fluid proxies carry a creative payload only in cheat mode; never filter them out.
        var genericDisplay = gregtech.content.registry.GTFluidItems.generic();
        var lavaDisplay = Mc.item(Mc.gregtechId("fluid_item_lava"));
        registry.removeEmiStacks(stack -> {
            if (stack instanceof NativeFluidEmiStack) return false;
            var item = stack.getItemStack();
            if (item.getItem() instanceof ElectricToolItem electric && !electric.hasHead(item)) {
                if (!gregtech.content.tool.ElectricToolAssembly.isCanonicalChassisItem(electric)) return true;
            }
            return item.getItem() == genericDisplay
                    || item.getItem() == lavaDisplay
                    || !CatalogVisibility.visible(item);
        });
        // EMI synthesizes crafting-grid, anvil, and grindstone entries from TieredItem /
        // canBeDepleted(), bypassing ToolRepairGuard and isValidRepairItem().
        registry.removeRecipes(GregTechEMIPlugin::isBlockedVanillaToolRecipe);
        var candidates = new EmiItemCandidates();
        for (var entry : ViewerSubtypeSpecs.allEntries()) {
            registry.setDefaultComparison(
                    entry.item(), Comparison.compareData(stack -> entry.key(stack.getItemStack())));
        }
        var machines = RecipeMachines.collectGroups();
        var materialAtlas = new gregtech.compat.common.MaterialAtlas(activeAssemblies, machines);
        MoldChiselEmiRecipe.register(registry);
        LootEmiRecipe.register(registry);
        WorldgenEmiRecipe.register(registry, OreGenerationSummary.current());
        var unitPages = MaterialUnitEmiRecipe.register(registry, candidates);
        var ingredients = new MachineEmiIngredients(candidates, unitPages);
        long started = System.nanoTime();
        int rows = 0, categories = 0;
        // Reinstalled below with this reload's category; drop the previous reload's instance first.
        dynamicRegistry.unregisterCategoryLookup(ArcWelderEmiFocusLookup.LOOKUP_ID);
        for (RecipeMap map : RecipeMap.RECIPE_MAP_LIST) {
            boolean arcWelder = map == gregtech.content.data.MachineRecipeMaps.ArcWelder;
            if (!map.viewerAllowed
                    || map.recipeRows.stream().noneMatch(r -> r.enabled && !r.hidden)
                            && !map.hasDynamicEnumeration()
                            && !arcWelder) continue;
            var workstations = machines.getOrDefault(map, List.of());
            ItemStack icon = RecipeViewerIcons.category(map, machines);
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", map.internalName.toLowerCase(Locale.ROOT));
            var category = new EmiRecipeCategory(id, EmiStack.of(icon)) {
                @Override
                public Component getName() {
                    return Component.translatableWithFallback(map.internalName, map.displayName);
                }
            };
            registry.addCategory(category);
            for (var group : workstations) addWorkstation(registry, category, group);
            int before = rows;
            long mapStarted = System.nanoTime();
            Mc.logger().debug("[gregtech] EMI registering {}", map.internalName);
            rows += map.visitDisplayRows((recipe, recipeIndex) -> {
                materialAtlas.accept(map, recipe, recipeIndex);
                registry.addRecipe(new MachineEmiRecipe(
                        category,
                        map,
                        recipe,
                        // EMI reserves leading '/' for recipes outside vanilla RecipeManager.
                        gregtech.compat.common.MaterialAtlas.machineId(map, recipeIndex),
                        ingredients));
            });
            if (arcWelder) {
                rows += ArcWelderEmiRecipe.register(registry, category, ingredients);
                ArcWelderEmiFocusLookup.install(dynamicRegistry, category, ingredients);
            }
            categories++;
            if (rows - before >= 1000)
                Mc.logger()
                        .info(
                                "[gregtech] EMI registered {} recipes for {} in {} ms",
                                rows - before,
                                map.internalName,
                                (System.nanoTime() - mapStarted) / 1_000_000);
        }
        AtlasEmiRecipe.register(registry, materialAtlas);
        AtlasEmiFocusLookup.install(dynamicRegistry, materialAtlas);
        candidates.finish();
        Mc.logger()
                .info(
                        "[gregtech] EMI registered {} machine recipes in {} categories in {} ms (overlay {})",
                        rows,
                        categories,
                        (System.nanoTime() - started) / 1_000_000,
                        overlayGeneration);
        if (Integer.getInteger("gregtech.materialScale", 0) > 0) {
            Runtime runtime = Runtime.getRuntime();
            Mc.logger()
                    .info(
                            "EMI_SCALE recipes {} ms {} items {} heapMb {}",
                            rows,
                            (System.nanoTime() - started) / 1_000_000L,
                            Mc.itemStream().count(),
                            (runtime.totalMemory() - runtime.freeMemory()) / 1_048_576L);
        }
    }

    /** Register one sidebar workstation slot, cycling same-family variants in place. */
    static void addWorkstation(EmiRegistry registry, EmiRecipeCategory category, WorkstationGroup group) {
        if (!group.isCycling()) {
            registry.addWorkstation(category, EmiStack.of(group.representative()));
            return;
        }
        List<EmiIngredient> variants =
                group.stacks().stream().<EmiIngredient>map(EmiStack::of).toList();
        registry.addWorkstation(category, EmiIngredient.of(variants));
    }

    private static void registerGuideBookRecipe(EmiRegistry registry) {
        var manager = registry.getRecipeManager();
        if (manager == null
                || !(RecipeLookupCompat.byKey(manager, GuideBookCraftingRecipe.RECIPE_ID)
                        instanceof GuideBookCraftingRecipe)) return;
        List<ItemStack> rocks = GuideBookCraftingRecipe.displayRocks();
        if (rocks.isEmpty()) return;
        var backing = EmiDynamicSupport.guideBookBacking(rocks, GTBooks.guideStack());
        List<EmiStack> rockStacks = rocks.stream().map(EmiStack::of).toList();
        EmiIngredient rockIngredient = EmiIngredient.of(rockStacks);
        registry.addRecipe(
                new EmiBridge.BackingCraftingRecipe(
                        List.of(EmiStack.of(Items.BOOK), rockIngredient),
                        EmiStack.of(GTBooks.guideStack()),
                        Mc.gregtechId("/guide_book"),
                        true,
                        null) {
                    @Override
                    protected RecipeLookupCompat.CraftingEntry resolveBacking() {
                        return backing;
                    }

                    @Override
                    public void addWidgets(WidgetHolder widgets) {
                        widgets.addTexture(EmiTexture.EMPTY_ARROW, 60, 18);
                        widgets.addTexture(EmiTexture.SHAPELESS, 97, 0);
                        widgets.addSlot(input.get(0), 0, 0);
                        // ListEmiIngredient is @ApiStatus.Internal (omitted from EMI's :api jar), and
                        // EmiIngredient.of folds rockGt into #gt6ce:rock_gt's static TagEmiIngredient.
                        // Keep rockIngredient for indexing, recipe tree, and auto-fill; cycle only the icon.
                        widgets.add(new SlotWidget(rockIngredient, 18, 0) {
                            @Override
                            public void drawStack(GuiGraphics draw, int mouseX, int mouseY, float delta) {
                                int index = (int)
                                        Math.floorMod(System.currentTimeMillis() / 1000L, (long) rockStacks.size());
                                rockStacks.get(index).render(draw, x + 1, y + 1, delta, EmiIngredient.RENDER_ICON);
                                stack.render(draw, x + 1, y + 1, delta, ~EmiIngredient.RENDER_ICON);
                            }
                        });
                        for (int i = 2; i < 9; i++) {
                            widgets.addSlot(EmiStack.EMPTY, i % 3 * 18, i / 3 * 18);
                        }
                        widgets.addSlot(output, 92, 14).large(true).recipeContext(this);
                    }
                });
    }

    /**
     * Match EMI's synthesized crafting-repair, anvil-repair, and grindstone recipes for GT tools
     * (and material-enchanted ammunition on grindstones) through public EMI APIs.
     */
    static boolean isBlockedVanillaToolRecipe(EmiRecipe recipe) {
        var category = recipe.getCategory();
        boolean patternRepair = recipe instanceof EmiPatternCraftingRecipe;
        boolean anvilRepair = VanillaEmiRecipeCategories.ANVIL_REPAIRING.equals(category);
        boolean grinding = VanillaEmiRecipeCategories.GRINDING.equals(category);
        if (!patternRepair && !anvilRepair && !grinding) return false;
        var outputs = recipe.getOutputs();
        var stacks = new ArrayList<ItemStack>(outputs.size());
        for (EmiStack stack : outputs) {
            stacks.add(stack.getItemStack());
        }
        return EmiDynamicSupport.isBlockedVanillaToolRecipe(
                recipe.getId(), patternRepair, anvilRepair, grinding, stacks);
    }
}
