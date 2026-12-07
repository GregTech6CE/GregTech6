package gregtech.content.recipe;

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
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.recipe.SourceRecyclingMath;
import gregtech.engine.recipe.UnitConversion;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;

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
    private static final List<Deferred> DEFERRED = new ArrayList<>();
    private static boolean initialized;

    record Deferred(String source, String reason) {}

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

    static List<Deferred> deferred() {
        return List.copyOf(DEFERRED);
    }

    static void clear() {
        OWNED.forEach((map, rows) -> rows.forEach(map::unlink));
        OWNED.clear();
        DEFERRED.clear();
    }

    static void rebuild() {
        if (!initialized) return;
        var plannedRows = new ArrayList<Row>();
        var plannedDeferred = new ArrayList<Deferred>();
        for (var candidate : candidates()) {
            var outcome = plan(candidate.stack(), candidate.prefix(), candidate.components());
            if (outcome.action() == Action.DEFERRED) {
                plannedDeferred.add(new Deferred(candidate.name(), outcome.reason().name()));
                continue;
            }
            plannedRows.addAll(outcome.rows());
        }
        clear();
        DEFERRED.addAll(plannedDeferred);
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
        var reasons = new TreeMap<String, Integer>();
        for (Deferred deferred : DEFERRED) reasons.merge(deferred.reason(), 1, Integer::sum);
        LOGGER.info(
                "[gregtech] Thermal recycling input rows: {} accepted, {} deferred {}, {} owned",
                rows, DEFERRED.size(), reasons, owned().size());
        for (int i = 0; i < Math.min(8, DEFERRED.size()); i++)
            LOGGER.info("[gregtech] Thermal deferred {}: {}", DEFERRED.get(i).source(), DEFERRED.get(i).reason());
    }

    /** Publishes static 1U native thermal recycling rows during {@link OreProcessingRecipeLoader}. */
    static void emitStatic(ItemStack input) {
        if (input == null || input.isEmpty()) return;
        var data = ItemMaterialRegistry.get(input).orElse(null);
        if (data == null || data.components().isEmpty()) return;
        var outcome = plan(input, data.prefix(), data.components());
        if (outcome.action() != Action.ROWS) return;
        for (var row : outcome.rows()) {
            row.admitStatic();
        }
    }

    static void smeltingInputs(BiConsumer<ItemStack, FluidStack> visitor) {
        if (!initialized) return;
        for (var candidate : candidates()) {
            for (var row : plan(candidate.stack(), candidate.prefix(), candidate.components()).rows()) {
                if (row.map() == MachineRecipeMaps.Smelter) {
                    visitor.accept(row.input(), row.output());
                }
            }
        }
    }

    private enum Action { ROWS, NO_ROW, DEFERRED }

    private enum Reason {
        INVALID_MATERIAL,
        DECLARED_PROCESS_MISSING,
        INVALID_RUNTIME_STATS,
        UNVERIFIED_INPUT_BEHAVIOR
    }

    private record Outcome(Action action, Reason reason, List<Row> rows) {
        static Outcome ok(List<Row> rows) { return new Outcome(Action.ROWS, null, List.copyOf(rows)); }
        static Outcome none() { return new Outcome(Action.NO_ROW, null, List.of()); }
        static Outcome deferred(Reason reason) { return new Outcome(Action.DEFERRED, reason, List.of()); }
    }

    private record Row(RecipeMap map, ItemStack input, FluidStack output, long ticks, RecoveryInputProof proof) {
        Recipe admit() {
            if (map == MachineRecipeMaps.Smelter && MoltenMetalUnitRecipes.collect(
                    input, output, ticks, POWER, proof::matches)) return null;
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
                                            .withItemInputGuard(0, proof::matches)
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
                                    .withItemInputGuard(0, proof::matches)
                                    .withSource("recovery:thermal-native"),
                            "thermal-native"));
        }
    }

    private record Candidate(ItemStack stack, MaterialPrefix prefix, List<MaterialComponent> components) {
        String name() { return stack.getHoverName().getString(); }
    }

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
            out.add(new Candidate(new ItemStack(item), prefix, data.components()));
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

    private static Outcome plan(ItemStack stack, MaterialPrefix prefix, List<MaterialComponent> components) {
        var targetUnits = new LinkedHashMap<GTMaterial, Long>();
        double weight = 0;
        try {
            for (MaterialComponent component : components) {
                GTMaterial material = component.material().resolve();
                if (!valid(material)) return Outcome.deferred(Reason.INVALID_MATERIAL);
                weight += SourceRecyclingMath.materialWeight(material.getDensity(), component.amount(), SOURCE_UNIT);
                if (!material.has(MaterialProperty.MELTING)
                        || MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.BLACKLISTED_SMELTER))
                    continue;
                var declared = SmeltingMaterialHelper.target(material).orElse(null);
                if (declared == null || declared.amount() <= 0) continue;
                GTMaterial target = GTMaterialRegistry.get(declared.material().name()).resolve();
                if (!valid(target)) return Outcome.deferred(Reason.DECLARED_PROCESS_MISSING);
                long units = SourceRecyclingMath.targetUnits(component.amount(), SOURCE_UNIT, declared.amount());
                if (units > 0) targetUnits.merge(target, units, Math::addExact);
            }
        } catch (IllegalArgumentException | ArithmeticException invalid) {
            return Outcome.deferred(Reason.INVALID_RUNTIME_STATS);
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
        if (phases.size() != 1) return Outcome.none();

        var chosen = phases.get(0);
        int millibuckets;
        long ticks;
        try {
            millibuckets = UnitConversion.fluidAmount(
                    chosen.binding().referenceUnits(),
                    chosen.binding().referenceMillibuckets(),
                    chosen.targetUnits(),
                    false);
            if (millibuckets <= 0) return Outcome.none();
            int fluidTemperature = chosen.sample().getFluid().getFluidType().getTemperature(chosen.sample());
            ticks = SourceRecyclingMath.weightedTicks(
                    weight,
                    chosen.target().getMeltingPoint(),
                    fluidTemperature,
                    ENVIRONMENT_TEMPERATURE,
                    millibuckets,
                    chosen.sample().getFluid() == Fluids.LAVA);
        } catch (IllegalArgumentException | ArithmeticException invalid) {
            return Outcome.deferred(Reason.INVALID_RUNTIME_STATS);
        }

        var proof = RecoveryInputProof.capture(stack, prefix, components);
        if (proof == null) return Outcome.deferred(Reason.UNVERIFIED_INPUT_BEHAVIOR);

        FluidStack output = chosen.sample().copy();
        output.setAmount(millibuckets);
        GTMaterial targetSmelt = chosen.target().getTargetSmeltingMaterial();
        boolean calcite = "Calcite".equals(chosen.target().getName())
                || (targetSmelt != null && targetSmelt.isValid() && "Calcite".equals(targetSmelt.resolve().getName()));
        boolean melter = MaterialInfoRegistry.hasProcessingFlag(chosen.target(), MaterialProcessingFlag.FURNACE)
                || calcite;

        var rows = new ArrayList<Row>(2);
        if (melter) rows.add(new Row(MachineRecipeMaps.Melter, stack, output.copy(), ticks, proof));
        rows.add(new Row(MachineRecipeMaps.Smelter, stack, output.copy(), ticks, proof));
        return Outcome.ok(rows);
    }

    private record PhaseCandidate(
            GTMaterial target, long targetUnits, MaterialFluidUnits.Binding binding, FluidStack sample) {}

    private static boolean valid(GTMaterial material) {
        return material != null && material.isValid() && material.resolve() == material
                && !material.has(MaterialProperty.ANTIMATTER)
                && GTMaterialRegistry.get(material.getId()) == material
                && GTMaterialRegistry.get(material.getName()) == material;
    }
}
