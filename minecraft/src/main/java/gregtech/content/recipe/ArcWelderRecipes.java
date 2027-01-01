package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.bridge.stack.StackData;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.SelectorTagItem;
import gregtech.content.recipe.ArcWeldingRules.GasRoute;
import gregtech.content.recipe.WelderFamilyRecipeRows.Row;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

/**
 * EU Arc Welder (LV–IV) dynamic recipe family, aggregated EMI/JEI viewer templates, explicit
 * non-dense multiblock wall recipes, and LV-accessible calcite calcination in the HU Dryer.
 *
 * <p>Generic material-derived welds (multi-plates, machine casings, pipes, and allowed
 * {@link WelderFamilyRecipeRows}) resolve on demand via {@link RecipeMap#dynamicRecipes} with
 * O(1) caching and 9-slot cross-stack aggregation so start-up registration stays compact instead
 * of expanding thousands of static rows. Rotors, dense multiblock walls, and ultra-refractory
 * metals ({@code >= 3000 K}) remain strictly exclusive to the LU Laser Welder
 * ({@link MachineRecipeMaps#Welder}).</p>
 */
public final class ArcWelderRecipes {
    /** Largest single CO2 weld demand (dense machine casing: 56 U * 25 mB/U). */
    private static final long MAX_CO2_MB = ArcWeldingRules.gasAmountMb(56L * GTValues.U, GasRoute.CO2);
    /** Largest single inert gas weld demand (dense machine casing: 56 U * 10 mB/U). */
    private static final long MAX_INERT_MB = ArcWeldingRules.gasAmountMb(56L * GTValues.U, GasRoute.INERT);

    private static final Set<MaterialPrefix> ADMITTED_PREFIXES = Set.of(
            MaterialPrefix.plate,
            MaterialPrefix.plateDouble,
            MaterialPrefix.plateQuadruple,
            MaterialPrefix.plateDense,
            MaterialPrefix.plateCurved,
            MaterialPrefix.ingot,
            MaterialPrefix.itemCasing,
            MaterialPrefix.bolt,
            MaterialPrefix.stick,
            MaterialPrefix.stickLong);

    private static final Set<Integer> ADMITTED_CIRCUITS = Set.of(1, 2, 3, 4, 5, 8, 9, 10);

    private static final List<Row> SINGLE_INPUT_ROWS = buildSingleInputRows();

    private record SingleKey(long revision, Item item, int circuit, GasRoute gas) {}

    private record CasingKey(long revision, Item plateItem, Item rodItem, GasRoute gas) {}

    /** One concrete material instance inside an aggregated deterministic viewer template. */
    public record TemplateVariant(GTMaterial material, Recipe recipe) {}

    /** Aggregated deterministic template (e.g. {@code plate x2 + tag 2 -> plateDouble} with CO2). */
    public record ViewerTemplate(String id, GasRoute gas, List<TemplateVariant> variants) {}

    private static final Map<SingleKey, Optional<Recipe>> SINGLE_CACHE = new ConcurrentHashMap<>();
    private static final Map<CasingKey, Optional<Recipe>> CASING_CACHE = new ConcurrentHashMap<>();
    private static volatile @Nullable Fluid cachedCo2Fluid;
    private static volatile @Nullable List<ViewerTemplate> cachedViewerTemplates;
    private static volatile @Nullable List<Recipe> cachedRepresentativeRecipes;
    private static boolean registered;

    private ArcWelderRecipes() {}

    private static List<Row> buildSingleInputRows() {
        var rows = new ArrayList<Row>(ArcWeldingRules.MULTI_PLATE_ROWS);
        for (Row row : WelderFamilyRecipeRows.ROWS) {
            if (ArcWeldingRules.allowsWelderRow(row) && row.second() == null) {
                rows.add(row);
            }
        }
        return List.copyOf(rows);
    }

    static void invalidateMaterials() {
        SINGLE_CACHE.clear();
        CASING_CACHE.clear();
        cachedCo2Fluid = null;
        cachedViewerTemplates = null;
        cachedRepresentativeRecipes = null;
    }

