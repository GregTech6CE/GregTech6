package gregtech.gametest;

import gregtech.api.addon.machine.*;
import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.api.addon.recipe.RecipeMachine;
import gregtech.api.addon.recipe.RecipeTable;
import gregtech.api.energy.EnergyInput;
import gregtech.api.energy.EnergyType;
import gregtech.api.machine.MachineCasing;
import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.*;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

/** Test-only external consumer. Declarations and recipes use only the public API. */
public final class StructureApiTestAddon implements AddonMachineContributor {
    private static final String MAP = "gt6ce_api_test.processing";

    @Override
    public String addonId() {
        return "gt6ce_api_test";
    }

    @Override
    public List<RecipeTable> recipeTables() {
        return List.of(RecipeTable.machine(MAP)
                .title("Test processing")
                .gui("minecraft:textures/gui/container/furnace.png")
                .inputItems(2)
                .outputItems(2)
                .inputFluids(2)
                .outputFluids(2)
                .minimalInputItems(1)
                .minimalInputFluids(1)
                .build());
    }

    static void registerRecipes() {
        var map = AddonRecipes.map(MAP);
        map.add(AddonRecipes.Line.builder()
                .itemInputs(new ItemStack(Items.IRON_INGOT))
                .fluidInputs(AddonFluidStack.of(Fluids.WATER, 100))
                .itemOutputs(new ItemStack(Items.COPPER_INGOT))
                .duration(1)
                .energyPerTick(32)
                .build());
        map.add(AddonRecipes.Line.builder()
                .itemInputs(new ItemStack(Items.COAL))
                .fluidInputs(AddonFluidStack.of(Fluids.LAVA, 250))
                .itemOutputs(new ItemStack(Items.DIAMOND))
                .duration(1)
                .energyPerTick(32)
                .build());
    }

    @Override
    public List<LayoutPart> layoutParts() {
        var input = EnergyInput.builder(EnergyType.EU, 32)
                .range(1, 64)
                .faces(MachineFace.FRONT)
                .capacity(128)
                .build();
        return List.of(LayoutPart.builder("api_condition", "Iron")
                .hardness(1)
                .energyInput(input)
                .condition(8)
                .build());
    }

    @Override
    public List<AddonMachine> addonMachines() {
        var coils = CellMatch.oneOf(CellMatch.part("steel_wall"), CellMatch.part("titanium_wall"));
        var layout = StructureLayout.pattern("api_test_shape")
                .layer(0, "SABC")
                .ignore('.')
                .repeat("upper", 1, 1, 2, ".ABC")
                .where('A', coils, StructureRole.ENERGY_INPUT, 3)
                .where(
                        'B',
                        CellMatch.oneOf(CellMatch.block("minecraft:stone"), CellMatch.block("minecraft:dirt")),
                        StructureRole.CASING)
                .where('C', CellMatch.tag("minecraft:logs"), StructureRole.CASING)
                .require(StructureConstraint.sameBlock(coils))
                .require(StructureConstraint.sameBlock(CellMatch.tag("minecraft:logs")))
                .require(StructureConstraint.exactly(CellMatch.block("minecraft:stone"), 2))
                .build();
        var condition = StructureLayout.pattern("condition_shape")
                .layer(0, "SA")
                .where('A', CellMatch.part("api_condition"), StructureRole.CASING)
                .build();
        var turbine = StructureLayout.pattern("test_fuel_template")
                .layer(0, "SA")
                .where(
                        'A',
                        CellMatch.part("steel_wall"),
                        StructureRole.ENERGY_OUTPUT,
                        StructurePorts.builder()
                                .energyOutput(PortRule.faces(MachineFace.BACK))
                                .build())
                .build();
        return List.of(
                recipe("structure_api_test").largeRecipe().build().withStructure(layout),
                recipe("ports_api_test").largeRecipe().build().withStructure(portsLayout()),
                recipe("condition_api_test").largeRecipe().build().withStructure(condition),
                recipe("ports_api_receiver").build(),
                FuelGenerator.builder(
                                MachineCasing.builder("fuel_api_test", "Iron").build())
                        .fuelMap("gt.recipe.fuels.engine")
                        .output(FuelOutput.builder(EnergyType.EU, 32).build())
                        .tank(4000)
                        .single()
                        .build(),
                FuelGenerator.builder(MachineCasing.builder("turbine_api_test", "Iron")
                                .machineType("test_fuel_turbine")
                                .build())
                        .fuelMap("gt.recipe.fuels.engine")
                        .output(FuelOutput.builder(EnergyType.EU, 32).build())
                        .multi()
                        .build()
                        .withStructure(turbine));
    }

    private static RecipeMachine.Builder recipe(String id) {
        return RecipeMachine.builder(MachineCasing.builder(id, "Iron").build())
                .energy(EnergyInput.builder(EnergyType.EU, 32).range(16, 64).build())
                .recipeMap(MAP);
    }

    static StructureLayout portsLayout() {
        var ports = StructurePorts.builder()
                .itemInput(PortRule.faces(MachineFace.FRONT).slots(1).filter("minecraft:iron_ingot"))
                .itemOutput(PortRule.faces(MachineFace.BACK).slots(3).filter("minecraft:coal"))
                .fluidInput(PortRule.faces(MachineFace.FRONT).slots(1).filter("#minecraft:water"))
                .fluidOutput(PortRule.faces(MachineFace.BACK).slots(3).filter("minecraft:lava"))
                .build();
        return StructureLayout.pattern("api_test_ports")
                .layer(0, "SAB", "C..")
                .ignore('.')
                .repeat("upper", 1, 1, 2, ".A.", "...")
                .where('A', CellMatch.part("steel_wall"), StructureRole.ITEM_FLUID_IO, ports)
                .where(
                        'B',
                        CellMatch.part("steel_wall"),
                        StructureRole.ITEM_FLUID_ENERGY,
                        StructurePorts.builder()
                                .energyInput(PortRule.faces(MachineFace.LEFT))
                                .energyOutput(PortRule.NONE)
                                .build())
                .where('C', CellMatch.part("steel_wall"), StructureRole.CASING)
                .build();
    }
}
