package gregtech.content.recipe;

import static gregtech.content.recipe.SourceOreWashingRules.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.stack.StackCompat;
import java.util.*;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/** Original Ores Bath and water Sluice rows rebuilt from current material registrations and wash flags. */
public final class SharedOreWashingRows {
    private SharedOreWashingRows() {}

    private static final Map<RecipeMap, Set<Recipe>> OWNED = new IdentityHashMap<>();
    private static final String[] WATERS = {"Water", "MnWtr", "DistW"};
    private static final MaterialProcessingFlag[] WASH_FLAGS = {
        MaterialProcessingFlag.WASH_MERCURY,
        MaterialProcessingFlag.WASH_PERSULFATE,
        MaterialProcessingFlag.WASH_FIRESTONE
    };
    private static List<GTMaterial> materials = List.of();
    private static boolean initialized;

    public static Set<Recipe> owned() {
        Set<Recipe> out = Collections.newSetFromMap(new IdentityHashMap<>());
        OWNED.values().forEach(out::addAll);
        return Collections.unmodifiableSet(out);
    }

    public static void initialize() {
        if (initialized) throw new IllegalStateException("Washing initialized twice");
        initialized = true;
        Set<GTMaterial> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        var list = new ArrayList<GTMaterial>();
        for (var m : GTMaterialRegistry.allMaterials()) {
            GTMaterial resolved = m.resolve();
            if (seen.add(resolved)) list.add(resolved);
        }
        materials = List.copyOf(list);
        rebuild();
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
        List<Definition> definitions = definitions(materials);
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

    static List<Definition> definitions(Collection<GTMaterial> selected) {
        var out = new ArrayList<Definition>();
        for (var material : selected) ores(material.resolve(), out);
        return List.copyOf(out);
    }

    static ItemStack directForm(MaterialPrefix prefix, GTMaterial material, int count) {
        if (prefix == null || material == null || !material.isValid() || count < 1) return ItemStack.EMPTY;
        return GTItems.getStack(prefix, material.resolve(), count);
    }

    static ItemStack outputForm(MaterialPrefix prefix, GTMaterial material, int count) {
        if (prefix == null || material == null || !material.isValid() || count < 1) return ItemStack.EMPTY;
        GTMaterial resolved = material.resolve();
        if (MaterialInfoRegistry.isCrushedFormExcluded(resolved, prefix)) return ItemStack.EMPTY;
        return GTItems.getStack(prefix, resolved, count);
    }

    private static ItemStack purifiedForm(Size size, GTMaterial material, int count) {
        MaterialPrefix prefix = purifiedPrefix(size, p -> !outputForm(p, material, count).isEmpty());
        return prefix == null ? ItemStack.EMPTY : outputForm(prefix, material, count);
    }

    record Definition(
            RecipeMap map,
            boolean optimize,
            ItemStack[] inputs,
            ItemStack[] outputs,
            long[] chances,
            FluidStack[] fluidInputs,
            FluidStack[] fluidOutputs,
            long duration,
            long power) {
        Recipe admit() {
            for (var fluid : fluidInputs) if (fluid == null || fluid.isEmpty()) return null;
            for (var fluid : fluidOutputs) if (fluid == null || fluid.isEmpty()) return null;
            if (optimize && map == MachineRecipeMaps.Bath && hasOverlap(inputs, outputs)) {
                // Original GT6 retained the identity of an input cancelled to zero. Adapt just the exact
                // two-input reagent/main-output cancellation; never bypass the native optimizer globally.
                if (inputs.length != 2
                        || outputs.length == 0
                        || inputs[1].getCount() != 1
                        || !ItemStack.matches(inputs[1], outputs[0])) return null;
                for (int i = 0; i < inputs.length; i++) {
                    for (int j = 0; j < outputs.length; j++) {
                        if (sameItem(inputs[i], outputs[j]) && (i != 1 || j != 0)) return null;
                    }
                }
                var normalized = RecipeBuilder.of(power, duration)
                        .optimize(true)
                        .itemInputs(inputs)
                        .fluidInputs(fluidInputs)
                        .itemOutputs(outputs)
                        .fluidOutputs(fluidOutputs)
                        .chances(chances)
                        .build();
                if (normalized == null
                        || normalized.itemInputs.length != 1
                        || !ItemStack.matches(normalized.itemInputs[0], inputs[0])
                        || normalized.itemOutputs.length != outputs.length
                        || !normalized.itemOutputs[0].isEmpty()) return null;
                for (int j = 1; j < outputs.length; j++) {
                    if (!ItemStack.matches(normalized.itemOutputs[j], outputs[j])) return null;
                }
                if (normalized.durationTicks != duration
                        || normalized.energyPerTick != power
                        || !sameFluids(normalized.fluidInputs, fluidInputs)
                        || !sameFluids(normalized.fluidOutputs, fluidOutputs)) return null;
                ItemStack reagent = inputs[1].copy();
                reagent.setCount(1);
                var retained = new Recipe(
                                new ItemStack[] {normalized.itemInputs[0].copy(), reagent},
                                normalized.itemOutputs,
                                normalized.outputChances,
                                normalized.fluidInputs,
                                normalized.fluidOutputs,
                                normalized.durationTicks,
                                normalized.energyPerTick,
                                normalized.specialValue)
                        .withCatalystInputs(1);
                return map.addRecipe(retained);
            }
            var row = RecipeBuilder.of(power, duration)
                    .optimize(optimize)
                    .itemInputs(inputs)
                    .fluidInputs(fluidInputs)
                    .itemOutputs(outputs)
                    .fluidOutputs(fluidOutputs)
                    .chances(chances)
                    .build();
            return row == null ? null : map.addRecipe(row);
        }
    }

    private static boolean hasOverlap(ItemStack[] inputs, ItemStack[] outputs) {
        for (var input : inputs) for (var output : outputs) if (sameItem(input, output)) return true;
        return false;
    }

    private static boolean sameItem(ItemStack a, ItemStack b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) return false;
        return StackCompat.sameItem(a, b);
    }

