package gregtech.content.recipe;

import static gregtech.content.recipe.SourceOreWashingRules.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Original Ores Bath and water Sluice rows rebuilt from current material registrations and wash flags. */
public final class SharedOreWashingRows {
    private SharedOreWashingRows() {}

    private static final Map<RecipeMap, Set<Recipe>> OWNED = new IdentityHashMap<>();
    private static final MaterialProcessingFlag[] WASH_FLAGS = {
        MaterialProcessingFlag.WASH_MERCURY,
        MaterialProcessingFlag.WASH_PERSULFATE,
        MaterialProcessingFlag.WASH_FIRESTONE
    };
    private static boolean initialized;

    public static Set<Recipe> owned() {
        Set<Recipe> out = Collections.newSetFromMap(new IdentityHashMap<>());
        OWNED.values().forEach(out::addAll);
        return Collections.unmodifiableSet(out);
    }

    public static void initialize() {
        if (initialized) throw new IllegalStateException("Washing initialized twice");
        initialized = true;
        rebuild();
    }

    static List<GTMaterial> liveMaterials() {
        Set<GTMaterial> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        var list = new ArrayList<GTMaterial>();
        for (var m : GTMaterialRegistry.allMaterials()) {
            GTMaterial resolved = m.resolve();
            if (seen.add(resolved)) list.add(resolved);
        }
        return list;
    }

    private static void clearOwned() {
        OWNED.forEach((map, rows) -> rows.forEach(map::unlink));
        OWNED.clear();
    }

    public static void clear() {
        clearOwned();
    }

    public static void rebuild() {
        if (!initialized) return;
        List<Definition> definitions = definitions(liveMaterials());
        clearOwned();
        try {
            for (var definition : definitions) {
                Recipe row = definition.admit();
                if (row != null) {
                    OWNED.computeIfAbsent(definition.map(), k -> Collections.newSetFromMap(new IdentityHashMap<>()))
                            .add(row);
                }
            }
        } catch (RuntimeException | Error failure) {
            clear();
            throw failure;
        }
    }

    @FunctionalInterface
    interface FormLookup {
        ItemStack stack(MaterialPrefix prefix, GTMaterial material, int count);
    }

    record Lookup(
            Predicate<GTMaterial> hasOreInput,
            BiPredicate<GTMaterial, MaterialProcessingFlag> hasProcessingFlag,
            BiPredicate<GTMaterial, MaterialPrefix> isCrushedFormExcluded,
            Function<GTMaterial, List<GTMaterial>> byproducts,
            FormLookup directForm,
            BiFunction<String, Integer, FluidAmount> fluid,
            Supplier<RecipeInputGroups.Fluids> waters,
            BiFunction<MaterialProcessingFlag, BathShape, Reagent> reagent) {}

    private static final Lookup LIVE_LOOKUP = new Lookup(
            MaterialInfoRegistry::hasOreInput,
            MaterialInfoRegistry::hasProcessingFlag,
            MaterialInfoRegistry::isCrushedFormExcluded,
            m -> m.getByProducts().stream().map(GTMaterial::resolve).toList(),
            SharedOreWashingRows::directForm,
            SharedOreWashingRows::fluid,
            RecipeInputGroups::waters,
            SharedOreWashingRows::reagent);

    static List<Definition> definitions(Collection<GTMaterial> selected) {
        return definitions(selected, LIVE_LOOKUP);
    }

    static List<Definition> definitions(Collection<GTMaterial> selected, Lookup lookup) {
        var out = new ArrayList<Definition>();
        for (var material : selected) ores(material.resolve(), lookup, out);
        return List.copyOf(out);
    }

    static ItemStack directForm(MaterialPrefix prefix, GTMaterial material, int count) {
        if (prefix == null || material == null || !material.isValid() || count < 1) return ItemStack.EMPTY;
        return GTItems.getStack(prefix, material.resolve(), count);
    }