    /**
     * Installs dynamic Arc Welder resolution, registers explicit non-dense structural wall recipes,
     * and adds calcite calcination to the HU Dryer.
     */
    public static int register() {
        if (registered) throw new IllegalStateException("Arc welder recipes registered twice");
        registered = true;
        invalidateMaterials();
        MachineRecipeMaps.ArcWelder.dynamicRecipes(ArcWelderRecipes::find);
        MachineRecipeMaps.ArcWelder.dynamicInputAdmission(ArcWelderRecipes::admitsItem);
        MachineRecipeMaps.ArcWelder.dynamicFluidAdmission(ArcWelderRecipes::fluidMinTankSize);

        int count = 0;
        count += registerNonDenseWalls();
        count += registerCalciteCalcination();
        return count;
    }

    /**
     * Runtime dynamic lookup across all 9 input slots with cross-stack item count aggregation and
     * O(1) recipe caching. Supports >64 buffered stacks, IV 16x parallel multi-slot inputs, extra
     * unrelated items in other slots, and dual-fluid volume fallback (inert preferred when volume
     * satisfies the recipe, otherwise CO2).
     */
    static @Nullable Recipe find(List<ItemStack> items, List<FluidAmount> fluids) {
        if (items == null || items.isEmpty() || fluids == null || fluids.isEmpty()) return null;

        long inertAvailable = 0L;
        long co2Available = 0L;
        for (FluidAmount fluid : fluids) {
            if (fluid == null || fluid.isEmpty()) continue;
            GasRoute route = gasRouteFor(fluid.fluid());
            if (route == GasRoute.INERT) inertAvailable += fluid.amount();
            else if (route == GasRoute.CO2) co2Available += fluid.amount();
        }
        if (inertAvailable <= 0L && co2Available <= 0L) return null;

        var circuits = new LinkedHashSet<Integer>();
        // Keep unlike stack data in separate batches. Only bare inputs may share the Item cache.
        record Key(Item item, Object data) {}
        record Batch(ItemStack stack, long count) {}
        var itemCounts = new LinkedHashMap<Key, Batch>();
        for (ItemStack stack : items) {
            if (stack == null || stack.isEmpty()) continue;
            int cfg = selectorConfig(stack);
            if (cfg >= 0) {
                circuits.add(cfg);
            } else if (MaterialEquivalence.processingForm(stack) != null) {
                var key = new Key(stack.getItem(), StackData.dataKey(stack));
                itemCounts.merge(
                        key, new Batch(stack, stack.getCount()), (a, b) -> new Batch(a.stack(), a.count() + b.count()));
            }
        }
        if (itemCounts.isEmpty()) return null;

        // 1) Single-input + programming circuit recipes (multi-plates, pipes, welder family).
        if (!circuits.isEmpty()) {
            for (var entry : itemCounts.values()) {
                ItemStack item = entry.stack();
                long available = entry.count();
                for (int circuit : circuits) {
                    Recipe matched = pickByGas(
                            inertAvailable,
                            co2Available,
                            gas -> resolveSingleCached(item, circuit, gas),
                            recipe -> recipe.itemInputs.length > 0 && available >= recipe.itemInputs[0].getCount());
                    if (matched != null) return matched;
                }
            }
        }

        // 2) Two-item machine casing recipes (6x plate grade + 2x stickLong or 4x stick).
        if (itemCounts.size() >= 2) {
            for (var plateEntry : itemCounts.values()) {
                if (plateEntry.count() < 6L) continue;
                ItemStack plateItem = plateEntry.stack();
                var plateForm = MaterialEquivalence.processingForm(plateItem);
                if (plateForm == null || MachineCasingRecipes.gradeForPlate(plateForm.prefix()) == null) continue;
                GTMaterial mat = plateForm.material().resolve();
                if (!ArcWeldingRules.isWeldable(mat)) continue;

                for (var rodEntry : itemCounts.values()) {
                    ItemStack rodItem = rodEntry.stack();
                    if (rodItem == plateItem) continue;
                    long rodCount = rodEntry.count();
                    if (rodCount < 2L) continue;
                    var rodForm = MaterialEquivalence.processingForm(rodItem);
                    if (rodForm == null || rodForm.material().resolve() != mat) continue;
                    boolean longRod = rodForm.prefix() == MaterialPrefix.stickLong;
                    if (!longRod && rodForm.prefix() != MaterialPrefix.stick) continue;
                    long neededRods = longRod ? 2L : 4L;
                    if (rodCount < neededRods) continue;

                    Recipe matched = pickByGas(
                            inertAvailable,
                            co2Available,
                            gas -> resolveCasingCached(plateItem, rodItem, gas),
                            recipe -> true);
                    if (matched != null) return matched;
                }
            }
        }
        return null;
    }