    private static boolean sameFluids(FluidStack[] a, FluidStack[] b) {
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            if (a[i].getFluid() != b[i].getFluid() || a[i].getAmount() != b[i].getAmount()) return false;
        }
        return true;
    }

    private static void ores(GTMaterial m, List<Definition> out) {
        if (!MaterialInfoRegistry.hasOreInput(m)) return;
        ItemStack dust = directForm(MaterialPrefix.dust, m, 1);
        ItemStack whole = directForm(MaterialPrefix.crushed, m, 1);
        ItemStack tiny = directForm(MaterialPrefix.crushedTiny, m, 1);
        if (!oresEligible(
                m.isValid(),
                m.has(MaterialProperty.ANTIMATTER),
                "Bedrock".equals(m.getName()),
                !dust.isEmpty(),
                !whole.isEmpty(),
                !tiny.isEmpty())) return;
        List<GTMaterial> by = m.getByProducts().stream().map(GTMaterial::resolve).toList();
        for (Size size : Size.values()) {
            ItemStack main = purifiedForm(size, m, 1);
            if (main.isEmpty()) continue;
            var products = waterByproducts(m, by);
            var outputs = new ItemStack[9];
            outputs[0] = main;
            boolean complete = true;
            for (int i = 0; i < 8; i++) {
                ItemStack fine = purifiedForm(Size.TINY, products.get(i), size.byproductCount());
                if (fine.isEmpty()) {
                    complete = false;
                    break;
                }
                outputs[i + 1] = fine;
            }
            if (!complete) continue;
            FluidStack sluice = fluid("Sluice", size.waterMb());
            if (sluice.isEmpty()) continue;
            for (FluidStack fluid : waters(size.waterMb())) {
                out.add(new Definition(
                        MachineRecipeMaps.Sluice,
                        WATER_OPTIMIZE,
                        new ItemStack[] {(size == Size.WHOLE ? whole : tiny).copy()},
                        copies(outputs),
                        SLUICE_CHANCES.stream().mapToLong(Long::longValue).toArray(),
                        new FluidStack[] {fluid},
                        new FluidStack[] {sluice.copy()},
                        size.ticks(),
                        SLUICE_POWER));
            }
        }
        for (MaterialProcessingFlag flag : WASH_FLAGS) {
            GTMaterial product = selectByproduct(
                    m,
                    by,
                    candidate -> MaterialInfoRegistry.hasProcessingFlag(candidate, flag),
                    candidate -> !purifiedForm(Size.TINY, candidate, 1).isEmpty());
            if (product == null) continue;
            if (flag == MaterialProcessingFlag.WASH_MERCURY) {
                for (Size size : Size.values()) {
                    var outputs = bathOutputs(m, product, size);
                    if (outputs == null) continue;
                    FluidStack mercury = fluid("Mercury", size.mercuryMb());
                    if (mercury.isEmpty()) continue;
                    out.add(new Definition(
                            MachineRecipeMaps.Bath,
                            BATH_OPTIMIZE,
                            new ItemStack[] {(size == Size.WHOLE ? whole : tiny).copy()},
                            outputs,
                            new long[0],
                            new FluidStack[] {mercury},
                            new FluidStack[0],
                            size.ticks(),
                            BATH_POWER));
                }
            } else {
                // Loader_Recipes_Ores names Firestone first; a retired reagent material is skipped, not fatal.
                String[] reagents = flag == MaterialProcessingFlag.WASH_PERSULFATE
                        ? new String[] {"SodiumPersulfate", "PotassiumPersulfate"}
                        : new String[] {"Firestone", "Pyrotheum", "Octine"};
                for (String reagentName : reagents) {
                    for (BathShape shape : bathShapes()) {
                        ItemStack reagent =
                                directForm(shape.reagent(), GTMaterialRegistry.get(reagentName), shape.reagentCount());
                        if (reagent.isEmpty()) continue;
                        var outputs = bathOutputs(m, product, shape.outputSize());
                        if (outputs == null) continue;
                        FluidStack[] steam = new FluidStack[0];
                        if (flag == MaterialProcessingFlag.WASH_FIRESTONE) {
                            FluidStack fluid = fluid("Steam", shape.outputSize().steamMb());
                            if (fluid.isEmpty()) continue;
                            steam = new FluidStack[] {fluid};
                        }
                        ItemStack input = directForm(shape.input(), m, shape.inputCount());
                        if (input.isEmpty()) continue;
                        for (FluidStack fluid : waters(shape.outputSize().waterMb())) {
                            out.add(new Definition(
                                    MachineRecipeMaps.Bath,
                                    REAGENT_BATH_OPTIMIZE,
                                    new ItemStack[] {input.copy(), reagent.copy()},
                                    copies(outputs),
                                    new long[0],
                                    new FluidStack[] {fluid},
                                    copies(steam),
                                    shape.outputSize().ticks(),
                                    BATH_POWER));
                        }
                    }
                }
            }
        }
    }

    private static List<FluidStack> waters(int amount) {
        var result = new ArrayList<FluidStack>(WATERS.length);
        for (String water : WATERS) {
            FluidStack fluid = fluid(water, amount);
            if (!fluid.isEmpty()) result.add(fluid);
        }
        return result;
    }

    private static FluidStack fluid(String field, int amount) {
        if (amount <= 0) return FluidStack.EMPTY;
        FluidStack stack = GTFluids.stack(field, amount);
        return stack == null || stack.isEmpty() ? FluidStack.EMPTY : stack;
    }

    private static ItemStack[] bathOutputs(GTMaterial m, GTMaterial product, Size size) {
        var counts = size == Size.WHOLE ? WHOLE_BATH_BYPRODUCT_COUNTS : TINY_BATH_BYPRODUCT_COUNTS;
        var outputs = new ItemStack[counts.size() + 1];
        ItemStack main = purifiedForm(size, m, 1);
        if (main.isEmpty()) return null;
        outputs[0] = main;
        for (int i = 0; i < counts.size(); i++) {
            ItemStack fine = purifiedForm(Size.TINY, product, counts.get(i));
            if (fine.isEmpty()) return null;
            outputs[i + 1] = fine;
        }
        return outputs;
    }

    private static ItemStack[] copies(ItemStack[] values) {
        return Arrays.stream(values).map(ItemStack::copy).toArray(ItemStack[]::new);
    }

    private static FluidStack[] copies(FluidStack[] values) {
        return Arrays.stream(values).map(FluidStack::copy).toArray(FluidStack[]::new);
    }
}
