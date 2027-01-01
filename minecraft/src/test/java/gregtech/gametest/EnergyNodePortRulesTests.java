package gregtech.gametest;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.client.RecipeDisplayCaptions;
import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.BoilerTankBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.data.FuelRecipeMaps;
import gregtech.content.data.GregTechTags;
import gregtech.content.material.Materials;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.content.registry.GTEnergyNodes;
import gregtech.content.registry.GTFluids;
import gregtech.engine.energy.EnergyNodeSpec;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.energy.SteamTurbineConversion;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DirectionalBlock;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class EnergyNodePortRulesTests {
    private EnergyNodePortRulesTests() {}

    @GameTest(template = "test_empty")
    public static void steamTurbineCaptionDistinguishesActualCondensateFromFuelTable(GameTestHelper helper) {
        var map = FuelRecipeMaps.Turbine;
        var steam = GTFluids.amount("Steam", 160);
        var row = map.findStaticRecipe(java.util.List.of(), java.util.List.of(steam), recipe -> true);
        helper.assertTrue(row != null && row.fluidInputs[0].amount() == 160 && row.fluidOutputs[0].amount() == 1,
                "the generic turbine fuel table remains unchanged");
        var captions = RecipeDisplayCaptions.lines(map, row);
        helper.assertTrue(RecipeDisplayCaptions.lineCount(map, row) == captions.size()
                        && captions.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents text
                                && text.getKey().equals("gt6ce.jei.turbine_condensate")
                                && text.getArgs()[0].equals(SteamTurbineConversion.STEAM_PER_WATER)),
                "both viewers reserve space for the machine recovery ratio");

        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("steam_turbine_bronze")).defaultBlockState()
                .setValue(DirectionalBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(pos.below(), Mc.block(Mc.gregtechId("drum_steel")).defaultBlockState());
        var turbine = (EnergyNodeBlockEntity) level.getBlockEntity(pos);
        var tank = (TankBlockEntity) level.getBlockEntity(pos.below());
        var inlet = BlockCapabilities.fluidHandler(turbine, Direction.SOUTH);
        for (int i = 0; i < 5; i++) {
            helper.assertTrue(inlet.fill(steam, FluidAction.EXECUTE) == 160, "feed steam");
            for (int tick = 0; tick < 2; tick++)
                EnergyNodeBlockEntity.serverTick(level, pos, turbine.getBlockState(), turbine);
        }
        var water = tank.getFluidInTank(0);
        helper.assertTrue(water.fluid() == GTFluids.stillFluid("DistW") && water.amount() == 4
                        && water.amount() * SteamTurbineConversion.STEAM_PER_WATER == 800,
                "bronze steam turbine returns 4 mB distilled water from 800 mB steam");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void recipeInputsSeparateEqualTypesAndResumeStartupAfterReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(Mc.gregtechId("compressor_bronze"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var original = machine.spec();
        var map = new RecipeMap(RecipeMapSpec.builder("gt.test.energy.startup", "Test", "textures/gui/test")
                .items(1, 1, 1).fluids(0, 0, 0).build());
        try {
            var row = new Recipe(new ItemStack[] {new ItemStack(Items.IRON_INGOT)},
                    new ItemStack[] {new ItemStack(Items.COPPER_INGOT)}, null, null, null, 20, 16, 12);
            helper.assertTrue(map.addRecipe(row) == row, "The startup recipe was refused");
            var eu = EnergyType.EU;
            var primary = new BasicMachineSpec.Energy(eu, 1, 16, 0, new BasicMachineSpec.InputRange(8, 32, true));
            var auxiliary = new BasicMachineSpec.AuxiliaryEnergy(eu, 4, 2, 8, 12, 1 << FaceConfig.BOTTOM, true);
            var layout = original.layout();
            var faces = FaceConfig.builder().energyIn(FaceConfig.TOP).build();
            var ports = new BasicMachineSpec.Layout(layout.kind(), faces, layout.structureKeys(), layout.io(),
                    layout.energySources(), layout.suppressSideAutoInput(), layout.unlimitedOutputTanks());
            machine = MachineRecipeExecutionTests.replaceMachine(machine, new BasicMachineSpec(original.id(), original.namespace(), original.machineName(),
                    original.casing(), map, primary, original.processing(), ports, auxiliary));
            helper.assertTrue(machine.getEnergyTypes(null).size() == 1
                            && machine.getEnergySizeInputMin(eu, Direction.UP) == 8
                            && machine.getEnergySizeInputMin(eu, Direction.DOWN) == 2
                            && machine.getEnergySizeInputMax(eu, null) == 8
                            && machine.doEnergyInjection(eu, Direction.NORTH, 4, 1, true) == 0,
                    "Two equal types must retain separate ratings and faces");
            helper.assertTrue(machine.doEnergyInjection(eu, Direction.UP, 4, 1, false) == 1
                            && !machine.isEnergyInsufficient()
                            && machine.doEnergyInjection(eu, Direction.DOWN, 1, 1, true) == 1
                            && !machine.isEnergyInsufficient()
                            && machine.doEnergyInjection(eu, Direction.UP, 4, 1, true) == 1
                            && machine.isEnergyInsufficient() && machine.getEnergyTick() == 0,
                    "Only real primary undervoltage should trigger inspection, without crediting storage");
            machine.autoIOInventory().items().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
            helper.assertTrue(machine.doEnergyInjection(eu, Direction.DOWN, 4, 1, true) == 1
                            && machine.doEnergyInjection(eu, Direction.UP, 16, 1, true) == 1,
                    "Both inputs should accept their own packet size");
            BasicMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine);
            var saved = NbtCompat.saveWithoutMetadata(machine, level.registryAccess());
            helper.assertTrue(saved.getLong("gt.startup_energy") == 8 && saved.getLong("gt.aux_energy") == 0
                            && saved.getLong("gt.energy") == 0 && saved.getLong("gt.progress") == 0
                            && saved.contains("gt.pending_outputs"),
                    "The job must hold its products and pay startup before advancing");
            NbtCompat.loadBlockEntity(machine, saved, level.registryAccess());
            helper.assertTrue(machine.doEnergyInjection(eu, null, 4, 2, true) == 2 && machine.getEnergyTick() == 0
                            && machine.doEnergyInjection(eu, Direction.UP, 16, 1, true) == 1,
                    "Legacy unsided packets should charge the auxiliary input, not the tick budget");
            BasicMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine);
            var resumed = NbtCompat.saveWithoutMetadata(machine, level.registryAccess());
            helper.assertTrue(resumed.getLong("gt.startup_energy") == 0 && resumed.getLong("gt.progress") > 0
                            && machine.autoIOInventory().items().getStackInSlot(0).isEmpty(),
                    "The restored job must advance after paying only the remaining cost");
        } finally {
            MachineRecipeExecutionTests.replaceMachine(machine, original);
            RecipeMap.unregister(map);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void coolerReportsPrimaryPacketSizesAndEmitsRearHeat(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var cooler = BuiltInRegistries.BLOCK.get(Mc.gregtechId("electric_cooler_lv"));
        var state = cooler.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var boiler = BuiltInRegistries.BLOCK.get(Mc.gregtechId("steam_boiler_bronze"));
        level.setBlockAndUpdate(pos.south(), boiler.defaultBlockState());
        var node = (EnergyNodeBlockEntity) level.getBlockEntity(pos);
        var receiver = (BoilerTankBlockEntity) level.getBlockEntity(pos.south());
        var cold = GregTechTags.Energy.CU;
        var heat = GregTechTags.Energy.HU;
        long rated = node.spec().outputRate();
        helper.assertTrue(node.isEnergyEmittingTo(cold, Direction.NORTH, true)
                        && node.getEnergySizeOutputMin(cold, Direction.NORTH) == rated / 2
                        && node.getEnergySizeOutputRecommended(cold, Direction.NORTH) == rated
                        && node.getEnergySizeOutputMax(cold, Direction.NORTH) == rated * 2,
                "the front cold port reports the primary packet range");
        helper.assertTrue(node.isEnergyEmittingTo(heat, Direction.SOUTH, true)
                        && node.getEnergySizeOutputMin(heat, Direction.SOUTH) == 0
                        && node.getEnergySizeOutputRecommended(heat, Direction.SOUTH) == 0
                        && node.getEnergySizeOutputMax(heat, Direction.SOUTH) == 0,
                "the original auxiliary heat port advertises its type without primary packet ratings");
        helper.assertTrue(node.doEnergyInjection(GregTechTags.Energy.EU, Direction.EAST, node.spec().inputRate(), 1, true) == 1,
                "the cooler accepts one rated input packet");
        long before = receiver.getEnergyStored(heat, Direction.NORTH);
        EnergyNodeBlockEntity.serverTick(level, pos, state, node);
        helper.assertTrue(receiver.getEnergyStored(heat, Direction.NORTH) - before == rated,
                "the rear boiler receives the rated heat output");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void zeroOutputStorageKeepsAcceptedEnergy(GameTestHelper helper) {
        var eu = GregTechTags.Energy.EU;
        var spec = EnergyNodeSpec.builder("test_input_only_storage", Materials.Steel)
                .kind(EnergyNodeSpec.Kind.STORAGE).deviceType(EnergyNodeSpec.DeviceType.BUFFERED)
                .texture("test").input(eu, 8).output(eu, 0).capacity(16).name("Test Storage").build();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = BuiltInRegistries.BLOCK.get(Mc.gregtechId("energy_storage_lv")).defaultBlockState();
        var node = GTEnergyNodes.ENERGY_NODE.get().create(pos, state);
        node.retuneDevice(spec);
        helper.getLevel().setBlockAndUpdate(pos, state);
        helper.getLevel().setBlockEntity(node);
        helper.assertTrue(node.doEnergyInjection(eu, Direction.SOUTH, 8, 1, true) == 1,
                "a zero-output store still accepts input");
        helper.assertTrue(node.getEnergyOffered(eu, Direction.NORTH, 1) == 0
                        && node.doEnergyExtraction(eu, Direction.NORTH, 1, 1, true) == 0,
                "a zero-output store offers and extracts no energy");
        EnergyNodeBlockEntity.serverTick(helper.getLevel(), pos, state, node);
        helper.assertTrue(node.stored() == 8, "the tick preserves energy when output is disabled");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void retunedTransformerTracksTheActiveDirectionAtUnitVoltage(GameTestHelper helper) {
        var eu = GregTechTags.Energy.EU;
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var transformer = BuiltInRegistries.BLOCK.get(Mc.gregtechId("transformer_ulv_lv"));
        var state = transformer.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var node = (EnergyNodeBlockEntity) level.getBlockEntity(pos);
        node.toggleInverted();
        node.retuneDevice(EnergyNodeSpec.builder("test_unit_transformer", node.spec().material())
                .deviceType(EnergyNodeSpec.DeviceType.ELECTRIC_TRANSFORMER)
                .texture("test").input(eu, 1).output(eu, 1).capacity(2).name("Test Transformer").build());
        EnergyNodeBlockEntity.serverTick(level, pos, state, node);
        helper.assertTrue(node.getEnergySizeOutputMin(eu, Direction.NORTH) == 1
                        && node.doEnergyInjection(eu, Direction.SOUTH, 1, 1, true) == 1,
                "the empty step-up transformer still accepts its first packet");
        EnergyNodeBlockEntity.serverTick(level, pos, state, node);
        helper.assertTrue(!node.isEnergyAcceptingFrom(eu, Direction.SOUTH, false),
                "the step-up circuit waits for its unaccepted output");
        node.toggleInverted();
        helper.assertTrue(node.isEnergyAcceptingFrom(eu, Direction.NORTH, false),
                "the unused step-down circuit remains ready after retuning in step-up mode");
        helper.succeed();
    }
}
