package gregtech.content.recipe;

import gregtech.api.addon.recipe.MaterialUnitIngredient.Rounding;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.recipe.MaterialUnitRecipe;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeInputs;
import gregtech.engine.recipe.RecipeMap;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/** Fold proven 144 mB/U recoveries, retaining each physical item's composition guard and batch. */
final class MoltenMetalUnitRecipes {
    private record Key(GTMaterial material, Fluid fluid, long power) {}

    private record Input(ItemStack item, long units, long ticks, int fluidAmount, Predicate<ItemStack> guard) {}

    private static final List<MaterialUnitRecipe> OWNED = new ArrayList<>();
    private static MoltenMetalUnitRecipes collecting;

    private final RecipeMap map;
    private final Map<Key, LinkedHashMap<Item, Input>> groups = new LinkedHashMap<>();

    static List<Recipe> owned() {
        return OWNED.stream().map(rule -> rule.template).toList();
    }

    static void clear() {
        for (var rule : OWNED) rule.remove();
        OWNED.clear();
        collecting = null;
    }

    static void begin() {
        clear();
        collecting = new MoltenMetalUnitRecipes(MachineRecipeMaps.Smelter);
    }

    MoltenMetalUnitRecipes(RecipeMap map) {
        this.map = map;
        var folded = new ArrayList<Recipe>();
        for (Recipe row : map.recipeRows) {
            if (row.fakeRecipe
                    || !row.enabled
                    || row.hidden
                    || row.itemInputs.length != 1
                    || row.itemOutputs.length != 0
                    || row.fluidInputs.length != 0
                    || row.fluidOutputs.length != 1
                    || row.hasGroupedInputs()
                    || row.isCatalystInput(0)
                    || row.itemInputs[0].getCount() != 1
                    || row.hasRuntimeResolver()
                    || row.priority != 0
                    || row.specialValue != 0) continue;
            // A unit source stores one batch per item. Leave competing domains static: even a
            // currently unaffordable batch may win when the count, stack data or fluid changes.
            if (map.admissionCandidates(row.itemInputs[0]).stream()
                    .anyMatch(other -> other != row && !other.fakeRecipe)) continue;
            if (add(
                    row.itemInputs[0],
                    row.fluidOutputs[0],
                    row.durationTicks,
                    row.energyPerTick,
                    stack -> row.enabled && RecipeInputs.acceptsItem(row, 0, stack))) folded.add(row);
        }
        map.removeAll(folded);
    }

    static boolean collect(ItemStack input, FluidAmount output, long ticks, long power, Predicate<ItemStack> proof) {
        return collecting != null && collecting.add(input, output, ticks, power, proof);
    }

    boolean add(ItemStack input, FluidAmount output, long ticks, long power, Predicate<ItemStack> proof) {
        var material = inputMaterial(input, output);
        if (material == null) return false;
        long units = inputUnits(input, material);
        var key = new Key(material, output.fluid(), power);
        groups.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
                .putIfAbsent(input.getItem(), new Input(input.copy(), units, ticks, output.amountInt(), proof));
        return true;
    }

    private static boolean isBullet(ItemStack stack) {
        var form = ItemMaterialForms.itemForm(stack);
        if (form != null && form.prefix().getName().toLowerCase(Locale.ROOT).startsWith("bullet")) return true;
        var path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.startsWith("bullet_") || path.startsWith("bulletgt");
    }