    static ItemStack outputForm(MaterialPrefix prefix, GTMaterial material, int count) {
        return outputForm(prefix, material, count, LIVE_LOOKUP);
    }

    private static ItemStack outputForm(MaterialPrefix prefix, GTMaterial material, int count, Lookup lookup) {
        if (prefix == null || material == null || !material.isValid() || count < 1) return ItemStack.EMPTY;
        GTMaterial resolved = material.resolve();
        if (lookup.isCrushedFormExcluded().test(resolved, prefix)) return ItemStack.EMPTY;
        return lookup.directForm().stack(prefix, resolved, count);
    }

    private static ItemStack purifiedForm(Size size, GTMaterial material, int count, Lookup lookup) {
        MaterialPrefix prefix = purifiedPrefix(
                size, p -> !outputForm(p, material, count, lookup).isEmpty());
        return prefix == null ? ItemStack.EMPTY : outputForm(prefix, material, count, lookup);
    }

    record Definition(
            RecipeMap map,
            boolean optimize,
            ItemStack[] inputs,
            ItemStack[] outputs,
            long[] chances,
            FluidAmount[] fluidInputs,
            FluidAmount[] fluidOutputs,
            long duration,
            long power,
            Map<Integer, ResourceLocation> itemTags,
            Map<Integer, ResourceLocation> fluidTags) {
        Definition {
            itemTags = Map.copyOf(itemTags);
            fluidTags = Map.copyOf(fluidTags);
        }

        private Recipe tagged(Recipe row) {
            itemTags.forEach(row::withItemTagInput);
            fluidTags.forEach(row::withFluidTagInput);
            return row;
        }

        Recipe admit() {
            for (var fluid : fluidInputs) if (fluid == null || fluid.isEmpty()) return null;
            for (var fluid : fluidOutputs) if (fluid == null || fluid.isEmpty()) return null;
            if (optimize && map == MachineRecipeMaps.Bath && hasOverlap(inputs, outputs)) {
                // Retain a count-1 reagent cancelled against outputs[0] as a catalyst input.
                if (inputs.length != 2
                        || outputs.length == 0
                        || itemTags.containsKey(1)
                        || inputs[1].getCount() != 1
                        || !ItemStack.matches(inputs[1], outputs[0])
                        || hasOtherOverlap(inputs, outputs)) return null;
                ItemStack[] adjustedOutputs = copies(outputs);
                adjustedOutputs[0] = ItemStack.EMPTY;
                var row = RecipeBuilder.of(power, duration)
                        .optimize(true)
                        .itemInputs(inputs)
                        .fluidInputs(fluidInputs)
                        .itemOutputs(adjustedOutputs)
                        .fluidOutputs(fluidOutputs)
                        .chances(chances)
                        .build();
                return row == null ? null : map.addRecipe(tagged(row).withCatalystInputs(1));
            }
            var row = RecipeBuilder.of(power, duration)
                    .optimize(optimize)
                    .itemInputs(inputs)
                    .fluidInputs(fluidInputs)
                    .itemOutputs(outputs)
                    .fluidOutputs(fluidOutputs)
                    .chances(chances)
                    .build();
            return row == null ? null : map.addRecipe(tagged(row));
        }
    }

    private static boolean hasOverlap(ItemStack[] inputs, ItemStack[] outputs) {
        for (var input : inputs) for (var output : outputs) if (sameItem(input, output)) return true;
        return false;
    }

    private static boolean hasOtherOverlap(ItemStack[] inputs, ItemStack[] outputs) {
        for (int i = 0; i < inputs.length; i++) {
            for (int j = 0; j < outputs.length; j++) {
                if ((i != 1 || j != 0) && sameItem(inputs[i], outputs[j])) return true;
            }
        }
        return false;
    }

