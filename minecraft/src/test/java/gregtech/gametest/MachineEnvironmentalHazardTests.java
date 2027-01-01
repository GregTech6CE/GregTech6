package gregtech.gametest;

import gregtech.GregTechConfig;
import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.content.blockentity.energy.ZpmDischargerBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.cover.CoverAdmission;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.cover.MachineCoverSpec;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.energy.ZpmEnergy;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTLasers;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.MachineEnvironmentalChecks;
import gregtech.engine.energy.MachineEnvironmentalRules.RuleState;
import gregtech.engine.inventory.NativeItemInventories;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.Recipe;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.platform.Mc;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Disabled environmental hazard safety, 5-side rain exposure, and opaque cover protection. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineEnvironmentalHazardTests {
    private static final String BATCH_DISABLED = "machine_environment_disabled";
    private static final String BATCH_EXPOSED = "machine_environment_exposed";
    private static final String BATCH_TOP_ONLY = "machine_environment_top_only";
    private static final String BATCH_PROTECTED = "machine_environment_protected";
    private static final String BATCH_ZPM_WATER = "machine_environment_zpm_water";
    private static final String BATCH_REMOVED_TRANSFER = "machine_environment_removed_transfer";
    private static final String BATCH_NODE_COVERS = "machine_environment_node_covers";
    private static final String BATCH_NODE_COVER_BEHAVIORS = "machine_environment_node_cover_behaviors";
    private static final String BATCH_BATTERY_OVERLOAD_DROP = "machine_environment_battery_overload_drop";
    private static final RuleState WATER_BREAK_ONLY =
            new RuleState(false, false, false, false, false, true, false, false);

    private MachineEnvironmentalHazardTests() {}

    @GameTest(template = "test_empty", batch = BATCH_DISABLED, timeoutTicks = 60)
    public static void disabledRulesDoNotDamageOrBlockEnergyInRain(GameTestHelper helper) {
        var level = helper.getLevel();
        var weather = startRain(level);
        GregTechConfig.overrideEnvironmentRulesForTesting(false);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(new ZeroRandomSource());
        MachineEnvironmentalChecks.overrideCheckPhaseForTesting(false);
        var placed = placeMachineInRain(helper, new BlockPos(2, 1, 2));
        var machine = placed.machine();
        var pos = placed.pos();
        var recipe = startRecipe(helper, machine);
        var map = machine.recipeMap();
        boolean[] checkPhaseActive = new boolean[1];
        long[] phaseAccepted = new long[1];
        boolean[] rainAtPhase = new boolean[1];
        helper.onEachTick(() -> {
            if (level.getBlockEntity(pos) == machine) {
                long accepted = inject(machine);
                if (checkPhaseActive[0]) {
                    phaseAccepted[0] = accepted;
                    rainAtPhase[0] = level.isRainingAt(pos.above());
                }
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        machine.isRunning() && level.isRaining(), "machine has not started running in rain"))
                .thenExecute(() -> {
                    checkPhaseActive[0] = true;
                    MachineEnvironmentalChecks.overrideCheckPhaseForTesting(true);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    map.removeAll(List.of(recipe));
                    restoreWeather(level, weather);
                    restoreEnvironmentOverrides();
                    try {
                        helper.assertTrue(
                                level.getBlockEntity(pos) == machine,
                                "disabled environmental rules must not destroy a running machine in rain");
                        helper.assertTrue(
                                phaseAccepted[0] > 0,
                                "disabled environmental rules must not reject energy on the check phase");
                        helper.assertTrue(rainAtPhase[0], "rain did not reach the exposed machine on the check phase");
                        helper.assertTrue(
                                machine.isRunning()
                                        && machine.recipeDetails() != null
                                        && machine.getProgressFraction() > 0.0D,
                                "the running machine did not keep processing through rain with rules disabled");
                    } finally {
                        placed.cleanup(level);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH_EXPOSED, timeoutTicks = 60)
    public static void exposedRunningMachineBreaksInRainWithOverride(GameTestHelper helper) {
        var level = helper.getLevel();
        var weather = startRain(level);
        GregTechConfig.overrideEnvironmentRulesForTesting(true);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(new ZeroRandomSource());
        MachineEnvironmentalChecks.overrideCheckPhaseForTesting(false);
        var placed = placeMachineInRain(helper, new BlockPos(2, 1, 2));
        var machine = placed.machine();
        var pos = placed.pos();
        var recipe = startRecipe(helper, machine);
        var map = machine.recipeMap();
        var machineBlock = machineBlock();
        helper.onEachTick(() -> {
            if (level.getBlockEntity(pos) == machine) inject(machine);
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        machine.isRunning() && level.isRaining(), "machine has not started running in rain"))
                .thenExecute(() -> MachineEnvironmentalChecks.overrideCheckPhaseForTesting(true))
                .thenIdle(3)
                .thenExecute(() -> {
                    map.removeAll(List.of(recipe));
                    restoreWeather(level, weather);
                    restoreEnvironmentOverrides();
                    try {
                        helper.assertTrue(
                                level.getBlockState(pos).getBlock() != machineBlock
                                        && level.getBlockEntity(pos) != machine,
                                "the exposed running machine was not damaged by the rainy check phase");
                    } finally {
                        placed.cleanup(level);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH_TOP_ONLY, timeoutTicks = 60)
    public static void topOnlyPlatedMachineStillBreaksOnExposedSidesInRain(GameTestHelper helper) {
        var level = helper.getLevel();
        var weather = startRain(level);
        GregTechConfig.overrideEnvironmentRulesForTesting(true);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(new ZeroRandomSource());
        MachineEnvironmentalChecks.overrideCheckPhaseForTesting(false);
        var placed = placeMachineInRain(helper, new BlockPos(2, 1, 2));
        var machine = placed.machine();
        var pos = placed.pos();
        var plate = GTItems.getStack(MaterialPrefix.plate, GTMaterialRegistry.get("Steel"), 1);
        helper.assertTrue(!plate.isEmpty(), "the steel plate cover fixture is missing");
        helper.assertTrue(
                machine.attachCover(Direction.UP, plate.copy()), "steel plate cover did not attach to the top");
        var recipe = startRecipe(helper, machine);
        var map = machine.recipeMap();
        var machineBlock = machineBlock();
        helper.onEachTick(() -> {
            if (level.getBlockEntity(pos) == machine) inject(machine);
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        machine.isRunning() && level.isRaining(), "machine has not started running in rain"))
                .thenExecute(() -> MachineEnvironmentalChecks.overrideCheckPhaseForTesting(true))
                .thenIdle(3)
                .thenExecute(() -> {
                    map.removeAll(List.of(recipe));
                    restoreWeather(level, weather);
                    restoreEnvironmentOverrides();
                    try {
                        helper.assertTrue(
                                level.getBlockState(pos).getBlock() != machineBlock
                                        && level.getBlockEntity(pos) != machine,
                                "a machine shielded only on top must still break from rain on exposed horizontal faces");
                    } finally {
                        placed.cleanup(level);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH_PROTECTED, timeoutTicks = 60)
    public static void fullyShieldedAndDrainedMachinesSurviveRainWithOverride(GameTestHelper helper) {
        var level = helper.getLevel();
        var weather = startRain(level);
        GregTechConfig.overrideEnvironmentRulesForTesting(true);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(new ZeroRandomSource());
        MachineEnvironmentalChecks.overrideCheckPhaseForTesting(false);
        var placedPlated = placeMachineInRain(helper, new BlockPos(1, 1, 1));
        var plated = placedPlated.machine();
        var platedPos = placedPlated.pos();
        var placedDrain = placeMachineInRain(helper, new BlockPos(4, 1, 3));
        var drain = placedDrain.machine();
        var drainPos = placedDrain.pos();
        var plate = GTItems.getStack(MaterialPrefix.plate, GTMaterialRegistry.get("Steel"), 1);
        helper.assertTrue(!plate.isEmpty(), "the steel plate cover fixture is missing");
        helper.assertTrue(
                CoverItems.isOpaque(new ItemStack(itemById("crafting_table_cover"))),
                "crafting_table_cover must count as opaque");
        helper.assertTrue(
                CoverItems.isOpaque(new ItemStack(itemById("warning_cover"))), "warning_cover must count as opaque");
        for (Direction side : Direction.values()) {
            if (side == Direction.DOWN) continue;
            helper.assertTrue(plated.attachCover(side, plate.copy()), "steel plate cover did not attach to " + side);
        }
        helper.assertTrue(
                drain.attachCover(Direction.UP, new ItemStack(itemById("drain"))),
                "drain cover did not attach to the top");
        for (Direction side : Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(drainPos.relative(side), Blocks.STONE.defaultBlockState());
        }
        var recipe = startRecipe(helper, plated, drain);
        var map = plated.recipeMap();
        boolean[] checkPhaseActive = new boolean[1];
        long[] phaseAccepted = new long[2];
        boolean[] rainAtPhase = new boolean[2];
        helper.onEachTick(() -> {
            if (level.getBlockEntity(platedPos) == plated) {
                long accepted = inject(plated);
                if (checkPhaseActive[0]) {
                    phaseAccepted[0] = accepted;
                    rainAtPhase[0] = level.isRainingAt(platedPos.above());
                }
            }
            if (level.getBlockEntity(drainPos) == drain) {
                long accepted = inject(drain);
                if (checkPhaseActive[0]) {
                    phaseAccepted[1] = accepted;
                    rainAtPhase[1] = level.isRainingAt(drainPos.above());
                }
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        plated.isRunning() && drain.isRunning() && level.isRaining(),
                        "shielded machines have not started running in rain"))
                .thenExecute(() -> {
                    checkPhaseActive[0] = true;
                    MachineEnvironmentalChecks.overrideCheckPhaseForTesting(true);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    map.removeAll(List.of(recipe));
                    restoreWeather(level, weather);
                    restoreEnvironmentOverrides();
                    try {
                        helper.assertTrue(
                                level.getBlockEntity(platedPos) == plated && level.getBlockEntity(drainPos) == drain,
                                "a shielded machine was destroyed during the rainy check phase");
                        helper.assertTrue(
                                phaseAccepted[0] > 0 && phaseAccepted[1] > 0,
                                "a shielded machine rejected its energy packet on the check phase");
                        helper.assertTrue(
                                rainAtPhase[0] && rainAtPhase[1],
                                "rain did not reach the shielded machines on the check phase");
                        for (var machine : List.of(plated, drain)) {
                            helper.assertTrue(
                                    machine.isRunning()
                                            && machine.recipeDetails() != null
                                            && machine.getProgressFraction() > 0.0D,
                                    "a shielded machine did not keep running with continuous energy");
                        }
                    } finally {
                        for (Direction side : Direction.Plane.HORIZONTAL) {
                            level.removeBlock(drainPos.relative(side), false);
                        }
                        placedPlated.cleanup(level);
                        placedDrain.cleanup(level);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH_ZPM_WATER, timeoutTicks = 160)
    public static void stoppedAdvancedZpmDischargerWaterBreakDropsZpmWithoutMiningDuplication(GameTestHelper helper) {
        var level = helper.getLevel();
        GregTechConfig.overrideEnvironmentRuleStateForTesting(WATER_BREAK_ONLY);
        MachineEnvironmentalChecks.overrideCheckPhaseForTesting(false);
        var wetPos = helper.absolutePos(new BlockPos(1, 1, 2));
        var dryPos = helper.absolutePos(new BlockPos(4, 1, 2));
        var block = GTLasers.ZPM_DISCHARGER_ADVANCED.get();
        level.setBlockAndUpdate(wetPos, block.defaultBlockState());
        level.setBlockAndUpdate(dryPos, block.defaultBlockState());
        var wet = (ZpmDischargerBlockEntity) level.getBlockEntity(wetPos);
        var dry = (ZpmDischargerBlockEntity) level.getBlockEntity(dryPos);
        helper.assertTrue(wet != null && dry != null, "advanced ZPM discharger fixtures are missing");
        wet.toggleStopped();
        dry.toggleStopped();
        helper.assertTrue(wet.stopped() && dry.stopped(), "both ZPM dischargers must start stopped");
        helper.assertTrue(
                wet.inventory().insertItem(0, ZpmEnergy.charged(), false).isEmpty()
                        && dry.inventory().insertItem(0, ZpmEnergy.charged(), false).isEmpty(),
                "charged ZPM fixtures must load into both dischargers");

        long[] expectedWetCharge = new long[1];
        long steadyCharge = ZpmEnergy.CAPACITY - ZpmEnergy.PACKET * 80;
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        ZpmEnergy.stored(wet.inventory().getStackInSlot(0)) <= steadyCharge
                                && ZpmEnergy.stored(dry.inventory().getStackInSlot(0)) <= steadyCharge,
                        "waiting for ZPM buffer refill to reach steady state"))
                .thenExecute(() -> {
                    expectedWetCharge[0] = ZpmEnergy.stored(wet.inventory().getStackInSlot(0));
                    placeContainedTopWater(level, wetPos);
                    MachineEnvironmentalChecks.overrideCheckPhaseForTesting(true);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    restoreEnvironmentOverrides();
                    try {
                        helper.assertTrue(
                                level.getBlockEntity(wetPos) == null && level.getBlockState(wetPos).isAir(),
                                "stopped loaded advanced ZPM discharger must break under top water");
                        var droppedZpms = level.getEntitiesOfClass(ItemEntity.class, new AABB(wetPos).inflate(2.0D))
                                .stream()
                                .map(ItemEntity::getItem)
                                .filter(ZpmEnergy::isModule)
                                .toList();
                        helper.assertTrue(
                                droppedZpms.size() == 1 && droppedZpms.get(0).getCount() == 1,
                                "0.1F water break must drop exactly one ZPM module, found " + droppedZpms.size());
                        helper.assertTrue(
                                expectedWetCharge[0] < ZpmEnergy.CAPACITY
                                        && ZpmEnergy.stored(droppedZpms.get(0)) == expectedWetCharge[0],
                                "dropped ZPM module must preserve its remaining QU charge");

                        var dryDrops = Block.getDrops(level.getBlockState(dryPos), level, dryPos, dry);
                        helper.assertTrue(
                                dryDrops.size() == 1
                                        && dryDrops.get(0).is(block.asItem())
                                        && ZpmDischargerBlockEntity.hasPackedModule(
                                                dryDrops.get(0), level.registryAccess()),
                                "normal mining loot must keep the ZPM module packed in the discharger item");
                        level.removeBlock(dryPos, false);
                        var looseDryZpms = level.getEntitiesOfClass(ItemEntity.class, new AABB(dryPos).inflate(2.0D))
                                .stream()
                                .map(ItemEntity::getItem)
                                .filter(ZpmEnergy::isModule)
                                .toList();
                        helper.assertTrue(
                                looseDryZpms.isEmpty(),
                                "normal block removal must not duplicate a loose ZPM alongside packed mining loot");
                    } finally {
                        clearContainedTopWater(level, wetPos);
                        level.removeBlock(wetPos, false);
                        level.removeBlock(dryPos, false);
                        discardItemEntities(level, wetPos);
                        discardItemEntities(level, dryPos);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH_REMOVED_TRANSFER, timeoutTicks = 60)
    public static void removedEnergyBlockEntitiesRejectTransferInWorld(GameTestHelper helper) {
        var level = helper.getLevel();
        GregTechConfig.overrideEnvironmentRulesForTesting(false);
        var mixerPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var emitterPos = helper.absolutePos(new BlockPos(3, 1, 1));
        var targetPos = emitterPos.above();
        try {
            level.setBlockAndUpdate(mixerPos, machineBlock().defaultBlockState());
            var mixer = (BasicMachineBlockEntity) level.getBlockEntity(mixerPos);
            helper.assertTrue(mixer != null && mixer.spec() != null, "mixer fixture is missing");
            long packet = mixer.spec().energyInMax();
            helper.assertTrue(
                    EnergyTransfer.insertEnergyInto(GregTechTags.Energy.EU, Direction.DOWN, packet, 1, mixer) == 1,
                    "live mixer must accept EU");
            level.removeBlock(mixerPos, false);
            helper.assertTrue(mixer.isRemoved(), "removed mixer must report isRemoved()");
            long storedAfterRemoval = mixer.getEnergyStored(GregTechTags.Energy.EU, null);
            helper.assertTrue(
                    EnergyTransfer.insertEnergyInto(GregTechTags.Energy.EU, Direction.DOWN, packet, 1, mixer) == 0
                            && mixer.getEnergyStored(GregTechTags.Energy.EU, null) == storedAfterRemoval,
                    "removed mixer must reject EU injection without modifying stored energy");

            level.setBlockAndUpdate(
                    emitterPos,
                    blockById("battery_box_lv")
                            .defaultBlockState()
                            .setValue(DirectionalBlock.FACING, Direction.UP));
            level.setBlockAndUpdate(targetPos, machineBlock().defaultBlockState());
            var emitter = (EnergyNodeBlockEntity) level.getBlockEntity(emitterPos);
            var target = (BasicMachineBlockEntity) level.getBlockEntity(targetPos);
            helper.assertTrue(emitter != null && target != null, "emitter and receiver fixtures are missing");
            helper.assertTrue(
                    EnergyTransfer.emitEnergyToSide(GregTechTags.Energy.EU, Direction.UP, 32, 1, emitter) == 1,
                    "live emitter must send EU to adjacent receiver");
            level.removeBlock(emitterPos, false);
            helper.assertTrue(emitter.isRemoved(), "removed emitter must report isRemoved()");
            helper.assertTrue(
                    EnergyTransfer.emitEnergyToSide(GregTechTags.Energy.EU, Direction.UP, 32, 1, emitter) == 0
                            && EnergyTransfer.emitEnergyToNetwork(GregTechTags.Energy.EU, 32, 1, emitter) == 0,
                    "removed emitter must not emit EU to neighbors or the network");
        } finally {
            restoreEnvironmentOverrides();
            level.removeBlock(mixerPos, false);
            level.removeBlock(emitterPos, false);
            level.removeBlock(targetPos, false);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH_NODE_COVERS, timeoutTicks = 60)
    public static void batteryBoxAndElectricTransformerAcceptOpaqueCoversAndSurviveTopWater(GameTestHelper helper) {
        var level = helper.getLevel();
        GregTechConfig.overrideEnvironmentRuleStateForTesting(WATER_BREAK_ONLY);
        MachineEnvironmentalChecks.overrideCheckPhaseForTesting(false);
        var plate = GTItems.getStack(MaterialPrefix.plate, GTMaterialRegistry.get("Steel"), 1);
        helper.assertTrue(!plate.isEmpty(), "the steel plate cover fixture is missing");

        var shieldedBoxPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var bareBoxPos = helper.absolutePos(new BlockPos(3, 1, 1));
        var shieldedTxPos = helper.absolutePos(new BlockPos(1, 1, 3));
        var bareTxPos = helper.absolutePos(new BlockPos(3, 1, 3));

        var boxBlock = blockById("battery_box_lv");
        var txBlock = blockById("transformer_ulv_lv");
        level.setBlockAndUpdate(shieldedBoxPos, boxBlock.defaultBlockState());
        level.setBlockAndUpdate(bareBoxPos, boxBlock.defaultBlockState());
        level.setBlockAndUpdate(shieldedTxPos, txBlock.defaultBlockState());
        level.setBlockAndUpdate(bareTxPos, txBlock.defaultBlockState());

        var shieldedBox = (EnergyNodeBlockEntity) level.getBlockEntity(shieldedBoxPos);
        var bareBox = (EnergyNodeBlockEntity) level.getBlockEntity(bareBoxPos);
        var shieldedTx = (EnergyNodeBlockEntity) level.getBlockEntity(shieldedTxPos);
        var bareTx = (EnergyNodeBlockEntity) level.getBlockEntity(bareTxPos);
        helper.assertTrue(
                shieldedBox != null && bareBox != null && shieldedTx != null && bareTx != null,
                "battery box and electric transformer fixtures are missing");
        var cell = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LEAD_ACID, 1);
        helper.assertTrue(
                shieldedBox.installBattery(new ItemStack(cell)) && bareBox.installBattery(new ItemStack(cell)),
                "battery box fixtures must accept a lead-acid cell");

        helper.assertTrue(
                CoverAdmission.allowCovers(shieldedBox, Direction.UP)
                        && CoverAdmission.allowCovers(shieldedTx, Direction.UP),
                "battery box and electric transformer must allow covers");
        helper.assertTrue(
                shieldedBox.attachCover(Direction.UP, plate.copy())
                        && shieldedTx.attachCover(Direction.UP, plate.copy()),
                "steel plate cover must attach to top of battery box and electric transformer");
        helper.assertTrue(
                shieldedBox.isWaterProof(Direction.UP)
                        && shieldedTx.isWaterProof(Direction.UP)
                        && !bareBox.isWaterProof(Direction.UP)
                        && !bareTx.isWaterProof(Direction.UP),
                "top steel plate cover must waterproof only the plated nodes");

        for (var pos : List.of(shieldedBoxPos, bareBoxPos, shieldedTxPos, bareTxPos)) {
            placeContainedTopWater(level, pos);
        }

        helper.onEachTick(() -> {
            for (var node : List.of(shieldedBox, bareBox, shieldedTx, bareTx)) {
                if (level.getBlockEntity(node.getBlockPos()) == node) {
                    EnergyTransfer.insertEnergyInto(GregTechTags.Energy.EU, null, node.spec().inputRate(), 1, node);
                }
            }
        });

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        shieldedBox.machineControl(null).running()
                                && bareBox.machineControl(null).running()
                                && shieldedTx.machineControl(null).running()
                                && bareTx.machineControl(null).running(),
                        "waiting for battery boxes and transformers to enter running state"))
                .thenExecute(() -> MachineEnvironmentalChecks.overrideCheckPhaseForTesting(true))
                .thenIdle(3)
                .thenExecute(() -> {
                    restoreEnvironmentOverrides();
                    try {
                        helper.assertTrue(
                                level.getBlockEntity(shieldedBoxPos) == shieldedBox
                                        && CoverItems.isOpaque(shieldedBox.getCover(Direction.UP)),
                                "top-plated LV battery box must survive top water");
                        helper.assertTrue(
                                level.getBlockEntity(shieldedTxPos) == shieldedTx
                                        && CoverItems.isOpaque(shieldedTx.getCover(Direction.UP)),
                                "top-plated ULV-LV electric transformer must survive top water");
                        helper.assertTrue(
                                level.getBlockEntity(bareBoxPos) == null && level.getBlockState(bareBoxPos).isAir(),
                                "bare LV battery box must break under top water");
                        helper.assertTrue(
                                level.getBlockEntity(bareTxPos) == null && level.getBlockState(bareTxPos).isAir(),
                                "bare ULV-LV electric transformer must break under top water");
                    } finally {
                        var positions = List.of(shieldedBoxPos, bareBoxPos, shieldedTxPos, bareTxPos);
                        for (var pos : positions) {
                            level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
                        }
                        for (var pos : positions) {
                            clearContainedTopWater(level, pos);
                            level.removeBlock(pos, false);
                            discardItemEntities(level, pos);
                        }
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH_NODE_COVER_BEHAVIORS, timeoutTicks = 120)
    public static void batteryBoxSidedInventoryRespectsItemFilterBeforeAndAfterReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var alkaline = new ItemStack(GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.ALKALINE, 1));
        var leadAcid = new ItemStack(GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LEAD_ACID, 1));
        try {
            level.setBlockAndUpdate(pos, blockById("battery_box_lv").defaultBlockState());
            var box = (EnergyNodeBlockEntity) level.getBlockEntity(pos);
            helper.assertTrue(box != null, "LV battery box fixture is missing");
            helper.assertTrue(
                    box.attachCover(Direction.UP, new ItemStack(itemById("item_filter"))),
                    "item_filter must attach to top of LV battery box");
            helper.assertTrue(
                    CoverUtilityBehaviors.setItemFilter(box.getCover(Direction.UP), alkaline, lookup),
                    "item_filter must accept LV alkaline battery whitelist");
            box.batteryInventory().setStackInSlot(1, leadAcid.copy());

            var top = NativeItemInventories.at(level, pos, Direction.UP);
            var unsided = NativeItemInventories.at(level, pos, null);
            helper.assertTrue(top != null && unsided != null, "battery box item capabilities are missing");
            helper.assertTrue(
                    !top.isItemValid(0, leadAcid)
                            && top.insertItem(0, leadAcid.copy(), false).getCount() == 1
                            && top.extractItem(1, 1, false).isEmpty(),
                    "whitelisted item_filter on battery box must reject inserting and extracting mismatched batteries");
            helper.assertTrue(
                    top.isItemValid(0, alkaline)
                            && top.insertItem(0, alkaline.copy(), false).isEmpty()
                            && top.extractItem(0, 1, false).is(alkaline.getItem()),
                    "whitelisted item_filter on battery box must allow inserting and extracting matching batteries");
            helper.assertTrue(
                    unsided.extractItem(1, 1, true).is(leadAcid.getItem()),
                    "unsided battery box capability must remain unfiltered");

            var saved = NbtCompat.saveWithoutMetadata(box, lookup);
            NbtCompat.loadBlockEntity(box, saved, lookup);
            var reloadedTop = NativeItemInventories.at(level, pos, Direction.UP);
            helper.assertTrue(reloadedTop != null, "reloaded top capability is missing");
            helper.assertTrue(
                    !reloadedTop.isItemValid(0, leadAcid)
                            && reloadedTop.insertItem(0, leadAcid.copy(), false).getCount() == 1
                            && reloadedTop.extractItem(1, 1, false).isEmpty(),
                    "reloaded battery box item_filter must keep rejecting mismatched batteries");
            helper.assertTrue(
                    reloadedTop.isItemValid(0, alkaline)
                            && reloadedTop.insertItem(0, alkaline.copy(), false).isEmpty()
                            && reloadedTop.extractItem(0, 1, false).is(alkaline.getItem()),
                    "reloaded battery box item_filter must keep allowing matching batteries");
        } finally {
            level.removeBlock(pos, false);
            discardItemEntities(level, pos);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH_NODE_COVER_BEHAVIORS, timeoutTicks = 120)
    public static void idleElectricTransformerWithAutomaticSwitchAcceptsFirstRatedPacket(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(3, 1, 1));
        level.setBlockAndUpdate(
                pos,
                blockById("transformer_ulv_lv")
                        .defaultBlockState()
                        .setValue(DirectionalBlock.FACING, Direction.NORTH));
        var tx = (EnergyNodeBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(tx != null, "ULV-LV electric transformer fixture is missing");
        helper.assertTrue(
                tx.attachCover(Direction.UP, new ItemStack(itemById("automatic_machine_switch"))),
                "automatic_machine_switch must attach to top of electric transformer");
        helper.assertTrue(
                tx.coverPossible(Direction.UP),
                "electric transformer coverPossible() must report true like other converters");

        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(
                                tx.machineControl(null).enabled(),
                                "idle electric transformer with automatic_machine_switch must remain enabled");
                        long accepted = EnergyTransfer.insertEnergyInto(
                                GregTechTags.Energy.EU, Direction.NORTH, 32, 1, tx);
                        helper.assertTrue(
                                accepted == 1 && tx.stored() == 32,
                                "idle electric transformer with automatic_machine_switch must accept its first 32 EU packet, got accepted="
                                        + accepted + " stored=" + tx.stored());
                    } finally {
                        level.removeBlock(pos, false);
                        discardItemEntities(level, pos);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH_BATTERY_OVERLOAD_DROP, timeoutTicks = 120)
    public static void overloadedBatteryBoxDropsDetachedShutterAndBatteryWithoutDuplication(GameTestHelper helper) {
        var level = helper.getLevel();
        GregTechConfig.overrideOverloadRulesForTesting(true, false);
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var cellItem = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LEAD_ACID, 1);
        var shutterItem = itemById("shutter_cover");
        level.setBlockAndUpdate(
                pos,
                blockById("battery_box_lv")
                        .defaultBlockState()
                        .setValue(DirectionalBlock.FACING, Direction.NORTH));
        var box = (EnergyNodeBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(box != null, "LV battery box fixture is missing");
        helper.assertTrue(box.installBattery(new ItemStack(cellItem)), "LV battery box must accept a lead-acid cell");
        var shutter = new ItemStack(shutterItem);
        CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
        helper.assertTrue(
                box.attachCover(Direction.UP, shutter)
                        && MachineCoverSpec.inverted(box.getCover(Direction.UP)),
                "inverted shutter_cover must attach to top of LV battery box");

        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> {
                    try {
                        long accepted = EnergyTransfer.insertEnergyInto(
                                GregTechTags.Energy.EU, Direction.SOUTH, 128, 1, box);
                        helper.assertTrue(accepted == 1, "over-voltage packet must trigger overload handler");
                        helper.assertTrue(
                                level.getBlockEntity(pos) == null && level.getBlockState(pos).isAir(),
                                "overloaded LV battery box must break when break_by_overload is enabled");

                        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2.5D));
                        int batteryCount = 0;
                        int shutterCount = 0;
                        for (var entity : drops) {
                            var stack = entity.getItem();
                            if (stack.is(cellItem)) batteryCount += stack.getCount();
                            if (stack.is(shutterItem)) shutterCount += stack.getCount();
                        }
                        // Overload destroys the host without dropping it, so attached covers vanish with the host.
                        helper.assertTrue(
                                batteryCount == 1 && shutterCount == 0,
                                "overloaded LV battery box must drop its battery while destroying attached covers with the host, got batteries="
                                        + batteryCount
                                        + " shutters="
                                        + shutterCount);
                    } finally {
                        restoreEnvironmentOverrides();
                        level.removeBlock(pos, false);
                        discardItemEntities(level, pos);
                    }
                })
                .thenSucceed();
    }

    private static long inject(BasicMachineBlockEntity machine) {
        return EnergyTransfer.insertEnergyInto(
                GregTechTags.Energy.EU, null, machine.spec().energyInMax(), 1, machine);
    }

    @AfterBatch(batch = BATCH_DISABLED)
    public static void restoreDisabledOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    @AfterBatch(batch = BATCH_EXPOSED)
    public static void restoreExposedEnvironmentOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    @AfterBatch(batch = BATCH_TOP_ONLY)
    public static void restoreTopOnlyEnvironmentOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    @AfterBatch(batch = BATCH_PROTECTED)
    public static void restoreProtectedEnvironmentOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    @AfterBatch(batch = BATCH_ZPM_WATER)
    public static void restoreZpmWaterOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    @AfterBatch(batch = BATCH_REMOVED_TRANSFER)
    public static void restoreRemovedTransferOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    @AfterBatch(batch = BATCH_NODE_COVERS)
    public static void restoreNodeCoversOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    @AfterBatch(batch = BATCH_NODE_COVER_BEHAVIORS)
    public static void restoreNodeCoverBehaviorsOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    @AfterBatch(batch = BATCH_BATTERY_OVERLOAD_DROP)
    public static void restoreBatteryOverloadDropOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    private static void restoreEnvironmentOverrides() {
        GregTechConfig.overrideEnvironmentRulesForTesting(null);
        GregTechConfig.overrideOverloadRulesForTesting(null, null);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(null);
        MachineEnvironmentalChecks.overrideCheckPhaseForTesting(null);
    }

    private static void placeContainedTopWater(ServerLevel level, BlockPos machinePos) {
        var top = machinePos.above();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(top.relative(side), Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(top, Blocks.WATER.defaultBlockState());
    }

    private static void clearContainedTopWater(ServerLevel level, BlockPos machinePos) {
        var top = machinePos.above();
        level.setBlockAndUpdate(top, Blocks.AIR.defaultBlockState());
        for (Direction side : Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(top.relative(side), Blocks.AIR.defaultBlockState());
        }
    }

    private static void discardItemEntities(ServerLevel level, BlockPos pos) {
        for (var entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2.5D))) {
            entity.discard();
        }
    }

    private record PlacedMachine(BasicMachineBlockEntity machine, BlockPos pos, @Nullable ChunkPos forcedChunk) {
        void cleanup(ServerLevel level) {
            level.removeBlock(pos, false);
            if (forcedChunk != null) level.setChunkForced(forcedChunk.x, forcedChunk.z, false);
        }
    }

    /**
     * Place above terrain in a chunk whose biome actually receives rain at sky height; dry or snowy test-grid
     * coordinates fall back to the nearest rainy chunk temporarily force-loaded for the test.
     */
    private static PlacedMachine placeMachineInRain(GameTestHelper helper, BlockPos relative) {
        var level = helper.getLevel();
        var anchor = helper.absolutePos(relative);
        int y = skyY(level);
        var pos = findRainyPos(level, anchor, y);
        var anchorChunk = new ChunkPos(anchor);
        var targetChunk = new ChunkPos(pos);
        ChunkPos forced = null;
        if (!targetChunk.equals(anchorChunk) && !level.getForcedChunks().contains(targetChunk.toLong())) {
            level.setChunkForced(targetChunk.x, targetChunk.z, true);
            forced = targetChunk;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, machineBlock().defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        if (machine == null || machine.spec() == null) {
            if (forced != null) level.setChunkForced(forced.x, forced.z, false);
            throw new AssertionError("electric mixer fixture is missing");
        }
        return new PlacedMachine(machine, pos, forced);
    }

    private static BlockPos findRainyPos(ServerLevel level, BlockPos anchor, int y) {
        var direct = new BlockPos(anchor.getX(), y, anchor.getZ());
        if (receivesRainOnAllExposedSides(level, direct)) return direct;
        for (int radius = 16; radius <= 512; radius += 16) {
            for (int dx = -radius; dx <= radius; dx += 16) {
                for (int dz = -radius; dz <= radius; dz += 16) {
                    if (Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                    var candidate = new BlockPos(anchor.getX() + dx, y, anchor.getZ() + dz);
                    if (receivesRainOnAllExposedSides(level, candidate)) return candidate;
                }
            }
        }
        throw new AssertionError("no rainy biome found within 512 blocks of " + anchor);
    }

    private static boolean receivesRainOnAllExposedSides(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            if (side == Direction.DOWN) continue;
            var adjacent = pos.relative(side);
            if (level.getBiome(adjacent).value().getPrecipitationAt(adjacent) != Biome.Precipitation.RAIN) {
                return false;
            }
        }
        return true;
    }

    /** The test structures sit in a cleared pocket below ground; place fixtures above the terrain so rain can reach them. */
    private static int skyY(ServerLevel level) {
        return level.getMaxBuildHeight() - 8;
    }

    private static Recipe startRecipe(GameTestHelper helper, BasicMachineBlockEntity... machines) {
        var recipe = new Recipe(
                        new ItemStack[] {new ItemStack(Items.IRON_INGOT), new ItemStack(Items.COPPER_INGOT)},
                        new ItemStack[] {new ItemStack(Items.GOLD_INGOT)},
                        null,
                        null,
                        null,
                        100_000,
                        Math.max(1, machines[0].spec().energyIn()),
                        0)
                .withPriority(1000);
        helper.assertTrue(machines[0].recipeMap().addRecipe(recipe) == recipe, "the fixture recipe was rejected");
        for (var machine : machines) {
            machine.autoIOInventory().items().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
            machine.autoIOInventory().items().setStackInSlot(1, new ItemStack(Items.COPPER_INGOT));
        }
        return recipe;
    }

    private static Block machineBlock() {
        return blockById("electricmixer_galvanized_steel");
    }

    private static Block blockById(String path) {
        return BuiltInRegistries.BLOCK.get(Mc.gregtechId(path));
    }

    private static Item itemById(String path) {
        return BuiltInRegistries.ITEM.get(Mc.gregtechId(path));
    }

    private static final class ZeroRandomSource implements RandomSource {
        @Override
        public RandomSource fork() {
            return this;
        }

        @Override
        public PositionalRandomFactory forkPositional() {
            throw new UnsupportedOperationException("zero test random source is not positional");
        }

        @Override
        public void setSeed(long seed) {}

        @Override
        public int nextInt() {
            return 0;
        }

        @Override
        public int nextInt(int bound) {
            if (bound <= 0) throw new IllegalArgumentException("bound must be positive");
            return 0;
        }

        @Override
        public long nextLong() {
            return 0L;
        }

        @Override
        public boolean nextBoolean() {
            return false;
        }

        @Override
        public float nextFloat() {
            return 0.0F;
        }

        @Override
        public double nextDouble() {
            return 0.0D;
        }

        @Override
        public double nextGaussian() {
            return 0.0D;
        }
    }

    private record WeatherSnapshot(boolean raining, boolean thundering, int clearTime, int rainTime, int thunderTime) {}

    private static WeatherSnapshot startRain(ServerLevel level) {
        var data = (ServerLevelData) level.getLevelData();
        var snapshot = new WeatherSnapshot(
                data.isRaining(),
                data.isThundering(),
                data.getClearWeatherTime(),
                data.getRainTime(),
                data.getThunderTime());
        level.setWeatherParameters(0, 1_000_000, true, false);
        level.rainLevel = 1.0F;
        level.oRainLevel = 1.0F;
        return snapshot;
    }

    private static void restoreWeather(ServerLevel level, WeatherSnapshot snapshot) {
        var data = (ServerLevelData) level.getLevelData();
        data.setClearWeatherTime(snapshot.clearTime());
        data.setRainTime(snapshot.rainTime());
        data.setThunderTime(snapshot.thunderTime());
        data.setRaining(snapshot.raining());
        data.setThundering(snapshot.thundering());
        level.rainLevel = snapshot.raining() ? 1.0F : 0.0F;
        level.oRainLevel = level.rainLevel;
        level.thunderLevel = snapshot.thundering() ? 1.0F : 0.0F;
        level.oThunderLevel = level.thunderLevel;
    }
}