    private static GTMaterial inputMaterial(ItemStack input, FluidAmount output) {
        if (input.isEmpty() || output.isEmpty() || isBullet(input)) return null;
        var composition = ItemMaterialRegistry.get(input).orElse(null);
        if (composition == null || composition.components().isEmpty()) return null;
        var fluid = gregtech.content.registry.GTFluids.entryForFluid(output.fluid());
        if (fluid == null || !fluid.registryName().startsWith("molten.")) return null;
        String key = fluid.materialKey() != null
                ? fluid.materialKey()
                : gregtech.content.data.RegisteredFluids.boundMaterial(fluid.registryName());
        if (key == null) return null;
        GTMaterial material =
                gregtech.engine.material.GTMaterialRegistry.get(key).resolve();
        // A crate's wood and an arrow's shaft are not recovered as metal. Only count
        // the component actually represented by the already-admitted fluid output.
        long units = inputUnits(input, material);
        if (!material.isValid() || units <= 0) return null;
        long reference = referenceMillibuckets(material);
        if (java.math.BigInteger.valueOf(units)
                        .multiply(java.math.BigInteger.valueOf(input.getCount()))
                        .multiply(java.math.BigInteger.valueOf(reference))
                        .compareTo(java.math.BigInteger.valueOf(output.amount())
                                .multiply(java.math.BigInteger.valueOf(GTValues.U)))
                != 0) return null;
        if (GTItems.getStack(MaterialPrefix.unit, material, 1).isEmpty()) return null;
        return material;
    }

    /**
     * The molten material's reviewed millibucket reference, not a global constant. The chemistry
     * resolver reads the same binding, so a material with an explicit unit reference stays exact.
     */
    private static int referenceMillibuckets(GTMaterial material) {
        return gregtech.engine.recipe.chem.MaterialFluidBinding.find(
                        material.getName(), gregtech.engine.recipe.chem.FluidPhase.LIQUID)
                .map(gregtech.engine.recipe.chem.MaterialFluidBinding::referenceMillibuckets)
                .orElse(144);
    }

    private static long inputUnits(ItemStack input, GTMaterial material) {
        var composition = ItemMaterialRegistry.get(input).orElse(null);
        if (composition == null) return 0;
        return composition.components().stream()
                .filter(component -> component.material().resolve() == material)
                .mapToLong(component -> component.amount())
                .sum();
    }

    static void finish() {
        collecting.publish(OWNED);
        collecting = null;
    }

    void publish(List<MaterialUnitRecipe> owned) {
        // A generated recovery is a fallback. Check the actual batch before publishing any
        // templates so the static index stays valid for the entire pass.
        for (var sources : groups.values())
            sources.values()
                    .removeIf(input -> map.findStaticRecipe(List.of(input.item), List.of(), row -> true) != null);
        int physical = 0;
        for (var entry : groups.entrySet()) {
            Key key = entry.getKey();
            var inputs = entry.getValue().values();
            if (inputs.isEmpty()) continue;
            Input reference = inputs.stream()
                    .filter(input -> input.units == GTValues.U && input.item.getCount() == 1)
                    .findFirst()
                    .orElse(inputs.iterator().next());
            long ticks = java.math.BigInteger.valueOf(reference.ticks)
                    .multiply(java.math.BigInteger.valueOf(GTValues.U))
                    .add(java.math.BigInteger.valueOf(reference.units)
                            .multiply(java.math.BigInteger.valueOf(reference.item.getCount()))
                            .subtract(java.math.BigInteger.ONE))
                    .divide(java.math.BigInteger.valueOf(reference.units)
                            .multiply(java.math.BigInteger.valueOf(reference.item.getCount())))
                    .longValueExact();
            var template = new Recipe(
                    new ItemStack[] {GTItems.getStack(MaterialPrefix.unit, key.material, 1)},
                    new ItemStack[0],
                    null,
                    null,
                    new FluidAmount[] {FluidAmount.of(key.fluid, referenceMillibuckets(key.material))},
                    Math.max(1, ticks),
                    key.power,
                    0);
            var rule = new MaterialUnitRecipe(template, 0, key.material, GTValues.U, Rounding.EXACT_RATIO);
            for (Input input : inputs)
                rule.source(input.item, input.units, input.guard, input.ticks, input.fluidAmount);
            if (rule.publish(map) != null) {
                owned.add(rule);
                physical += inputs.size();
            }
        }
        com.mojang.logging.LogUtils.getLogger()
                .info(
                        "[gregtech] Smelter molten-metal unit rules: {} physical inputs -> {} rules",
                        physical,
                        owned.size());
    }
}
