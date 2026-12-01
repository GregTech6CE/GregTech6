package gregtech.content.recipe;

import gregtech.compat.common.WorkstationGroup;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.registry.BehaviorMachineRegistration;
import gregtech.content.registry.FuelGeneratorRegistration;
import gregtech.content.registry.GTBasicMachines;
import gregtech.content.registry.GTBurningBoxes;
import gregtech.content.registry.GTSmeltery;
import gregtech.content.tool.OpenVesselRules;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.stack.StackCompat;
import java.util.*;
import net.minecraft.world.item.ItemStack;

/** One machine-to-recipe index feeds both category icons and rotating viewer workstation groups. */
public final class RecipeMachines {
    public static net.minecraft.world.level.block.Block machine(String id) {
        return GTBasicMachines.all().stream()
                .filter(h -> h.get().basicSpec().id().equals(id)
                        && "gt6ce".equals(h.get().basicSpec().namespace()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing native machine: " + id))
                .get();
    }

    private RecipeMachines() {}

    /**
     * Collects sidebar workstations grouped by machine family so variants differing only in
     * material or voltage tier share one rotating slot while remaining individually searchable.
     */
    public static Map<RecipeMap, List<WorkstationGroup>> collectGroups() {
        var accumulator = new GroupAccumulator();

        for (var entry : GTBasicMachines.all()) {
            if (!entry.isBound()) continue;
            var spec = entry.get().basicSpec();
            if ("fusionreactor".equals(spec.machineName())) continue;
            String key = "basic:" + spec.namespace() + ":" + spec.machineName();
            accumulator.add(spec.recipeMap(), key, new ItemStack(entry.get()));
        }

        for (var entry : gregtech.content.registry.GTManualStations.MANUAL) {
            if (!entry.isBound()) continue;
            var kind = entry.get().kind();
            accumulator.add(
                    kind.recipeMap(), "manual:" + kind.name().toLowerCase(Locale.ROOT), new ItemStack(entry.get()));
        }

        for (var entry : gregtech.content.registry.GTManualStations.VESSELS) {
            if (!entry.isBound()) continue;
            var tool = entry.get();
            var profile = OpenVesselRules.profile(tool.toolId());
            accumulator.add(MachineRecipeMaps.forOpenVessel(profile), "vessel:" + tool.toolId(), new ItemStack(tool));
        }

        for (var entry : gregtech.content.registry.GTManualStations.ANVILS) {
            if (!entry.isBound()) continue;
            var stack = new ItemStack(entry.get());
            accumulator.add(MachineRecipeMaps.Anvil, "anvil", stack);
            accumulator.add(MachineRecipeMaps.AnvilBendSmall, "anvil", stack);
            accumulator.add(MachineRecipeMaps.AnvilBendBig, "anvil", stack);
        }

        for (var entry : GTSmeltery.crucibles()) {
            if (!entry.isBound()) continue;
            var stack = new ItemStack(entry.get());
            accumulator.add(MachineRecipeMaps.CrucibleAlloying, "smelting_crucible", stack);
            accumulator.add(MachineRecipeMaps.CrucibleSmelting, "smelting_crucible", stack);
        }

        for (var entry : FuelGeneratorRegistration.all()) {
            if (!entry.isPresent()) continue;
            var block = entry.get();
            String key = "addon_fuel:"
                    + block.accepted().addonId()
                    + ":"
                    + block.declaration().casing().machineType();
            accumulator.add(RecipeMap.RECIPE_MAPS.get(block.declaration().fuelMap()), key, new ItemStack(block));
        }

        for (var entry : BehaviorMachineRegistration.all()) {
            if (!entry.isPresent()) continue;
            var block = entry.get();
            var names = block.declaration().recipeMaps();
            if (names == null || names.isEmpty()) continue;
            String key = "addon_behavior:"
                    + block.accepted().addonId()
                    + ":"
                    + block.declaration().casing().machineType();
            var stack = new ItemStack(block);
            for (String name : names) {
                if (name == null) continue;
                accumulator.add(RecipeMap.RECIPE_MAPS.get(name), key, stack);
            }
        }

        for (var entry : GTBurningBoxes.fuelBoxes()) {
            var box = entry.get();
            var map = switch (box.fuelType()) {
                case LIQUID -> gregtech.content.data.FuelRecipeMaps.Burn;
                case GAS -> gregtech.content.data.FuelRecipeMaps.Gas;
                case FLUIDIZED_BED -> gregtech.content.data.FuelRecipeMaps.FluidBed;
                default -> null;
            };
            String key = "burning_box:"
                    + box.fuelType().name().toLowerCase(Locale.ROOT)
                    + (box.dense() ? ":dense" : ":regular");
            accumulator.add(map, key, new ItemStack(box));
        }

        for (var entry : gregtech.content.multiblock.GasTurbineDefinitions.blocks())
            accumulator.add(gregtech.content.data.FuelRecipeMaps.Gas, "large_gas_turbine", new ItemStack(entry.get()));

        accumulator.add(
                MachineRecipeMaps.CokeOven,
                "coke_oven_main",
                new ItemStack(gregtech.content.registry.GTMultiblocks.COKE_OVEN_MAIN.get()));
        accumulator.add(
                gregtech.content.data.FuelRecipeMaps.Hot,
                "heat_exchanger_main",
                new ItemStack(gregtech.content.registry.GTMultiblocks.HEAT_EXCHANGER_MAIN.get()));
        for (var exchanger : gregtech.content.registry.GTHeatExchangers.all()) {
            var block = exchanger.get();
            String key = block.spec().dense() ? "heat_exchanger:dense" : "heat_exchanger:regular";
            accumulator.add(gregtech.content.data.FuelRecipeMaps.Hot, key, new ItemStack(block));
        }

        accumulator.add(
                MachineRecipeMaps.Fusion, "basic:gt6ce:fusionreactor", new ItemStack(machine("fusion_reactor_main")));

        accumulator.add(
                MachineRecipeMaps.CryoDistillationTower,
                "cryo_distillation_main",
                new ItemStack(gregtech.content.registry.GTMultiblocks.CRYO_DISTILLATION_MAIN.get()));

        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (item instanceof gregtech.content.item.GTToolItem tool
                    && tool.toolType() == gregtech.engine.tool.GTToolType.HARD_HAMMER)
                accumulator.add(
                        MachineRecipeMaps.Hammer,
                        "hard_hammer",
                        gregtech.content.item.GTToolItem.create(
                                tool.toolType(),
                                gregtech.content.material.Materials.Steel,
                                gregtech.engine.material.GTMaterialRegistry.get("Birch")));
            if (!(item instanceof net.minecraft.world.item.BlockItem block)) continue;
            if (block.getBlock() instanceof gregtech.content.block.misc.AutoHammerBlock)
                accumulator.add(MachineRecipeMaps.Hammer, "auto_hammer", new ItemStack(item));
            if (block.getBlock() instanceof gregtech.content.block.machine.LargeCrucibleControllerBlock) {
                var stack = new ItemStack(item);
                accumulator.add(MachineRecipeMaps.CrucibleAlloying, "large_crucible", stack);
                accumulator.add(MachineRecipeMaps.CrucibleSmelting, "large_crucible", stack);
            }
            if (block.getBlock() instanceof gregtech.content.block.machine.EngineBlock engine
                    && engine.engineType() == gregtech.engine.machine.EngineType.DIESEL)
                accumulator.add(gregtech.content.data.FuelRecipeMaps.Engine, "engine:diesel", new ItemStack(item));
        }
        return accumulator.build();
    }

    private static final class GroupAccumulator {
        private final Map<RecipeMap, Map<String, List<ItemStack>>> grouped = new LinkedHashMap<>();
        private final Map<RecipeMap, List<ItemStack>> seenPerMap = new LinkedHashMap<>();

        void add(RecipeMap map, String groupKey, ItemStack stack) {
            if (map == null || stack == null || stack.isEmpty()) return;
            var seen = seenPerMap.computeIfAbsent(map, ignored -> new ArrayList<>());
            if (seen.stream().anyMatch(existing -> StackCompat.sameItem(existing, stack))) return;
            seen.add(stack);
            grouped.computeIfAbsent(map, ignored -> new LinkedHashMap<>())
                    .computeIfAbsent(groupKey, ignored -> new ArrayList<>())
                    .add(stack);
        }

        Map<RecipeMap, List<WorkstationGroup>> build() {
            var result = new LinkedHashMap<RecipeMap, List<WorkstationGroup>>(grouped.size());
            for (var entry : grouped.entrySet()) {
                var list = new ArrayList<WorkstationGroup>(entry.getValue().size());
                for (var group : entry.getValue().entrySet())
                    list.add(new WorkstationGroup(group.getKey(), group.getValue()));
                result.put(entry.getKey(), List.copyOf(list));
            }
            return result;
        }
    }
}
