package gregtech.content.recipe;

import gregtech.api.internal.material.MaterialBridge;

import com.mojang.logging.LogUtils;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialComponent;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.SmeltingMaterialHelper;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.MaterialFluidUnits;
import gregtech.engine.inventory.ContainerShapeLike;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeCatalystLike;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.recipe.SourceRecyclingMath;
import gregtech.engine.recipe.UnitConversion;
import gregtech.engine.stack.StackCompat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}
import org.slf4j.Logger;

/**
 * Unified thermal recycling (Melter and Smelter) for static 1U material inputs and dynamic
 * recyclable {@link ItemMaterialRegistry} compositions.
 *
 * <p>For each item composition, every component contributes its weight while meltable,
 * non-blacklisted components convert into smelting target units. Only items whose converted
 * targets resolve to a single live liquid phase emit a Smelter row (and a Melter row when the
 * target allows furnace smelting or is Calcite).</p>
 */
final class SharedThermalRecyclingRows {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long SOURCE_UNIT = GTValues.U;
    private static final long POWER = 16L;
    private static final long ENVIRONMENT_TEMPERATURE = 293L;

    private static final Map<RecipeMap, Set<Recipe>> OWNED = new IdentityHashMap<>();
    private static boolean initialized;

    private SharedThermalRecyclingRows() {}

    static void initialize() {
        if (initialized) throw new IllegalStateException("Thermal recycling rows initialized twice");
        initialized = true;
    }

    static Set<Recipe> owned() {
        var result = Collections.newSetFromMap(new IdentityHashMap<Recipe, Boolean>());
        OWNED.values().forEach(result::addAll);
        return Collections.unmodifiableSet(result);
    }

    static void clear() {
        OWNED.forEach((map, rows) -> rows.forEach(map::unlink));
        OWNED.clear();
    }

    static void rebuild() {
        if (!initialized) return;
        var plannedRows = new ArrayList<Row>();
        for (var candidate : candidates()) {
            plannedRows.addAll(plan(candidate.stack(), candidate.components()));
        }
        clear();
        int rows = 0;
        try {
            for (var row : plannedRows) {
                Recipe accepted = row.admit();
                if (accepted != null) {
                    OWNED.computeIfAbsent(row.map(), ignored -> Collections.newSetFromMap(new IdentityHashMap<>()))
                            .add(accepted);
                    rows++;
                }
            }
        } catch (RuntimeException | Error failure) {
            clear();
            throw failure;
        }
        LOGGER.info("[gregtech] Thermal recycling input rows: {} accepted, {} owned", rows, owned().size());
    }

    /** Publishes static 1U native thermal recycling rows during {@link OreProcessingRecipeLoader}. */
    static void emitStatic(ItemStack input) {
        if (input == null || input.isEmpty()) return;
        var data = ItemMaterialRegistry.get(input).orElse(null);
        if (data == null || data.components().isEmpty()) return;
        for (var row : plan(input, data.components())) {
            row.admitStatic();
        }
    }

    static void smeltingInputs(BiConsumer<ItemStack, FluidStack> visitor) {
        if (!initialized) return;
        for (var candidate : candidates()) {
            for (var row : plan(candidate.stack(), candidate.components())) {
                if (row.map() == MachineRecipeMaps.Smelter) {
                    visitor.accept(row.input(), row.output());
                }
            }
        }
    }

    private record Row(RecipeMap map, ItemStack input, FluidStack output, long ticks) {
        Recipe admit() {
            if (map == MachineRecipeMaps.Smelter
                    && MoltenMetalUnitRecipes.collect(
                            input, output, ticks, POWER, SharedThermalRecyclingRows::acceptsRuntimeStack)) {
                return null;
            }
            var recipe = RecipeBuilder.of(POWER, ticks)
                    .optimize(true)
                    .itemInputs(input.copy())
                    .fluidOutputs(output.copy())
                    .build();
            return recipe == null
                    ? null
                    : RecoveryRecipePublisher.publishIsolated(
                            map,
                            RecoveryRecipePublisher.generic(
                                    recipe.withMaterialRecovery()
                                            .withItemInputGuard(0, SharedThermalRecyclingRows::acceptsRuntimeStack)
                                            .withSource("recovery:thermal-generic"),
                                    "thermal-recycling"));
        }

        void admitStatic() {
            var recipe = RecipeBuilder.of(POWER, ticks)
                    .optimize(true)
                    .itemInputs(input.copy())
                    .fluidOutputs(output.copy())
                    .build();
            if (recipe == null) return;
            RecoveryRecipePublisher.publish(
                    map,
                    RecoveryRecipePublisher.explicit(
                            recipe.withMaterialRecovery()
                                    .withItemInputGuard(0, SharedThermalRecyclingRows::acceptsRuntimeStack)
                                    .withSource("recovery:thermal-native"),
                            "thermal-native"));
        }
    }

    private record Candidate(ItemStack stack, List<MaterialComponent> components) {}

    private static List<Candidate> candidates() {
        var out = new ArrayList<Candidate>();
        var materialItems = new ArrayList<>(ItemMaterialRegistry.entries().entrySet());
        materialItems.sort(Comparator.comparing(entry -> BuiltInRegistries.ITEM.getKey(entry.getKey()).toString()));
        for (var entry : materialItems) {
            Item item = entry.getKey();
            ItemComposition data = entry.getValue();
            if (data == null || data.components().isEmpty()) continue;
            MaterialPrefix prefix = data.prefix();
            if (!allows(prefix)) continue;
            if (data.material() != null && containerForm(prefix) && !"Empty".equals(data.material().getName()))
                continue;
            // Every component counts: duration is weighted by total item mass.
            out.add(new Candidate(new ItemStack(item), data.components()));
        }
        return out;
    }