    private static @Nullable Recipe pickByGas(
            long inertAvailable,
            long co2Available,
            java.util.function.Function<GasRoute, Recipe> resolver,
            java.util.function.Predicate<Recipe> itemCheck) {
        if (inertAvailable > 0L) {
            Recipe inert = resolver.apply(GasRoute.INERT);
            if (inert != null
                    && itemCheck.test(inert)
                    && (inert.fluidInputs.length == 0 || inertAvailable >= inert.fluidInputs[0].amount())) {
                return inert;
            }
        }
        if (co2Available > 0L) {
            Recipe co2 = resolver.apply(GasRoute.CO2);
            if (co2 != null
                    && itemCheck.test(co2)
                    && (co2.fluidInputs.length == 0 || co2Available >= co2.fluidInputs[0].amount())) {
                return co2;
            }
        }
        return null;
    }

    private static @Nullable Recipe resolveSingleCached(ItemStack input, int circuit, GasRoute gas) {
        var item = input.getItem();
        // Cache only process-static identities. A new tag generation can change the same item's weld.
        if (StackData.hasAnyData(input)
                || ItemMaterialForms.dynamic(item)
                || ItemMaterialForms.registeredForms(item).isEmpty()) return buildSingle(input, circuit, gas);
        var key = new SingleKey(ItemMaterialForms.revision(), item, circuit, gas);
        Optional<Recipe> cached = SINGLE_CACHE.get(key);
        if (cached != null) return cached.orElse(null);
        Recipe built = buildSingle(input, circuit, gas);
        Optional<Recipe> wrapped = Optional.ofNullable(built);
        Optional<Recipe> prev = SINGLE_CACHE.putIfAbsent(key, wrapped);
        return (prev == null ? wrapped : prev).orElse(null);
    }

    private static @Nullable Recipe resolveCasingCached(ItemStack plateItem, ItemStack rodItem, GasRoute gas) {
        if (StackData.hasAnyData(plateItem)
                || ItemMaterialForms.dynamic(plateItem.getItem())
                || ItemMaterialForms.dynamic(rodItem.getItem())
                || StackData.hasAnyData(rodItem)
                || ItemMaterialForms.registeredForms(plateItem.getItem()).isEmpty()
                || ItemMaterialForms.registeredForms(rodItem.getItem()).isEmpty())
            return buildCasingFromItems(plateItem, rodItem, gas);
        var key = new CasingKey(ItemMaterialForms.revision(), plateItem.getItem(), rodItem.getItem(), gas);
        Optional<Recipe> cached = CASING_CACHE.get(key);
        if (cached != null) return cached.orElse(null);
        Recipe built = buildCasingFromItems(plateItem, rodItem, gas);
        Optional<Recipe> wrapped = Optional.ofNullable(built);
        Optional<Recipe> prev = CASING_CACHE.putIfAbsent(key, wrapped);
        return (prev == null ? wrapped : prev).orElse(null);
    }

    private static @Nullable Recipe buildSingle(ItemStack item, int circuit, GasRoute gas) {
        var form = MaterialEquivalence.processingForm(item);
        if (form == null) return null;
        GTMaterial material = form.material().resolve();
        if (!supportsGas(material, gas)) return null;

        MaterialPrefix prefix = form.prefix();
        if (prefix == MaterialPrefix.plateCurved) {
            for (PipeWeldingRules.Row row : PipeWeldingRules.ROWS) {
                if (row.circuit() == circuit) {
                    return buildPipeRecipe(material, row, item.copyWithCount(row.curved()), gas);
                }
            }
            return null;
        }
        for (Row row : SINGLE_INPUT_ROWS) {
            if (row.input() == prefix && row.circuit() == circuit) {
                return buildRowRecipe(material, row, item.copyWithCount(row.inCount()), gas);
            }
        }
        return null;
    }