    private static boolean sameItem(ItemStack a, ItemStack b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) return false;
        return StackCompat.sameItem(a, b);
    }

    private static void ores(GTMaterial m, Lookup lookup, List<Definition> out) {
        if (!lookup.hasOreInput().test(m)) return;
        ItemStack dust = lookup.directForm().stack(MaterialPrefix.dust, m, 1);
        ItemStack whole = lookup.directForm().stack(MaterialPrefix.crushed, m, 1);
        ItemStack tiny = lookup.directForm().stack(MaterialPrefix.crushedTiny, m, 1);
        if (!oresEligible(
                m.isValid(),
                m.has(MaterialProperty.ANTIMATTER),
                "Bedrock".equals(m.getName()),
                !dust.isEmpty(),
                !whole.isEmpty(),
                !tiny.isEmpty())) return;
        List<GTMaterial> by = lookup.byproducts().apply(m);
        for (Size size : Size.values()) {
            ItemStack main = purifiedForm(size, m, 1, lookup);
            if (main.isEmpty()) continue;
            var products = waterByproducts(m, by);
            var outputs = new ItemStack[9];
            outputs[0] = main;
            boolean complete = true;
            for (int i = 0; i < 8; i++) {
                ItemStack fine = purifiedForm(Size.TINY, products.get(i), size.byproductCount(), lookup);
                if (fine.isEmpty()) {
                    complete = false;
                    break;
                }
                outputs[i + 1] = fine;
            }
            if (!complete) continue;
            FluidAmount sluice = lookup.fluid().apply("Sluice", size.waterMb());
            if (sluice == null || sluice.isEmpty()) continue;
            var waters = lookup.waters().get();
            out.add(new Definition(
                    MachineRecipeMaps.Sluice,
                    WATER_OPTIMIZE,
                    new ItemStack[] {(size == Size.WHOLE ? whole : tiny).copy()},
                    copies(outputs),
                    SLUICE_CHANCES.stream().mapToLong(Long::longValue).toArray(),
                    new FluidAmount[] {waters.stack(size.waterMb())},
                    new FluidAmount[] {sluice},
                    size.ticks(),
                    SLUICE_POWER,
                    Map.of(),
                    Map.of(0, waters.tag())));
        }
        for (MaterialProcessingFlag flag : WASH_FLAGS) {
            GTMaterial product = selectByproduct(
                    m,
                    by,
                    candidate -> lookup.hasProcessingFlag().test(candidate, flag),
                    candidate -> !purifiedForm(Size.TINY, candidate, 1, lookup).isEmpty());
            if (product == null) continue;
            if (flag == MaterialProcessingFlag.WASH_MERCURY) {
                for (Size size : Size.values()) {
                    var outputs = bathOutputs(m, product, size, lookup);
                    if (outputs == null) continue;
                    FluidAmount mercury = lookup.fluid().apply("Mercury", size.mercuryMb());
                    if (mercury == null || mercury.isEmpty()) continue;
                    out.add(new Definition(
                            MachineRecipeMaps.Bath,
                            BATH_OPTIMIZE,
                            new ItemStack[] {(size == Size.WHOLE ? whole : tiny).copy()},
                            outputs,
                            new long[0],
                            new FluidAmount[] {mercury},
                            new FluidAmount[0],
                            size.ticks(),
                            BATH_POWER,
                            Map.of(),
                            Map.of()));
                }
            } else {
                for (BathShape shape : bathShapes()) {
                    Reagent reagent = lookup.reagent().apply(flag, shape);
                    if (reagent == null) continue;
                    var outputs = bathOutputs(m, product, shape.outputSize(), lookup);
                    if (outputs == null) continue;
                    FluidAmount[] steam = new FluidAmount[0];
                    if (flag == MaterialProcessingFlag.WASH_FIRESTONE) {
                        FluidAmount fluid =
                                lookup.fluid().apply("Steam", shape.outputSize().steamMb());
                        if (fluid == null || fluid.isEmpty()) continue;
                        steam = new FluidAmount[] {fluid};
                    }
                    ItemStack input = lookup.directForm().stack(shape.input(), m, shape.inputCount());
                    if (input.isEmpty()) continue;
                    var waters = lookup.waters().get();
                    if (reagent.tag() != null && overlapsAnyMember(reagent.members(), outputs)) {
                        for (ItemStack member : reagent.members()) {
                            out.add(new Definition(
                                    MachineRecipeMaps.Bath,
                                    REAGENT_BATH_OPTIMIZE,
                                    new ItemStack[] {input.copy(), member.copy()},
                                    copies(outputs),
                                    new long[0],
                                    new FluidAmount[] {
                                        waters.stack(shape.outputSize().waterMb())
                                    },
                                    steam.clone(),
                                    shape.outputSize().ticks(),
                                    BATH_POWER,
                                    Map.of(),
                                    Map.of(0, waters.tag())));
                        }
                    } else {
                        out.add(new Definition(
                                MachineRecipeMaps.Bath,
                                REAGENT_BATH_OPTIMIZE,
                                new ItemStack[] {input.copy(), reagent.stack().copy()},
                                copies(outputs),
                                new long[0],
                                new FluidAmount[] {
                                    waters.stack(shape.outputSize().waterMb())
                                },
                                steam.clone(),
                                shape.outputSize().ticks(),
                                BATH_POWER,
                                reagent.tag() == null ? Map.of() : Map.of(1, reagent.tag()),
                                Map.of(0, waters.tag())));
                    }
                }
            }
        }
    }

    /** One reagent stack, or a representative and the input group of interchangeable reagents. */
    record Reagent(ItemStack stack, ResourceLocation tag, List<ItemStack> members) {}

    static boolean overlapsAnyMember(List<ItemStack> members, ItemStack[] outputs) {
        for (var member : members) for (var output : outputs) if (sameItem(member, output)) return true;
        return false;
    }

    /**
     * Loader_Recipes_Ores lists Sodium and Potassium Persulfate, and Firestone, Pyrotheum and Octine,
     * with identical amounts; registered members share one input group per reagent form. A retired
     * reagent material is skipped, not fatal.
     */
    static Reagent reagent(MaterialProcessingFlag flag, BathShape shape) {
        boolean persulfate = flag == MaterialProcessingFlag.WASH_PERSULFATE;
        var stacks = RecipeInputTags.reagentMembers(persulfate, shape.reagent(), shape.reagentCount());
        if (stacks.isEmpty()) return null;
        if (stacks.size() == 1) return new Reagent(stacks.get(0), null, List.of(stacks.get(0)));
        var group = RecipeInputTags.items(RecipeInputTags.reagentPath(persulfate, shape.reagent()));
        return new Reagent(group.stack(shape.reagentCount()), group.tag(), List.copyOf(stacks));
    }

    private static FluidAmount fluid(String field, int amount) {
        if (amount <= 0) return FluidAmount.EMPTY;
        FluidAmount stack = GTFluids.amount(field, amount);
        return stack == null || stack.isEmpty() ? FluidAmount.EMPTY : stack;
    }

    private static ItemStack[] bathOutputs(GTMaterial m, GTMaterial product, Size size, Lookup lookup) {
        var counts = size == Size.WHOLE ? WHOLE_BATH_BYPRODUCT_COUNTS : TINY_BATH_BYPRODUCT_COUNTS;
        var outputs = new ItemStack[counts.size() + 1];
        ItemStack main = purifiedForm(size, m, 1, lookup);
        if (main.isEmpty()) return null;
        outputs[0] = main;
        for (int i = 0; i < counts.size(); i++) {
            ItemStack fine = purifiedForm(Size.TINY, product, counts.get(i), lookup);
            if (fine.isEmpty()) return null;
            outputs[i + 1] = fine;
        }
        return outputs;
    }

    private static ItemStack[] copies(ItemStack[] values) {
        return Arrays.stream(values).map(ItemStack::copy).toArray(ItemStack[]::new);
    }
}