    private static boolean allows(MaterialPrefix prefix) {
        if (prefix == null) return true;
        return RecoveryFormCatalog.thermal(PrefixRegistry.sourceName(prefix.getName()));
    }

    /** Fluid/tube container forms: reject filled containers, keep only the empty item. */
    private static boolean containerForm(MaterialPrefix prefix) {
        if (prefix == null) return false;
        return RecoveryFormCatalog.container(PrefixRegistry.sourceName(prefix.getName()));
    }

    private static boolean eligibleItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ItemStack copy = stack.copyWithCount(1);
        if (copy.isDamaged()
                || copy.isDamageableItem()
                || copy.getMaxDamage() != 0
                || ItemMaterialRegistry.hasStoredContents(copy)
                || !ItemMaterialRegistry.canRecover(copy)
                || copy.getItem() instanceof RecipeCatalystLike
                || copy.getItem() instanceof ContainerShapeLike
                || copy.hasCraftingRemainingItem()
                || !copy.getCraftingRemainingItem().isEmpty()) {
            return false;
        }
        var handler = StackCompat.fluidHandler(copy);
        if (handler != null) {
            int tanks = handler.getTanks();
            if (tanks < 0) return false;
            for (int tank = 0; tank < tanks; tank++) {
                if (handler.getTankCapacity(tank) != 0) return false;
            }
        }
        return true;
    }

    private static boolean acceptsRuntimeStack(ItemStack offered) {
        return offered != null
                && !offered.isEmpty()
                && !offered.isDamaged()
                && !ItemMaterialRegistry.hasStoredContents(offered)
                && ItemMaterialRegistry.canRecover(offered);
    }

    private static List<Row> plan(ItemStack stack, List<MaterialComponent> components) {
        var targetUnits = new LinkedHashMap<GTMaterial, Long>();
        double weight = 0;
        try {
            for (MaterialComponent component : components) {
                GTMaterial material = component.material().resolve();
                if (!valid(material)) return List.of();
                weight += SourceRecyclingMath.materialWeight(material.getDensity(), component.amount(), SOURCE_UNIT);
                if (!material.has(MaterialProperty.MELTING)
                        || MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.BLACKLISTED_SMELTER))
                    continue;
                var declared = MaterialBridge.currentSmelting(material).orElse(null);
                if (declared == null || declared.amount() <= 0) continue;
                GTMaterial target = GTMaterialRegistry.get(declared.material().name()).resolve();
                if (!valid(target)) return List.of();
                long units = SourceRecyclingMath.targetUnits(component.amount(), SOURCE_UNIT, declared.amount());
                if (units > 0) targetUnits.merge(target, units, Math::addExact);
            }
        } catch (IllegalArgumentException | ArithmeticException invalid) {
            return List.of();
        }

        var phases = new ArrayList<PhaseCandidate>();
        for (var entry : targetUnits.entrySet()) {
            GTMaterial target = entry.getKey();
            var binding = MaterialFluidUnits.thermalLiquid(target).orElse(null);
            if (binding == null) continue;
            FluidStack sample = GTFluids.stack(binding.fluidField(), 1);
            if (sample == null || sample.isEmpty()) continue;
            phases.add(new PhaseCandidate(target, entry.getValue(), binding, sample));
        }
        // Keep only items whose melted components resolve to a single live liquid phase.
        if (phases.size() != 1) return List.of();

        var chosen = phases.get(0);
        int millibuckets;
        long ticks;
        try {
            millibuckets = UnitConversion.fluidAmount(
                    chosen.binding().referenceUnits(),
                    chosen.binding().referenceMillibuckets(),
                    chosen.targetUnits(),
                    false);
            if (millibuckets <= 0) return List.of();
            int fluidTemperature = chosen.sample().getFluid().getFluidType().getTemperature(chosen.sample());
            ticks = SourceRecyclingMath.weightedTicks(
                    weight,
                    chosen.target().getMeltingPoint(),
                    fluidTemperature,
                    ENVIRONMENT_TEMPERATURE,
                    millibuckets,
                    chosen.sample().getFluid() == Fluids.LAVA);
        } catch (IllegalArgumentException | ArithmeticException invalid) {
            return List.of();
        }

        if (!eligibleItem(stack)) return List.of();

        FluidStack output = chosen.sample().copy();
        output.setAmount(millibuckets);
        GTMaterial targetSmelt = chosen.target().getTargetSmeltingMaterial();
        boolean calcite = "Calcite".equals(chosen.target().getName())
                || (targetSmelt != null && targetSmelt.isValid() && "Calcite".equals(targetSmelt.resolve().getName()));
        boolean melter = MaterialInfoRegistry.hasProcessingFlag(chosen.target(), MaterialProcessingFlag.FURNACE)
                || calcite;

        var rows = new ArrayList<Row>(2);
        if (melter) rows.add(new Row(MachineRecipeMaps.Melter, stack, output.copy(), ticks));
        rows.add(new Row(MachineRecipeMaps.Smelter, stack, output.copy(), ticks));
        return rows;
    }

    private record PhaseCandidate(
            GTMaterial target, long targetUnits, MaterialFluidUnits.Binding binding, FluidStack sample) {}

    private static boolean valid(GTMaterial material) {
        return material != null && material.isValid() && !material.has(MaterialProperty.ANTIMATTER);
    }
}