    private static @Nullable Recipe buildCasingFromItems(ItemStack plateItem, ItemStack rodItem, GasRoute gas) {
        var formA = MaterialEquivalence.processingForm(plateItem);
        var formB = MaterialEquivalence.processingForm(rodItem);
        if (formA == null || formB == null) return null;
        GTMaterial material = formA.material().resolve();
        if (material != formB.material().resolve() || !supportsGas(material, gas)) return null;
        MachineCasingRecipes.Grade grade = MachineCasingRecipes.gradeForPlate(formA.prefix());
        if (grade == null) return null;
        if (formB.prefix() != MaterialPrefix.stickLong && formB.prefix() != MaterialPrefix.stick) return null;
        boolean longRod = formB.prefix() == MaterialPrefix.stickLong;
        return buildCasingRecipe(
                material, grade, plateItem.copyWithCount(6), rodItem.copyWithCount(longRod ? 2 : 4), gas);
    }

    /** Admits weldable material forms and used programming circuits into Arc Welder item slots. */
    private static boolean admitsItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        int circuit = selectorConfig(stack);
        if (circuit >= 0) return ADMITTED_CIRCUITS.contains(circuit);
        var form = MaterialEquivalence.processingForm(stack);
        if (form == null) return false;
        return ADMITTED_PREFIXES.contains(form.prefix()) && ArcWeldingRules.isWeldable(form.material());
    }

    /** Admits CO2 and #gt6ce:inert_shielding_gases into Arc Welder tanks and sizes tank capacity. */
    private static long fluidMinTankSize(FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return 0L;
        GasRoute route = gasRouteFor(fluid.fluid());
        if (route == GasRoute.CO2) return MAX_CO2_MB;
        if (route == GasRoute.INERT) return MAX_INERT_MB;
        return 0L;
    }

    /** Explicit live rows for the non-dense multiblock structural walls (non-generic blocks). */
    private static int registerNonDenseWalls() {
        int added = 0;
        for (var entry : StructuralPartRecipes.nonDenseWalls().entrySet()) {
            GTMaterial material = entry.getKey();
            Block wall = entry.getValue();
            if (!ArcWeldingRules.isWeldable(material)) continue;
            ItemStack plate = GTItems.getStack(MaterialPrefix.plate, material, 4);
            if (plate.isEmpty()) continue;
            long units = Math.multiplyExact(MaterialPrefix.plate.getMaterialWeight(), 4);
            for (GasRoute gas : ArcWeldingRules.gasRoutes(material)) {
                FluidAmount fluid = gasStack(gas, ArcWeldingRules.gasAmountMb(units, gas));
                if (fluid.isEmpty()) continue;
                Recipe recipe = finishGas(
                        RecipeBuilder.of(ArcWeldingRules.BASE_EUT, ArcWeldingRules.wallTicks(gas))
                                .itemInputs(plate.copy(), new ItemStack(GTTechnological.selectorTag(10)))
                                .fluidInputs(fluid)
                                .itemOutputs(new ItemStack(wall))
                                .build(),
                        gas);
                if (recipe == null) continue;
                var expected = new gregtech.engine.material.FormIdentity.Key("plate", material.getName());
                recipe.withItemInputGuard(
                        0,
                        stack -> MaterialEquivalence.admitsProcessing(
                                stack, expected, MaterialPrefix.plate.getMaterialWeight()));
                if (MachineRecipeMaps.ArcWelder.addRecipe(recipe) != null) added++;
            }
        }
        return added;
    }

    /**
     * Deterministic aggregated viewer templates (one per {@code (process, gasRoute)}), ordered
     * with {@code Steel} first for CO2/Inert and {@code Titanium} first for Inert-only templates.
     * Consumed by {@code ArcWelderMachineFamily} / {@code UnifiedMachineEmiRecipe} so EMI shows ~52 aggregated entries (~33 pages with
     * static walls) while indexing 100 % of weldable materials for {@code R}/{@code U} lookups.
     */
    public static List<ViewerTemplate> viewerTemplates() {
        List<ViewerTemplate> cached = cachedViewerTemplates;
        if (cached != null) return cached;

        List<GTMaterial> weldables = sortedWeldableMaterials();
        var templates = new ArrayList<ViewerTemplate>();

        // 1) Multi-plates & allowed WelderFamily single-input rows
        for (Row row : SINGLE_INPUT_ROWS) {
            String outName = row.output() != null
                    ? row.output().getName()
                    : row.blockOutput().getName();
            String baseId = row.input().getName() + "_" + row.inCount() + "_to_" + outName;
            for (GasRoute gas : GasRoute.values()) {
                var variants = new ArrayList<TemplateVariant>();
                for (GTMaterial mat : weldables) {
                    Recipe r = buildRowRecipe(mat, row, gas);
                    if (r != null) variants.add(new TemplateVariant(mat, r));
                }
                if (!variants.isEmpty()) templates.add(new ViewerTemplate(baseId, gas, List.copyOf(variants)));
            }
        }

        // 2) Machine casings (4 grades x {stickLong, stick})
        for (MachineCasingRecipes.Grade grade : MachineCasingRecipes.GRADES) {
            for (boolean longRod : new boolean[] {true, false}) {
                String baseId = grade.casing().getName() + "_" + (longRod ? "stick_long" : "stick");
                for (GasRoute gas : GasRoute.values()) {
                    var variants = new ArrayList<TemplateVariant>();
                    for (GTMaterial mat : weldables) {
                        Recipe r = buildCasingRecipe(mat, grade, longRod, gas);
                        if (r != null) variants.add(new TemplateVariant(mat, r));
                    }
                    if (!variants.isEmpty()) templates.add(new ViewerTemplate(baseId, gas, List.copyOf(variants)));
                }
            }
        }

        // 3) Pipes (5 sizes)
        for (PipeWeldingRules.Row row : PipeWeldingRules.ROWS) {
            String baseId = "pipe_" + row.size().name().toLowerCase(java.util.Locale.ROOT);
            for (GasRoute gas : GasRoute.values()) {
                var variants = new ArrayList<TemplateVariant>();
                for (GTMaterial mat : weldables) {
                    Recipe r = buildPipeRecipe(mat, row, gas);
                    if (r != null) variants.add(new TemplateVariant(mat, r));
                }
                if (!variants.isEmpty()) templates.add(new ViewerTemplate(baseId, gas, List.copyOf(variants)));
            }
        }

        List<ViewerTemplate> immutable = List.copyOf(templates);
        cachedViewerTemplates = immutable;
        return immutable;
    }

    /** Compact deterministic representative rows (1 per viewer template) for unfocused JEI browsing. */
    public static List<Recipe> viewerRepresentativeRecipes() {
        List<Recipe> cached = cachedRepresentativeRecipes;
        if (cached != null) return cached;
        var reps = new ArrayList<Recipe>();
        for (ViewerTemplate template : viewerTemplates()) {
            reps.add(template.variants().get(0).recipe());
        }
        List<Recipe> immutable = List.copyOf(reps);
        cachedRepresentativeRecipes = immutable;
        return immutable;
    }

    /** Lazy focus lookup for JEI: all dynamic Arc Welder recipes producing {@code output}. */
    public static List<Recipe> recipesForOutput(ItemStack output) {
        if (output == null || output.isEmpty()) return List.of();
        var results = new ArrayList<Recipe>();

        var form = ItemMaterialForms.itemForm(output);
        if (form != null) {
            GTMaterial material = form.material().resolve();
            if (ArcWeldingRules.isWeldable(material)) {
                for (Row row : SINGLE_INPUT_ROWS) {
                    if (row.output() == form.prefix()) {
                        addGasRoutes(results, material, gas -> buildRowRecipe(material, row, gas));
                    }
                }
            }
            return results;
        }

        if (output.getItem() instanceof BlockItem blockItem) {
            var block = ItemMaterialForms.nativeBlockForm(blockItem);
            if (block != null) {
                GTMaterial material = block.material().resolve();
                if (ArcWeldingRules.isWeldable(material)) {
                    if (block.blockPrefix() == BlockMaterialPrefix.blockSolid) {
                        for (Row row : SINGLE_INPUT_ROWS) {
                            if (row.blockOutput() == BlockMaterialPrefix.blockSolid) {
                                addGasRoutes(results, material, gas -> buildRowRecipe(material, row, gas));
                            }
                        }
                    } else {
                        MachineCasingRecipes.Grade grade = MachineCasingRecipes.gradeForCasing(block.blockPrefix());
                        if (grade != null) {
                            addGasRoutes(results, material, gas -> buildCasingRecipe(material, grade, true, gas));
                            addGasRoutes(results, material, gas -> buildCasingRecipe(material, grade, false, gas));
                        }
                    }
                }
                return results;
            }
            PipeRecipes.WeldedPipe pipe = PipeRecipes.weldedPipeForOutput(output.getItem());
            if (pipe != null && ArcWeldingRules.isWeldable(pipe.material())) {
                addGasRoutes(results, pipe.material(), gas -> buildPipeRecipe(pipe.material(), pipe.row(), gas));
            }
        }
        return results;
    }

    /** Lazy focus lookup for JEI: dynamic Arc Welder recipes consuming {@code input} (item or circuit). */
    public static List<Recipe> recipesForInput(ItemStack input) {
        if (input == null || input.isEmpty()) return List.of();
        int circuit = selectorConfig(input);
        if (circuit >= 0) {
            if (!ADMITTED_CIRCUITS.contains(circuit)) return List.of();
            var reps = new ArrayList<Recipe>();
            for (ViewerTemplate template : viewerTemplates()) {
                Recipe first = template.variants().get(0).recipe();
                for (ItemStack slot : first.itemInputs) {
                    if (slot != null && selectorConfig(slot) == circuit) {
                        reps.add(first);
                        break;
                    }
                }
            }
            return reps;
        }

        var form = MaterialEquivalence.processingForm(input);
        if (form == null) return List.of();
        GTMaterial material = form.material().resolve();
        if (!ArcWeldingRules.isWeldable(material)) return List.of();

        var results = new ArrayList<Recipe>();
        MaterialPrefix prefix = form.prefix();
        if (prefix == MaterialPrefix.plateCurved) {
            for (PipeWeldingRules.Row row : PipeWeldingRules.ROWS) {
                addGasRoutes(
                        results,
                        material,
                        gas -> buildPipeRecipe(material, row, input.copyWithCount(row.curved()), gas));
            }
        }
        for (Row row : SINGLE_INPUT_ROWS) {
            if (row.input() == prefix) {
                addGasRoutes(
                        results,
                        material,
                        gas -> buildRowRecipe(material, row, input.copyWithCount(row.inCount()), gas));
            }
        }
        MachineCasingRecipes.Grade grade = MachineCasingRecipes.gradeForPlate(prefix);
        if (grade != null) {
            for (var rodPrefix : List.of(MaterialPrefix.stickLong, MaterialPrefix.stick)) {
                var rod = GTItems.getStack(rodPrefix, material);
                if (!rod.isEmpty()) addGasRoutes(results, material, gas -> buildCasingFromItems(input, rod, gas));
            }
        } else if (prefix == MaterialPrefix.stickLong || prefix == MaterialPrefix.stick) {
            for (MachineCasingRecipes.Grade casingGrade : MachineCasingRecipes.GRADES) {
                var plates = GTItems.getStack(casingGrade.plates(), material);
                if (!plates.isEmpty()) addGasRoutes(results, material, gas -> buildCasingFromItems(plates, input, gas));
            }
        }
        return results;
    }

    /** Lazy focus lookup for JEI: representative Arc Welder templates matching a shielding gas fluid. */
    public static List<Recipe> recipesForFluid(FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return List.of();
        GasRoute route = gasRouteFor(fluid.fluid());
        if (route == null) return List.of();
        var results = new ArrayList<Recipe>();
        for (ViewerTemplate template : viewerTemplates()) {
            if (template.gas() == route) {
                results.add(template.variants().get(0).recipe());
            }
        }
        return results;
    }

    private static List<GTMaterial> sortedWeldableMaterials() {
        var unique = new LinkedHashSet<GTMaterial>();
        for (GTMaterial material : GTMaterialRegistry.sortedMaterials()) {
            if (material == null || !material.isValid()) continue;
            GTMaterial resolved = material.resolve();
            if (ArcWeldingRules.isWeldable(resolved)) {
                unique.add(resolved);
            }
        }
        var list = new ArrayList<GTMaterial>(unique);
        list.sort(Comparator.comparingInt((GTMaterial m) -> {
                    String n = m.getName();
                    if ("Steel".equals(n)) return 0;
                    if ("Iron".equals(n)) return 1;
                    if ("Copper".equals(n)) return 2;
                    if ("Bronze".equals(n)) return 3;
                    if ("Brass".equals(n)) return 4;
                    if ("Aluminium".equals(n)) return 5;
                    if ("StainlessSteel".equals(n)) return 6;
                    if ("Titanium".equals(n)) return 7;
                    return 100;
                })
                .thenComparing(GTMaterial::getName));
        return list;
    }

    private static void addGasRoutes(
            List<Recipe> out, GTMaterial material, java.util.function.Function<GasRoute, Recipe> builder) {
        for (GasRoute gas : ArcWeldingRules.gasRoutes(material)) {
            Recipe recipe = builder.apply(gas);
            if (recipe != null) out.add(recipe);
        }
    }

    private static @Nullable Recipe buildRowRecipe(GTMaterial material, Row row, GasRoute gas) {
        if (material == null || !supportsGas(material, gas)) return null;
        ItemStack input = GTItems.getStack(row.input(), material, row.inCount());
        return input.isEmpty() ? null : buildRowRecipe(material, row, input, gas);
    }

    private static @Nullable Recipe buildRowRecipe(GTMaterial material, Row row, ItemStack input, GasRoute gas) {
        ItemStack output = row.output() != null
                ? GTItems.getStack(row.output(), material, 1)
                : GTBlocks.getStack(row.blockOutput(), material);
        if (input.isEmpty() || output.isEmpty()) return null;
        long units = Math.max(row.inUnits(), row.outUnits());
        FluidAmount fluid = gasStack(gas, ArcWeldingRules.gasAmountMb(units, gas));
        if (fluid.isEmpty()) return null;
        long ticks = ArcWeldingRules.ticks(material, units, gas);
        RecipeBuilder builder = RecipeBuilder.of(ArcWeldingRules.BASE_EUT, ticks)
                .fluidInputs(fluid)
                .itemOutputs(output);
        if (row.circuit() > 0) builder.itemInputs(input, new ItemStack(GTTechnological.selectorTag(row.circuit())));
        else builder.itemInputs(input);
        return finishRecipe(builder.build(), gas);
    }

    private static @Nullable Recipe buildCasingRecipe(
            GTMaterial material, MachineCasingRecipes.Grade grade, boolean longRod, GasRoute gas) {
        if (material == null || !supportsGas(material, gas)) return null;
        ItemStack plates = GTItems.getStack(grade.plates(), material, 6);
        ItemStack rod =
                GTItems.getStack(longRod ? MaterialPrefix.stickLong : MaterialPrefix.stick, material, longRod ? 2 : 4);
        if (plates.isEmpty() || rod.isEmpty()) return null;
        return buildCasingRecipe(material, grade, plates, rod, gas);
    }

    private static @Nullable Recipe buildCasingRecipe(
            GTMaterial material, MachineCasingRecipes.Grade grade, ItemStack plates, ItemStack rod, GasRoute gas) {
        ItemStack output = GTBlocks.getStack(grade.casing(), material);
        if (plates.isEmpty() || rod.isEmpty() || output.isEmpty()) return null;
        long units = Math.multiplyExact(grade.units(), GTValues.U);
        FluidAmount fluid = gasStack(gas, ArcWeldingRules.gasAmountMb(units, gas));
        if (fluid.isEmpty()) return null;
        long ticks = ArcWeldingRules.ticks(material, units, gas);
        Recipe recipe = new Recipe(
                new ItemStack[] {plates, rod},
                new ItemStack[] {output},
                null,
                new FluidAmount[] {fluid},
                null,
                ticks,
                ArcWeldingRules.BASE_EUT,
                0);
        return finishRecipe(recipe, gas);
    }

    private static @Nullable Recipe buildPipeRecipe(GTMaterial material, PipeWeldingRules.Row row, GasRoute gas) {
        if (material == null || !supportsGas(material, gas)) return null;
        ItemStack input = GTItems.getStack(MaterialPrefix.plateCurved, material, row.curved());
        return input.isEmpty() ? null : buildPipeRecipe(material, row, input, gas);
    }

    private static @Nullable Recipe buildPipeRecipe(
            GTMaterial material, PipeWeldingRules.Row row, ItemStack input, GasRoute gas) {
        ItemStack output = PipeRecipes.pipeOutput(material, row.circuit());
        if (input.isEmpty() || output.isEmpty()) return null;
        long units = Math.multiplyExact(MaterialPrefix.plateCurved.getMaterialWeight(), row.curved());
        FluidAmount fluid = gasStack(gas, ArcWeldingRules.gasAmountMb(units, gas));
        if (fluid.isEmpty()) return null;
        long ticks = ArcWeldingRules.ticks(material, units, gas);
        Recipe recipe = new Recipe(
                new ItemStack[] {input, new ItemStack(GTTechnological.selectorTag(row.circuit()))},
                new ItemStack[] {output},
                null,
                new FluidAmount[] {fluid},
                null,
                ticks,
                ArcWeldingRules.BASE_EUT,
                0);
        return finishRecipe(recipe, gas);
    }

    /**
     * Thermal calcination of calcite/limestone/marble dust in the HU Dryer:
     * {@code 5 CaCO3 -> 2 CaO (Quicklime) + 3000 mB CO2}.
     */
    private static int registerCalciteCalcination() {
        var calciteDusts = RecipeInputTags.items("calcite_dusts");
        if (calciteDusts == null) return 0;
        var quicklimeMaterial = GTMaterialRegistry.get("Quicklime");
        if (quicklimeMaterial == null || !quicklimeMaterial.isValid()) return 0;
        ItemStack quicklime = GTItems.getStack(MaterialPrefix.dust, quicklimeMaterial, 2);
        FluidAmount co2 = GTFluids.amount("CarbonDioxide", 3000);
        if (quicklime.isEmpty() || co2.isEmpty()) return 0;
        Recipe recipe = RecipeBuilder.of(16, 400)
                .itemInputs(calciteDusts.stack(5))
                .itemOutputs(quicklime)
                .fluidOutputs(co2)
                .build();
        if (recipe == null) return 0;
        calciteDusts.apply(recipe, 0);
        return MachineRecipeMaps.Drying.addRecipe(recipe) != null ? 1 : 0;
    }

    private static boolean supportsGas(GTMaterial material, GasRoute gas) {
        return ArcWeldingRules.gasRoutes(material).contains(gas);
    }

    private static int selectorConfig(ItemStack stack) {
        return stack.getItem() instanceof SelectorTagItem tag ? tag.configuration() : -1;
    }

    private static @Nullable GasRoute gasRouteFor(@Nullable Fluid fluid) {
        if (fluid == null) return null;
        Fluid co2 = co2Fluid();
        if (co2 != null && fluid == co2) return GasRoute.CO2;
        var inert = RecipeInputGroups.inertShieldingGases();
        if (inert != null && inert.choices().accepts(fluid.builtInRegistryHolder())) return GasRoute.INERT;
        return null;
    }

    private static @Nullable Fluid co2Fluid() {
        Fluid cached = cachedCo2Fluid;
        if (cached != null) return cached;
        FluidAmount stack = GTFluids.amount("CarbonDioxide", 1);
        if (stack.isEmpty()) return null;
        cachedCo2Fluid = stack.fluid();
        return cachedCo2Fluid;
    }

    private static FluidAmount gasStack(GasRoute gas, int amountMb) {
        if (gas == GasRoute.CO2) {
            return GTFluids.amount("CarbonDioxide", amountMb);
        }
        var inert = RecipeInputGroups.inertShieldingGases();
        return inert == null ? FluidAmount.EMPTY : inert.stack(amountMb);
    }

    private static @Nullable Recipe finishRecipe(@Nullable Recipe recipe, GasRoute gas) {
        if (recipe == null) return null;
        // Cached rows must also reject stacks excluded by find() during actual slot consumption.
        for (int slot = 0; slot < recipe.itemInputs.length; slot++) {
            var required = recipe.itemInputs[slot];
            if (selectorConfig(required) < 0)
                recipe.withItemInputGuard(
                        slot,
                        stack -> StackData.sameData(required, stack)
                                && MaterialEquivalence.processingForm(stack) != null);
        }
        return finishGas(recipe, gas);
    }

    private static @Nullable Recipe finishGas(@Nullable Recipe recipe, GasRoute gas) {
        if (recipe == null || gas != GasRoute.INERT) return recipe;
        var inert = RecipeInputGroups.inertShieldingGases();
        return inert == null ? recipe : inert.apply(recipe, 0);
    }
}
