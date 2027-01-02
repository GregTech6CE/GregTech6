package gregtech.gametest;

import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.machine.EngineBlock;
import gregtech.content.blockentity.machine.PistonEngineBlockEntity;
import gregtech.content.blockentity.machine.BoilerTankBlockEntity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.nbt.CompoundTag;
import gregtech.content.block.misc.AutoHammerBlock;
import gregtech.content.block.misc.AutoHammerBlockEntity;
import gregtech.content.block.tool.MaterialAnvilBlock;
import gregtech.content.blockentity.machine.HopperBlockEntity;
import gregtech.content.blockentity.machine.KineticDieselEngineBlockEntity;
import gregtech.content.blockentity.machine.KineticRotationEngineBlockEntity;
import gregtech.content.blockentity.tool.MaterialAnvilBlockEntity;
import gregtech.content.cover.CoverAdmission;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.cover.MaterialCoverRules;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTManualStations;
import gregtech.content.tool.AnvilRules;
import gregtech.content.tool.AnvilWorkpieceDisplay;
import gregtech.content.tool.AutoHammerControl.ReadinessMode;
import gregtech.content.tool.AutoHammerControl.StrikeMode;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.StackData;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlers;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestGameCompat;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** End-to-end runtime verification for Phase 1 & 2: rotation engine, auto-hammer modes, and anvil 6-face I/O. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class AnvilAutomationTests {
    private static final String BATCH = "anvil_automation";

    private AnvilAutomationTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void nativePlateCoversAndAnvilWorkpiecesKeepDistinctAdmission(GameTestHelper helper) {
        var plate = GTItems.getStack(MaterialPrefix.plate, GTMaterialRegistry.get("Steel"));
        CoverUtilityBehaviors.cycleDesign(plate, MaterialCoverRules.designCount("plate", "Steel"));
        var cover = CoverItems.materialPlate(plate);
        helper.assertTrue(CoverUtilityBehaviors.design(plate) == 1
                        && cover != null && cover.equals(AnvilWorkpieceDisplay.materialForm(plate))
                        && CoverItems.isCover(plate), "a native plate with design data remains a cover and workpiece");
        var pane = new ItemStack(Items.GLASS_PANE);
        helper.assertTrue(!CoverItems.isCover(pane) && AnvilWorkpieceDisplay.materialForm(pane) == null,
                "a vanilla plate alias keeps its own model and cannot become a GT plate cover");
        var ingot = new ItemStack(Items.IRON_INGOT);
        var form = AnvilWorkpieceDisplay.materialForm(ingot);
        helper.assertTrue(form != null && form.prefix() == MaterialPrefix.ingot, "a pure vanilla ingot uses the GT model");
        StackData.putInt(ingot, "marked", 1);
        helper.assertTrue(AnvilWorkpieceDisplay.materialForm(ingot) == null,
                "a data-bearing foreign item keeps its original model");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void anvilSixFaceDirectionalIoAndBackpressure(GameTestHelper helper) {
        var level = helper.getLevel();
        var anvilPos = helper.absolutePos(new BlockPos(1, 2, 1));
        var hopperPos = anvilPos.below();
        var steel = GTMaterialRegistry.get("Steel");
        var plate = GTItems.getStack(MaterialPrefix.plate, steel, 1);
        var doublePlate = GTItems.getStack(MaterialPrefix.plateDouble, steel, 1);

        // Place anvil facing NORTH: small end = WEST (slot 0), big end = EAST (slot 1), wide/top = balanced.
        var anvil = placeAnvil(helper, anvilPos, Direction.NORTH);

        GTItemHandler smallEnd = BlockCapabilities.itemHandler(anvil, Direction.WEST);
        GTItemHandler bigEnd = BlockCapabilities.itemHandler(anvil, Direction.EAST);
        GTItemHandler wideSide = BlockCapabilities.itemHandler(anvil, Direction.NORTH);
        GTItemHandler bottom = BlockCapabilities.itemHandler(anvil, Direction.DOWN);
        helper.assertTrue(
                smallEnd != null && bigEnd != null && wideSide != null && bottom != null,
                "anvil exposes capabilities on all faces");

        // Small end inserts strictly into slot 0; big end inserts strictly into slot 1.
        helper.assertTrue(
                GTItemHandlers.insertItem(smallEnd, plate.copy(), false).isEmpty(), "small end accepts plate");
        helper.assertTrue(
                anvil.workpiece(0).getCount() == 1 && anvil.workpiece(1).isEmpty(),
                "small end routes only to work[0]");
        helper.assertTrue(
                GTItemHandlers.insertItem(bigEnd, doublePlate.copy(), false).isEmpty(),
                "big end accepts double plate");
        helper.assertTrue(
                anvil.workpiece(0).getCount() == 1 && anvil.workpiece(1).is(doublePlate.getItem()),
                "big end routes only to work[1]");

        // Powered strike produces triple plate into output buffer, not dropped into world.
        long wear = anvil.usePoweredHammer(AnvilRules.Surface.TOP, 100000, 2);
        helper.assertTrue(wear > 0, "powered strike forges plate + doublePlate -> triplePlate");
        var triplePlate = GTItems.getStack(MaterialPrefix.plateTriple, steel, 1);
        helper.assertTrue(
                anvil.outputSlot(0).is(triplePlate.getItem()) && anvil.outputSlot(0).getCount() == 1,
                "result lands in anvil output buffer");

        // Bottom GT hopper extracts directly from anvil bottom output; block its EAST spout so it holds the item.
        var hopperBlock = BuiltInRegistries.BLOCK.get(id("hopper_bronze"));
        level.setBlockAndUpdate(hopperPos.east(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(
                hopperPos, hopperBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.EAST));
        var hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
        for (int i = 0; i < 6; i++) {
            MaterialAnvilBlockEntity.serverTick(level, anvilPos, anvil.getBlockState(), anvil);
            HopperBlockEntity.serverTick(level, hopperPos, hopper.getBlockState(), hopper);
        }
        helper.assertTrue(
                anvil.outputSlot(0).isEmpty() && hopper.getStackInSlot(0).is(triplePlate.getItem()),
                "anvil bottom auto-output and hopper extraction move triple plate cleanly");

        // Wide side alternates 1:1 into work[0] and work[1].
        for (int i = 0; i < 4; i++) {
            helper.assertTrue(
                    GTItemHandlers.insertItem(wideSide, plate.copy(), false).isEmpty(),
                    "wide side accepts plate " + i);
        }
        helper.assertTrue(
                anvil.workpiece(0).getCount() == 2 && anvil.workpiece(1).getCount() == 2,
                "wide side balances 4 plates as 2 + 2");

        // Fill output buffer completely -> powered strike refuses without consuming inputs or durability.
        level.setBlockAndUpdate(hopperPos, Blocks.AIR.defaultBlockState());
        for (int i = 0; i < 64; i++) {
            GTItemHandlers.insertItem(smallEnd, plate.copy(), false);
            GTItemHandlers.insertItem(bigEnd, plate.copy(), false);
            if (anvil.usePoweredHammer(AnvilRules.Surface.TOP, 100000, 2) == 0) break;
        }
        // Fill second output slot too using a distinct output (stick -> ring on small end).
        var stick = GTItems.getStack(MaterialPrefix.stick, steel, 1);
        var backupAnvil = placeAnvil(helper, helper.absolutePos(new BlockPos(3, 2, 1)), Direction.NORTH);
        GTItemHandler bSmall = BlockCapabilities.itemHandler(backupAnvil, Direction.WEST);
        GTItemHandler bBig = BlockCapabilities.itemHandler(backupAnvil, Direction.EAST);
        for (int i = 0; i < 64; i++) {
            GTItemHandlers.insertItem(bSmall, plate.copy(), false);
            GTItemHandlers.insertItem(bBig, plate.copy(), false);
            helper.assertTrue(
                    backupAnvil.usePoweredHammer(AnvilRules.Surface.TOP, 100000, 2) > 0, "fill output slot 0");
        }
        for (int i = 0; i < 64; i++) {
            GTItemHandlers.insertItem(bSmall, plate.copy(), false);
            GTItemHandlers.insertItem(bBig, doublePlate.copy(), false);
            helper.assertTrue(
                    backupAnvil.usePoweredHammer(AnvilRules.Surface.TOP, 100000, 2) > 0, "fill output slot 1");
        }
        GTItemHandlers.insertItem(bSmall, stick.copy(), false);
        long durBefore = backupAnvil.remainingDurability();
        helper.assertTrue(
                backupAnvil.usePoweredHammer(AnvilRules.Surface.SMALL, 100000, 2) == 0,
                "full output buffer refuses strike");
        helper.assertTrue(
                backupAnvil.remainingDurability() == durBefore && backupAnvil.workpiece(0).is(stick.getItem()),
                "backpressured strike preserves durability and workpiece");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 120)
    public static void bronzeRotationEngineDrivesBronzeAutoHammerWithToolModes(GameTestHelper helper) {
        var level = helper.getLevel();
        var anvilPos = helper.absolutePos(new BlockPos(2, 2, 2));
        var hammerPos = anvilPos.north(); // on anvil's wide side (NORTH)
        var enginePos = hammerPos.north();
        var steel = GTMaterialRegistry.get("Steel");
        var plate = GTItems.getStack(MaterialPrefix.plate, steel, 1);
        var doublePlate = GTItems.getStack(MaterialPrefix.plateDouble, steel, 1);

        var anvil = placeAnvil(helper, anvilPos, Direction.NORTH);
        var hammerBlock = (AutoHammerBlock) BuiltInRegistries.BLOCK.get(id("auto_hammer_bronze"));
        level.setBlockAndUpdate(
                hammerPos, hammerBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var hammer = (AutoHammerBlockEntity) level.getBlockEntity(hammerPos);

        var engineBlock = (EngineBlock) BuiltInRegistries.BLOCK.get(id("engine_rotation_bronze"));
        level.setBlockAndUpdate(
                enginePos, engineBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var engine = (KineticRotationEngineBlockEntity) level.getBlockEntity(enginePos);
        helper.assertTrue(
                engine.getEnergySizeOutputMax(GregTechTags.Energy.KU, Direction.SOUTH)
                        == engine.spec().outputRate(),
                "rotation engine single-packet KU max equals outputRate");

        // Configure hammer via screwdriver (FORCE_TOP from wide side) and monkey wrench (NON_EMPTY -> SINGLE_SLOT -> BOTH_SLOTS).
        Player player = mockPlayer(helper);
        var hit = new BlockHitResult(Vec3.atCenterOf(hammerPos), Direction.UP, hammerPos, false);
        useBlock(helper, player, hit, GTToolHelper.displayTool(GTToolType.SCREWDRIVER));
        helper.assertTrue(hammer.strikeMode() == StrikeMode.FORCE_TOP, "screwdriver cycles to FORCE_TOP");
        useBlock(helper, player, hit, GTToolHelper.displayTool(GTToolType.MONKEY_WRENCH));
        helper.assertTrue(hammer.readinessMode() == ReadinessMode.SINGLE_SLOT, "first wrench click cycles to SINGLE_SLOT");
        useBlock(helper, player, hit, GTToolHelper.displayTool(GTToolType.MONKEY_WRENCH));
        helper.assertTrue(hammer.readinessMode() == ReadinessMode.BOTH_SLOTS, "second wrench click cycles to BOTH_SLOTS");

        // With only 1 plate in work[0], BOTH_SLOTS must NEVER flatten plate into itemCasing,
        // while GT6 WASTE_ENERGY keeps draining rotation engine ruBuffer so upstream does not stall.
        GTItemHandler smallEnd = BlockCapabilities.itemHandler(anvil, Direction.WEST);
        GTItemHandlers.insertItem(smallEnd, plate.copy(), false);
        for (int t = 0; t < 32; t++) {
            long injected = engine.doInject(GregTechTags.Energy.RU, Direction.EAST, 32, 1, true);
            helper.assertTrue(injected == 1, "rotation engine keeps accepting RU under WASTE_ENERGY");
            KineticRotationEngineBlockEntity.serverTick(level, enginePos, engine.getBlockState(), engine);
            hammer.tick();
        }
        helper.assertTrue(engine.storedRu() == 0 && engine.isActive(), "WASTE_ENERGY drains ruBuffer without stalling");
        helper.assertTrue(
                anvil.workpiece(0).is(plate.getItem()) && anvil.outputSlot(0).isEmpty(),
                "BOTH_SLOTS prevents flattening lone plate into itemCasing");

        // Insert second plate into work[1] -> bronze rotation engine powers bronze hammer without exploding!
        GTItemHandler bigEnd = BlockCapabilities.itemHandler(anvil, Direction.EAST);
        GTItemHandlers.insertItem(bigEnd, plate.copy(), false);
        for (int t = 0; t < 80; t++) {
            engine.doInject(GregTechTags.Energy.RU, Direction.EAST, 32, 1, true);
            KineticRotationEngineBlockEntity.serverTick(level, enginePos, engine.getBlockState(), engine);
            hammer.tick();
            if (!anvil.outputSlot(0).isEmpty()) break;
        }
        helper.assertTrue(
                level.getBlockEntity(hammerPos) == hammer,
                "bronze auto-hammer survives single-side bronze rotation engine without overvoltage explosion");
        helper.assertTrue(
                anvil.outputSlot(0).is(doublePlate.getItem()) && anvil.outputSlot(0).getCount() == 1,
                "horizontal wide-side hammer in FORCE_TOP + BOTH_SLOTS forges double steel plate");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void wroughtIronAndAnnealedCopperSelfForgeWhileGalvanizedSteelDoesNot(GameTestHelper helper) {
        var wroughtIron = GTMaterialRegistry.get("WroughtIron");
        var annealedCopper = GTMaterialRegistry.get("AnnealedCopper");
        var galvanized = GTMaterialRegistry.get("SteelGalvanized");

        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var anvil = placeAnvil(helper, pos, Direction.NORTH);
        GTItemHandler small = BlockCapabilities.itemHandler(anvil, Direction.WEST);
        GTItemHandler big = BlockCapabilities.itemHandler(anvil, Direction.EAST);

        // WroughtIron plate + plate -> plateDouble succeeds.
        GTItemHandlers.insertItem(small, GTItems.getStack(MaterialPrefix.plate, wroughtIron, 1), false);
        GTItemHandlers.insertItem(big, GTItems.getStack(MaterialPrefix.plate, wroughtIron, 1), false);
        helper.assertTrue(anvil.usePoweredHammer(AnvilRules.Surface.TOP, 100000, 2) > 0, "WroughtIron self-forges");
        helper.assertTrue(
                anvil.outputSlot(0).is(GTItems.getStack(MaterialPrefix.plateDouble, wroughtIron).getItem()),
                "WroughtIron produces double plate");

        // AnnealedCopper plate + plate -> plateDouble succeeds.
        var anvil2 = placeAnvil(helper, helper.absolutePos(new BlockPos(2, 2, 1)), Direction.NORTH);
        GTItemHandlers.insertItem(
                BlockCapabilities.itemHandler(anvil2, Direction.WEST),
                GTItems.getStack(MaterialPrefix.plate, annealedCopper, 1),
                false);
        GTItemHandlers.insertItem(
                BlockCapabilities.itemHandler(anvil2, Direction.EAST),
                GTItems.getStack(MaterialPrefix.plate, annealedCopper, 1),
                false);
        helper.assertTrue(
                anvil2.usePoweredHammer(AnvilRules.Surface.TOP, 100000, 2) > 0, "AnnealedCopper self-forges");
        helper.assertTrue(
                anvil2.outputSlot(0).is(GTItems.getStack(MaterialPrefix.plateDouble, annealedCopper).getItem()),
                "AnnealedCopper produces double plate");

        // SteelGalvanized plate + plate must NOT have an anvil double-plate self-forging recipe.
        var anvil3 = placeAnvil(helper, helper.absolutePos(new BlockPos(3, 2, 1)), Direction.NORTH);
        GTItemHandlers.insertItem(
                BlockCapabilities.itemHandler(anvil3, Direction.WEST),
                GTItems.getStack(MaterialPrefix.plate, galvanized, 1),
                false);
        GTItemHandlers.insertItem(
                BlockCapabilities.itemHandler(anvil3, Direction.EAST),
                GTItems.getStack(MaterialPrefix.plate, galvanized, 1),
                false);
        helper.assertTrue(
                anvil3.usePoweredHammer(AnvilRules.Surface.TOP, 100000, 2) == 0,
                "SteelGalvanized stays excluded from anvil self-forging");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 80)
    public static void wasteEnergyPreventsUpstreamStallAndNeverStrikesUnreadyTargets(GameTestHelper helper) {
        var level = helper.getLevel();
        // 1) Rotation engine -> auto-hammer -> empty Steel anvil: engine drains RU cleanly (no 0 RU/t stall),
        // hammer never strikes or stores idle KU.
        var anvilPos = helper.absolutePos(new BlockPos(1, 2, 3));
        var hammerPos = anvilPos.north();
        var enginePos = hammerPos.north();
        placeAnvil(helper, anvilPos, Direction.NORTH);
        var hammerBlock = (AutoHammerBlock) BuiltInRegistries.BLOCK.get(id("auto_hammer_bronze"));
        level.setBlockAndUpdate(
                hammerPos, hammerBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var hammer = (AutoHammerBlockEntity) level.getBlockEntity(hammerPos);
        var engineBlock = (EngineBlock) BuiltInRegistries.BLOCK.get(id("engine_rotation_bronze"));
        level.setBlockAndUpdate(
                enginePos, engineBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var engine = (KineticRotationEngineBlockEntity) level.getBlockEntity(enginePos);

        long injectedRu = 0;
        for (int t = 0; t < 40; t++) {
            injectedRu += engine.doInject(GregTechTags.Energy.RU, Direction.EAST, 32, 1, true) * 32;
            KineticRotationEngineBlockEntity.serverTick(level, enginePos, engine.getBlockState(), engine);
            hammer.tick();
        }
        helper.assertTrue(
                injectedRu == 40L * 32L && engine.storedRu() == 0 && engine.isActive(),
                "rotation engine continuously consumes RU under WASTE_ENERGY instead of stalling at 0 RU/t");
        helper.assertTrue(
                hammer.storedEnergy() == 0 && !hammer.isActive() && !hammer.coverPossible(Direction.UP),
                "empty anvil leaves auto-hammer unready with 0 stored KU and no false strikes");

        // 2) Igniter-only solid burning box: hammer still never strikes and reports coverPossible == false.
        var boxPos = helper.absolutePos(new BlockPos(3, 2, 3));
        var boxHammerPos = boxPos.north();
        var boxEnginePos = boxHammerPos.north();
        level.setBlockAndUpdate(boxPos, BuiltInRegistries.BLOCK.get(id("burning_box_solid_bronze")).defaultBlockState());
        level.setBlockAndUpdate(
                boxHammerPos, hammerBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var boxHammer = (AutoHammerBlockEntity) level.getBlockEntity(boxHammerPos);
        level.setBlockAndUpdate(
                boxEnginePos, engineBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var boxEngine = (KineticRotationEngineBlockEntity) level.getBlockEntity(boxEnginePos);
        for (int t = 0; t < 40; t++) {
            boxEngine.doInject(GregTechTags.Energy.RU, Direction.EAST, 32, 1, true);
            KineticRotationEngineBlockEntity.serverTick(level, boxEnginePos, boxEngine.getBlockState(), boxEngine);
            boxHammer.tick();
        }
        helper.assertTrue(
                boxHammer.storedEnergy() == 0 && !boxHammer.isActive() && !boxHammer.coverPossible(Direction.UP),
                "igniter-only burning box never triggers hammer work and reports not ready");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 80)
    public static void autoHammerSupportsPossibleDetectorAndSwitchCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var anvilPos = helper.absolutePos(new BlockPos(2, 2, 2));
        var hammerPos = anvilPos.north();
        var steel = GTMaterialRegistry.get("Steel");
        var plate = GTItems.getStack(MaterialPrefix.plate, steel, 1);
        var doublePlate = GTItems.getStack(MaterialPrefix.plateDouble, steel, 1);

        var anvil = placeAnvil(helper, anvilPos, Direction.NORTH);
        var hammerBlock = (AutoHammerBlock) BuiltInRegistries.BLOCK.get(id("auto_hammer_bronze"));
        level.setBlockAndUpdate(
                hammerPos, hammerBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var hammer = (AutoHammerBlockEntity) level.getBlockEntity(hammerPos);
        hammer.setStrikeMode(StrikeMode.FORCE_TOP);
        hammer.setReadinessMode(ReadinessMode.BOTH_SLOTS);

        // Attach Activity Detector (Possible) on UP face and Redstone Machine Switch on WEST face.
        ItemStack detector = new ItemStack(BuiltInRegistries.ITEM.get(id("activity_detector_possible")));
        ItemStack switchCover = new ItemStack(BuiltInRegistries.ITEM.get(id("redstone_machine_switch")));
        helper.assertTrue(hammer.attachCover(Direction.UP, detector), "auto-hammer accepts activity_detector_possible");
        helper.assertTrue(
                hammer.attachCover(Direction.WEST, switchCover), "auto-hammer accepts redstone_machine_switch");

        // Unpowered redstone switch disables the hammer; empty anvil emits signal 0 from detector.
        hammer.tick();
        helper.assertTrue(hammer.stopped(), "unpowered redstone switch disables auto-hammer");
        helper.assertTrue(
                hammer.getBlockState().getSignal(level, hammerPos, Direction.DOWN) == 0,
                "possible detector emits 0 on empty anvil");

        // Single plate under BOTH_SLOTS still emits 0.
        GTItemHandler small = BlockCapabilities.itemHandler(anvil, Direction.WEST);
        GTItemHandler big = BlockCapabilities.itemHandler(anvil, Direction.EAST);
        GTItemHandlers.insertItem(small, plate.copy(), false);
        hammer.tick();
        helper.assertTrue(
                hammer.getBlockState().getSignal(level, hammerPos, Direction.DOWN) == 0,
                "possible detector emits 0 when BOTH_SLOTS has only 1 plate");

        // Second plate arrives -> detector emits 15 EVEN while hammer is stopped (enabling source-side wake-up).
        GTItemHandlers.insertItem(big, plate.copy(), false);
        hammer.tick();
        helper.assertTrue(
                hammer.coverPossible(Direction.UP)
                        && hammer.getBlockState().getSignal(level, hammerPos, Direction.DOWN) == 15,
                "possible detector emits 15 once BOTH_SLOTS workpiece pair is ready");

        // Power the WEST switch cover -> hammer enables cleanly.
        level.setBlockAndUpdate(hammerPos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        hammer.tick();
        helper.assertTrue(!hammer.stopped(), "powered redstone switch re-enables auto-hammer");

        // Oversized KU packets (> 2 * input) are discarded without charging, striking, or exploding.
        helper.assertTrue(
                hammer.doInject(GregTechTags.Energy.KU, Direction.NORTH, 16, 1, true) == 1
                        && hammer.storedEnergy() == 16,
                "seed non-zero stored KU before oversized packet check");
        helper.assertTrue(
                hammer.doInject(GregTechTags.Energy.KU, Direction.NORTH, 32, 2, true) == 2
                        && hammer.doInject(GregTechTags.Energy.KU, Direction.NORTH, -32, 1, true) == 1
                        && !hammer.isRemoved()
                        && level.getBlockEntity(hammerPos) == hammer
                        && hammer.storedEnergy() == 16,
                "oversized KU packets are discarded without altering stored KU, striking, or exploding");
        hammer.tick();
        helper.assertTrue(
                !hammer.isRemoved() && anvil.outputSlot(0).isEmpty() && hammer.storedEnergy() == 16,
                "oversized KU discard leaves hammer intact, preserves stored KU, and does not trigger an anvil strike");

        // Full anvil output buffer causes detector to drop back to 0.
        anvil.insertIntoOutput(doublePlate.copyWithCount(64));
        anvil.insertIntoOutput(GTItems.getStack(MaterialPrefix.plateTriple, steel, 64));
        hammer.tick();
        helper.assertTrue(
                !hammer.coverPossible(Direction.UP)
                        && hammer.getBlockState().getSignal(level, hammerPos, Direction.DOWN) == 0,
                "possible detector drops to 0 when anvil output buffer is full");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 120)
    public static void autoHammerSupportsAllRedstoneSignalPanelsWithoutSelfFeedback(GameTestHelper helper) {
        var level = helper.getLevel();
        var steel = GTMaterialRegistry.get("Steel");
        var plate = GTItems.getStack(MaterialPrefix.plate, steel, 1);
        var doublePlate = GTItems.getStack(MaterialPrefix.plateDouble, steel, 1);
        var hammerBlock = (AutoHammerBlock) BuiltInRegistries.BLOCK.get(id("auto_hammer_bronze"));

        // 1) All four activity detectors (possible / running / processing / success) on one hammer.
        var anvil1Pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var hammer1Pos = anvil1Pos.north();
        var anvil1 = placeAnvil(helper, anvil1Pos, Direction.NORTH);
        level.setBlockAndUpdate(
                hammer1Pos, hammerBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var hammer1 = (AutoHammerBlockEntity) level.getBlockEntity(hammer1Pos);
        hammer1.setStrikeMode(StrikeMode.FORCE_TOP);
        hammer1.setReadinessMode(ReadinessMode.BOTH_SLOTS);

        helper.assertTrue(
                hammer1.attachCover(
                        Direction.UP, new ItemStack(BuiltInRegistries.ITEM.get(id("activity_detector_possible")))),
                "attach activity_detector_possible");
        helper.assertTrue(
                hammer1.attachCover(
                        Direction.EAST, new ItemStack(BuiltInRegistries.ITEM.get(id("activity_detector_running")))),
                "attach activity_detector_running");
        helper.assertTrue(
                hammer1.attachCover(
                        Direction.WEST, new ItemStack(BuiltInRegistries.ITEM.get(id("activity_detector_processing")))),
                "attach activity_detector_processing");
        helper.assertTrue(
                hammer1.attachCover(
                        Direction.DOWN, new ItemStack(BuiltInRegistries.ITEM.get(id("activity_detector_success")))),
                "attach activity_detector_success");

        hammer1.tick();
        helper.assertTrue(
                hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.DOWN) == 0
                        && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.WEST) == 0
                        && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.EAST) == 0
                        && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.UP) == 0,
                "all four detectors emit 0 on idle empty anvil");

        GTItemHandlers.insertItem(BlockCapabilities.itemHandler(anvil1, Direction.WEST), plate.copy(), false);
        GTItemHandlers.insertItem(BlockCapabilities.itemHandler(anvil1, Direction.EAST), plate.copy(), false);
        hammer1.tick();
        helper.assertTrue(
                hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.DOWN) == 15
                        && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.WEST) == 0,
                "ready idle hammer emits possible=15 and running=0");

        // Charge halfway (512 KU of 1000 KU): running turns ON while processing/success stay 0.
        for (int t = 0; t < 16; t++) {
            hammer1.doInject(GregTechTags.Energy.KU, Direction.NORTH, 16, 2, true);
        }
        hammer1.tick();
        helper.assertTrue(
                hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.DOWN) == 15
                        && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.WEST) == 15
                        && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.EAST) == 0
                        && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.UP) == 0,
                "mid-charge hammer emits possible=15, running=15, processing=0, success=0");

        // Finish charging (1024 KU total) + reverse stroke -> forges double plate, clears 24 KU residual,
        // and drives running/processing/success=15 while possible drops to 0.
        for (int t = 0; t < 16; t++) {
            hammer1.doInject(GregTechTags.Energy.KU, Direction.NORTH, 16, 2, true);
        }
        hammer1.doInject(GregTechTags.Energy.KU, Direction.NORTH, -16, 2, true);
        hammer1.tick();
        helper.assertTrue(
                anvil1.outputSlot(0).is(doublePlate.getItem()) && hammer1.storedEnergy() == 0,
                "strike produces double plate and clears residual KU once anvil is empty");
        helper.assertTrue(
                hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.DOWN) == 0
                        && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.WEST) == 15
                        && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.EAST) == 15
                        && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.UP) == 15,
                "active strike emits possible=0, running=15, processing=15, success=15");

        // 2) Progress sensor + machine status display + automatic machine switch.
        var anvil2Pos = helper.absolutePos(new BlockPos(5, 2, 2));
        var hammer2Pos = anvil2Pos.north();
        var anvil2 = placeAnvil(helper, anvil2Pos, Direction.NORTH);
        level.setBlockAndUpdate(
                hammer2Pos, hammerBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var hammer2 = (AutoHammerBlockEntity) level.getBlockEntity(hammer2Pos);
        hammer2.setStrikeMode(StrikeMode.FORCE_TOP);
        hammer2.setReadinessMode(ReadinessMode.BOTH_SLOTS);
        helper.assertTrue(
                hammer2.attachCover(Direction.UP, new ItemStack(BuiltInRegistries.ITEM.get(id("progress_sensor")))),
                "attach progress_sensor");
        helper.assertTrue(
                hammer2.attachCover(
                        Direction.EAST,
                        new ItemStack(BuiltInRegistries.ITEM.get(id("machine_status_display_cover")))),
                "attach machine_status_display_cover");
        helper.assertTrue(
                hammer2.attachCover(
                        Direction.WEST, new ItemStack(BuiltInRegistries.ITEM.get(id("automatic_machine_switch")))),
                "attach automatic_machine_switch");

        hammer2.tick();
        helper.assertTrue(
                hammer2.stopped() && hammer2.getBlockState().getSignal(level, hammer2Pos, Direction.DOWN) == 0,
                "automatic_machine_switch stops idle hammer and progress_sensor emits 0");

        GTItemHandlers.insertItem(BlockCapabilities.itemHandler(anvil2, Direction.WEST), plate.copy(), false);
        GTItemHandlers.insertItem(BlockCapabilities.itemHandler(anvil2, Direction.EAST), plate.copy(), false);
        hammer2.tick();
        helper.assertTrue(!hammer2.stopped(), "automatic_machine_switch re-enables hammer when anvil becomes ready");
        for (int t = 0; t < 16; t++) {
            hammer2.doInject(GregTechTags.Energy.KU, Direction.NORTH, 16, 2, true);
        }
        hammer2.tick();
        int progressSignal = hammer2.getBlockState().getSignal(level, hammer2Pos, Direction.DOWN);
        helper.assertTrue(
                progressSignal > 0 && progressSignal < 15,
                "progress_sensor emits proportional mid-charge signal (got " + progressSignal + ")");

        // 3) Per-face GT6 cover redstone control: an emitting Activity Detector (Possible) on UP
        // powering adjacent redstone wire does not interfere with an unpowered Redstone Machine Switch on WEST.
        var anvil3Pos = helper.absolutePos(new BlockPos(2, 2, 5));
        var hammer3Pos = anvil3Pos.north();
        var anvil3 = placeAnvil(helper, anvil3Pos, Direction.NORTH);
        level.setBlockAndUpdate(
                hammer3Pos, hammerBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var hammer3 = (AutoHammerBlockEntity) level.getBlockEntity(hammer3Pos);
        hammer3.setStrikeMode(StrikeMode.FORCE_TOP);
        hammer3.setReadinessMode(ReadinessMode.BOTH_SLOTS);
        helper.assertTrue(
                hammer3.attachCover(
                        Direction.UP, new ItemStack(BuiltInRegistries.ITEM.get(id("activity_detector_possible")))),
                "attach detector on UP");
        helper.assertTrue(
                hammer3.attachCover(
                        Direction.WEST, new ItemStack(BuiltInRegistries.ITEM.get(id("redstone_machine_switch")))),
                "attach redstone_machine_switch on WEST");
        level.setBlockAndUpdate(hammer3Pos.above(), Blocks.REDSTONE_WIRE.defaultBlockState());
        GTItemHandlers.insertItem(BlockCapabilities.itemHandler(anvil3, Direction.WEST), plate.copy(), false);
        GTItemHandlers.insertItem(BlockCapabilities.itemHandler(anvil3, Direction.EAST), plate.copy(), false);

        for (int t = 0; t < 3; t++) {
            hammer3.tick();
            level.neighborChanged(hammer3Pos.above(), hammerBlock, hammer3Pos);
            helper.assertTrue(
                    hammer3.stopped()
                            && hammer3.coverPossible(Direction.UP)
                            && hammer3.getBlockState().getSignal(level, hammer3Pos, Direction.DOWN) == 15,
                    "UP detector stays ON while unpowered WEST switch keeps hammer stopped on tick " + t);
        }
        level.setBlockAndUpdate(hammer3Pos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        hammer3.tick();
        helper.assertTrue(!hammer3.stopped(), "powering WEST switch enables hammer");
        level.setBlockAndUpdate(hammer3Pos.west(), Blocks.AIR.defaultBlockState());
        hammer3.tick();
        helper.assertTrue(hammer3.stopped(), "removing WEST redstone cleanly stops hammer again");

        // Confirm hammer1 running/processing/success return to 0 after WORKING_TICKS elapses.
        helper.runAfterDelay(12, () -> {
            hammer1.tick();
            helper.assertTrue(
                    hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.WEST) == 0
                            && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.EAST) == 0
                            && hammer1.getBlockState().getSignal(level, hammer1Pos, Direction.UP) == 0,
                    "running/processing/success all drop to 0 after active window without stale residual KU");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void anvilInsertIntoOutputHandlesPartialFitWithoutDuplication(GameTestHelper helper) {
        var level = helper.getLevel();
        var anvilPos = helper.absolutePos(new BlockPos(2, 2, 2));
        var steel = GTMaterialRegistry.get("Steel");
        var doublePlate = GTItems.getStack(MaterialPrefix.plateDouble, steel, 1);
        var triplePlate = GTItems.getStack(MaterialPrefix.plateTriple, steel, 1);

        var anvil = placeAnvil(helper, anvilPos, Direction.NORTH);
        anvil.insertIntoOutput(doublePlate.copyWithCount(63));
        anvil.insertIntoOutput(triplePlate.copyWithCount(64));

        // Inserting 3 double plates fills the remaining 1 space in output[0] and drops ONLY the 2 overflow plates.
        anvil.insertIntoOutput(doublePlate.copyWithCount(3));
        helper.assertTrue(
                anvil.outputSlot(0).getCount() == 64 && anvil.outputSlot(1).getCount() == 64,
                "partial fit fills remaining slot space up to 64");
        var dropped = level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(anvilPos).inflate(2.0),
                e -> e.getItem().is(doublePlate.getItem()));
        int droppedCount = dropped.stream().mapToInt(e -> e.getItem().getCount()).sum();
        helper.assertTrue(
                droppedCount == 2,
                "partial fit drops only unplaced remainder (2), never whole stack (got " + droppedCount + ")");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 80)
    public static void balancedInputBatchSimulateMatchesExecuteAndSupportsExactTwoHopper(GameTestHelper helper) {
        var level = helper.getLevel();
        var steel = GTMaterialRegistry.get("Steel");
        var plate = GTItems.getStack(MaterialPrefix.plate, steel, 1);

        var anvilPos = helper.absolutePos(new BlockPos(1, 2, 1));
        var anvil = placeAnvil(helper, anvilPos, Direction.NORTH);
        GTItemHandler top = BlockCapabilities.itemHandler(anvil, Direction.UP);
        GTItemHandler wide = BlockCapabilities.itemHandler(anvil, Direction.NORTH);

        // Batch of 2 on empty anvil: simulate and execute both leave 0 remainder and split 1 + 1.
        ItemStack sim2 = GTItemHandlers.insertItem(top, plate.copyWithCount(2), true);
        ItemStack exec2 = GTItemHandlers.insertItem(top, plate.copyWithCount(2), false);
        helper.assertTrue(
                sim2.isEmpty()
                        && exec2.isEmpty()
                        && anvil.workpiece(0).getCount() == 1
                        && anvil.workpiece(1).getCount() == 1,
                "batch-2 top insertion matches simulate/execute and splits 1 + 1");

        // Batch of 3 on (1, 1): simulate and execute both leave 0 remainder and yield (3, 2).
        ItemStack sim3 = GTItemHandlers.insertItem(wide, plate.copyWithCount(3), true);
        ItemStack exec3 = GTItemHandlers.insertItem(wide, plate.copyWithCount(3), false);
        helper.assertTrue(
                sim3.isEmpty()
                        && exec3.isEmpty()
                        && anvil.workpiece(0).getCount() == 3
                        && anvil.workpiece(1).getCount() == 2,
                "batch-3 wide insertion matches simulate/execute and yields 3 + 2");

        // Near-full capacity check: fill to (63, 64), then batch-2 leaves exact remainder 1 in both simulate & execute.
        GTItemHandlers.insertItem(BlockCapabilities.itemHandler(anvil, Direction.WEST), plate.copyWithCount(60), false);
        GTItemHandlers.insertItem(BlockCapabilities.itemHandler(anvil, Direction.EAST), plate.copyWithCount(62), false);
        ItemStack simOverflow = GTItemHandlers.insertItem(top, plate.copyWithCount(2), true);
        ItemStack execOverflow = GTItemHandlers.insertItem(top, plate.copyWithCount(2), false);
        helper.assertTrue(
                simOverflow.getCount() == 1
                        && execOverflow.getCount() == 1
                        && anvil.workpiece(0).getCount() == 64
                        && anvil.workpiece(1).getCount() == 64,
                "near-full batch insertion agrees between simulate and execute");

        // GT hopper configured to exact mode = 2 feeding into anvil TOP balanced face.
        var anvil2Pos = helper.absolutePos(new BlockPos(3, 2, 1));
        var anvil2 = placeAnvil(helper, anvil2Pos, Direction.NORTH);
        var hopperPos = anvil2Pos.above();
        var hopperBlock = BuiltInRegistries.BLOCK.get(id("hopper_bronze"));
        level.setBlockAndUpdate(
                hopperPos, hopperBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN));
        var hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
        hopper.cycleMode(false);
        hopper.cycleMode(false);
        hopper.toggleExactMode();
        helper.assertTrue(hopper.getMode() == 2 && hopper.getExactMode(), "hopper set to exact-2 mode");
        hopper.setStackInSlot(0, plate.copyWithCount(4));

        for (int t = 0; t < 4; t++) {
            HopperBlockEntity.serverTick(level, hopperPos, hopper.getBlockState(), hopper);
        }
        helper.assertTrue(
                anvil2.workpiece(0).getCount() == 1
                        && anvil2.workpiece(1).getCount() == 1
                        && hopper.getStackInSlot(0).getCount() == 2,
                "exact-2 hopper pushes 2 plates into anvil TOP as 1 + 1 in one transfer");
        for (int t = 0; t < 4; t++) {
            HopperBlockEntity.serverTick(level, hopperPos, hopper.getBlockState(), hopper);
        }
        helper.assertTrue(
                anvil2.workpiece(0).getCount() == 2
                        && anvil2.workpiece(1).getCount() == 2
                        && hopper.getStackInSlot(0).isEmpty(),
                "exact-2 hopper completes second 1 + 1 batch cleanly");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void anvilUsesResolvedPriorityWithinHammerBudget(GameTestHelper helper) {
        var anvil = placeAnvil(helper, helper.absolutePos(new BlockPos(2, 2, 2)), Direction.NORTH);
        var map = MachineRecipeMaps.Anvil;
        var cheap = anvilRow(Items.ENDER_EYE, 625, 0);
        // Neither registered output is the actual high-priority product, regardless of bucket order.
        var resolved = anvilRow(Items.NAUTILUS_SHELL, 1250, 10).withCatalystInputs(0);
        var preferred = anvilRow(Items.GHAST_TEAR, 1250, 10)
                .withCatalystInputs(0)
                .withRuntimeResolver(items -> resolved);
        var rows = List.of(cheap, preferred);
        try {
            for (var row : rows) helper.assertTrue(map.addRecipe(row) != null, "anvil fixture row rejected");
            GTItemHandlers.insertItem(
                    BlockCapabilities.itemHandler(anvil, Direction.WEST),
                    new ItemStack(Items.POPPED_CHORUS_FRUIT, 2),
                    false);
            GTItemHandlers.insertItem(
                    BlockCapabilities.itemHandler(anvil, Direction.EAST), new ItemStack(Items.HEART_OF_THE_SEA), false);
            var input = List.of(anvil.workpiece(0), anvil.workpiece(1));
            var chosen = map.findRecipe(input, List.of(), false, 2, 0);
            helper.assertTrue(
                    chosen != null && chosen.getOutput(0).is(Items.NAUTILUS_SHELL),
                    "map selects the resolved high-priority row");
            var top = AnvilRules.Surface.TOP;
            helper.assertTrue(
                    anvil.requiredPoweredHammerWear(top) == 20_000
                            && anvil.usePoweredHammer(top, 20_000, 2) == 20_000
                            && anvil.outputSlot(0).is(Items.NAUTILUS_SHELL)
                            && anvil.workpiece(0).getCount() == 1
                            && anvil.workpiece(1).is(Items.HEART_OF_THE_SEA),
                    "demand and strike agree on the resolved product and retain the mirrored catalyst");
            helper.assertTrue(
                    anvil.usePoweredHammer(top, 10_000, 2) == 10_000
                            && anvil.outputSlot(1).is(Items.ENDER_EYE)
                            && anvil.workpiece(0).isEmpty()
                            && anvil.workpiece(1).isEmpty(),
                    "limited wear budget allows the cheaper row to consume both workpieces");
        } finally {
            map.removeAll(rows);
        }
        helper.succeed();
    }

    private static Recipe anvilRow(Item output, int ticks, int priority) {
        return new Recipe(
                        new ItemStack[] {new ItemStack(Items.HEART_OF_THE_SEA), new ItemStack(Items.POPPED_CHORUS_FRUIT)},
                        new ItemStack[] {new ItemStack(output)},
                        null,
                        null,
                        null,
                        ticks,
                        64,
                        0)
                .withPriority(priority);
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void anvilRequiresExactInputsOnDistinctSides(GameTestHelper helper) {
        var anvil = placeAnvil(helper, helper.absolutePos(new BlockPos(2, 2, 2)), Direction.NORTH);
        var map = MachineRecipeMaps.Anvil;
        var plain = new ItemStack(Items.POPPED_CHORUS_FRUIT);
        var marked = plain.copy();
        StackData.putInt(marked, "marked", 1);
        var row = new Recipe(
                new ItemStack[] {plain.copy(), plain.copy()},
                new ItemStack[] {new ItemStack(Items.NAUTILUS_SHELL)},
                null,
                null,
                null,
                20,
                64,
                0);
        row.exactItemInputs = true;
        try {
            helper.assertTrue(map.addRecipe(row) != null, "exact workpiece fixture rejected");
            GTItemHandlers.insertItem(
                    BlockCapabilities.itemHandler(anvil, Direction.WEST), plain.copyWithCount(2), false);
            GTItemHandlers.insertItem(BlockCapabilities.itemHandler(anvil, Direction.EAST), marked, false);
            var input = List.of(anvil.workpiece(0), anvil.workpiece(1));
            var chosen = map.findRecipe(input, List.of(), false, 2, 0);
            helper.assertTrue(
                    chosen != null && chosen.getOutput(0).is(Items.NAUTILUS_SHELL),
                    "pooled matching can reserve both plain items from the same stack");
            var top = AnvilRules.Surface.TOP;
            helper.assertTrue(
                    anvil.requiredPoweredHammerWear(top) == 0
                            && anvil.usePoweredHammer(top, 10_000, 2) == 0
                            && anvil.workpiece(0).getCount() == 2
                            && StackData.getInt(anvil.workpiece(1), "marked", 0) == 1
                            && anvil.outputSlot(0).isEmpty(),
                    "the anvil cannot substitute a marked workpiece for a separate exact input");
        } finally {
            map.removeAll(List.of(row));
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 80)
    public static void anvilCandidateLookupPreservesMirroredAndMismatchSemanticsAndStaysFast(GameTestHelper helper) {
        var level = helper.getLevel();
        var anvilPos = helper.absolutePos(new BlockPos(2, 2, 2));
        var hammerPos = anvilPos.north();
        var steel = GTMaterialRegistry.get("Steel");
        var plate = GTItems.getStack(MaterialPrefix.plate, steel, 1);
        var doublePlate = GTItems.getStack(MaterialPrefix.plateDouble, steel, 1);
        var triplePlate = GTItems.getStack(MaterialPrefix.plateTriple, steel, 1);
        var stick = GTItems.getStack(MaterialPrefix.stick, steel, 1);

        var anvil = placeAnvil(helper, anvilPos, Direction.NORTH);
        var hammerBlock = (AutoHammerBlock) BuiltInRegistries.BLOCK.get(id("auto_hammer_bronze"));
        level.setBlockAndUpdate(
                hammerPos, hammerBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var hammer = (AutoHammerBlockEntity) level.getBlockEntity(hammerPos);
        hammer.setStrikeMode(StrikeMode.FORCE_TOP);
        hammer.setReadinessMode(ReadinessMode.NON_EMPTY);

        GTItemHandler small = BlockCapabilities.itemHandler(anvil, Direction.WEST);
        GTItemHandler big = BlockCapabilities.itemHandler(anvil, Direction.EAST);

        // Mirrored input order (doublePlate in slot 0, plate in slot 1) still matches triplePlate.
        GTItemHandlers.insertItem(small, doublePlate.copy(), false);
        GTItemHandlers.insertItem(big, plate.copy(), false);
        helper.assertTrue(
                anvil.usePoweredHammer(AnvilRules.Surface.TOP, 100000, 2) > 0
                        && anvil.outputSlot(0).is(triplePlate.getItem()),
                "candidate-narrowed lookup preserves mirrored workpiece matching");
        BlockCapabilities.itemHandler(anvil, Direction.DOWN).extractItem(0, 64, false);

        // Empty-slot marker recipe: lone plate -> itemCasing matches; plate + stick mismatches.
        GTItemHandlers.insertItem(small, plate.copy(), false);
        helper.assertTrue(
                anvil.requiredPoweredHammerWear(AnvilRules.Surface.TOP) > 0,
                "single plate with empty second slot matches empty-slot marker recipe");
        GTItemHandlers.insertItem(big, stick.copy(), false);
        helper.assertTrue(
                anvil.requiredPoweredHammerWear(AnvilRules.Surface.TOP) == 0,
                "plate + stick must not match any top anvil recipe");

        // Benchmark exact reviewer scenario: 2 groups x 128 doEnergyInjection(KU, NORTH, 16, 2, false).
        var mismatchStats = measureHammerInjection(hammer, 128);
        helper.assertTrue(
                mismatchStats[0] == 2 && !hammer.coverPossible(Direction.UP),
                "mismatched plate + stick consumes KU under WASTE_ENERGY while reporting coverPossible=false");

        // Reset to plate + plate (matching case).
        var anvil2Pos = helper.absolutePos(new BlockPos(2, 2, 4));
        var hammer2Pos = anvil2Pos.north();
        var anvil2 = placeAnvil(helper, anvil2Pos, Direction.NORTH);
        level.setBlockAndUpdate(
                hammer2Pos, hammerBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var hammer2 = (AutoHammerBlockEntity) level.getBlockEntity(hammer2Pos);
        hammer2.setStrikeMode(StrikeMode.FORCE_TOP);
        hammer2.setReadinessMode(ReadinessMode.NON_EMPTY);
        GTItemHandlers.insertItem(BlockCapabilities.itemHandler(anvil2, Direction.WEST), plate.copy(), false);
        GTItemHandlers.insertItem(BlockCapabilities.itemHandler(anvil2, Direction.EAST), plate.copy(), false);
        var matchStats = measureHammerInjection(hammer2, 128);
        helper.assertTrue(matchStats[0] == 2, "matching plate + plate accepts 2 KU packets");

        double matchAvgMs = matchStats[1] / 128.0 / 1_000_000.0;
        double matchAvgKb = matchStats[2] / 128.0 / 1024.0;
        double mismatchAvgMs = mismatchStats[1] / 128.0 / 1_000_000.0;
        double mismatchAvgKb = mismatchStats[2] / 128.0 / 1024.0;
        com.mojang.logging.LogUtils.getLogger()
                .info(
                        "[ANVIL_BENCH] match: {} ms / {} KB per call; mismatch: {} ms / {} KB per call",
                        String.format(java.util.Locale.ROOT, "%.4f", matchAvgMs),
                        String.format(java.util.Locale.ROOT, "%.2f", matchAvgKb),
                        String.format(java.util.Locale.ROOT, "%.4f", mismatchAvgMs),
                        String.format(java.util.Locale.ROOT, "%.2f", mismatchAvgKb));
        helper.assertTrue(
                matchAvgMs < 5.0 && mismatchAvgMs < 5.0,
                "candidate-narrowed injection lookup stays well below 5 ms/call (match="
                        + matchAvgMs
                        + "ms, mismatch="
                        + mismatchAvgMs
                        + "ms)");
        helper.succeed();
    }

    /** Runs 2x {@code iterations} simulated injections; returns {lastResult, group2Nanos, group2AllocBytes}. */
    private static long[] measureHammerInjection(AutoHammerBlockEntity hammer, int iterations) {
        long last = 0;
        for (int i = 0; i < iterations; i++) {
            last = hammer.doEnergyInjection(GregTechTags.Energy.KU, Direction.NORTH, 16, 2, false);
        }
        var bean = java.lang.management.ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().getId();
        com.sun.management.ThreadMXBean allocBean =
                bean instanceof com.sun.management.ThreadMXBean t && t.isThreadAllocatedMemorySupported() ? t : null;
        long bytesBefore = allocBean != null ? allocBean.getThreadAllocatedBytes(tid) : 0L;
        long startNs = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            last = hammer.doEnergyInjection(GregTechTags.Energy.KU, Direction.NORTH, 16, 2, false);
        }
        long elapsedNs = System.nanoTime() - startNs;
        long bytesAfter = allocBean != null ? allocBean.getThreadAllocatedBytes(tid) : 0L;
        return new long[] {last, elapsedNs, Math.max(0L, bytesAfter - bytesBefore)};
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void pistonVariantsKeepTheirOwnInputsAndSpendOneStroke(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var flux = (EngineBlock) BuiltInRegistries.BLOCK.get(id("engine_flux_invar"));
        var state = flux.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var engine = (PistonEngineBlockEntity) level.getBlockEntity(pos);
        var rear = BlockCapabilities.energyStorage(engine, Direction.SOUTH);
        var control = engine.machineControl(null);
        var rf = GregTechTags.Energy.RF;
        int rate = Math.toIntExact(engine.operatingInput());
        helper.assertTrue(rear != null && rear.receiveEnergy(rate, true) == rate && engine.getEnergyStored(rf, null) == 0,
                "RF rear port simulation must not charge the engine");
        helper.assertTrue(rear.receiveEnergy(rate, false) == rate && engine.getEnergyStored(rf, null) == rate,
                "one RF charge enters the piston");
        var saved = NbtCompat.saveWithoutMetadata(engine, level.registryAccess());
        helper.assertTrue(saved.getLong("piston.inputEnergy") == rate && !saved.contains("gt.machine"),
                "flat piston keys remain the sole source of energy");
        engine.tick();
        helper.assertTrue(engine.getEnergyStored(rf, null) == 0 && control.running()
                        && engine.doEnergyExtraction(GregTechTags.Energy.KU, Direction.NORTH, 1, 1, true) == 0,
                "an unloaded shaft spends one stroke without allowing a second pull");
        level.setBlockAndUpdate(pos, state.setValue(DirectionalBlock.FACING, Direction.EAST));
        helper.assertTrue(!rear.canReceive() && rear.receiveEnergy(rate, false) == 0,
                "the old world face cannot charge a rotated piston");
        level.setBlockAndUpdate(pos, state);
        helper.assertTrue(rear.canReceive(), "the same face opens again after rotating back");
        NbtCompat.loadBlockEntity(engine, saved, level.registryAccess());
        helper.assertTrue(engine.getEnergyStored(rf, null) == rate && control.setMode(4) == 4,
                "full reload keeps installed controls and storage");
        engine.onChunkUnloaded();
        helper.assertTrue(!control.available() && rear.receiveEnergy(1, false) == 0,
                "suspension closes both cached views");
        engine.onLoad();
        helper.assertTrue(control.available() && control.mode() == 4 && rear.canReceive(), "reattach revives the same views");

        var electric = (EngineBlock) BuiltInRegistries.BLOCK.get(id("engine_electric_aluminium"));
        level.setBlockAndUpdate(pos, electric.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH));
        var replacement = (PistonEngineBlockEntity) level.getBlockEntity(pos);
        var eu = GregTechTags.Energy.EU;
        helper.assertTrue(!control.available() && rear.receiveEnergy(1, false) == 0
                        && replacement.doEnergyInjection(rf, Direction.SOUTH, 1, 1, true) == 0
                        && replacement.doEnergyInjection(eu, Direction.SOUTH, replacement.operatingInput(), 1, true) == 1,
                "same-host replacement does not inherit RF access");
        var legacy = new CompoundTag();
        legacy.putLong("kuEnergy", 7);
        NbtCompat.loadBlockEntity(replacement, legacy, level.registryAccess());
        var migrated = NbtCompat.saveWithoutMetadata(replacement, level.registryAccess());
        helper.assertTrue(migrated.getLong("kuEnergy") == 0 && migrated.getLong("piston.inputEnergy") == 7,
                "unconverted legacy KU migrates to input exactly once");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void boilerRestoresRatedTanksAndSendsOnlyTheGauge(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var block = BuiltInRegistries.BLOCK.get(id("steam_boiler_bronze"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var boiler = (BoilerTankBlockEntity) level.getBlockEntity(pos);
        var port = BlockCapabilities.fluidHandler(boiler, Direction.NORTH);
        var water = FluidAmount.of(Fluids.WATER, 1);
        var execute = GTFluidHandler.FluidAction.EXECUTE;
        helper.assertTrue(port != null && port.fill(water, execute) == 1 && boiler.insertHeat(80, true) == 80
                        && boiler.storedHeat() == 0 && boiler.insertHeat(80, false) == 80,
                "one water and 80 HU are committed exactly once");
        boiler.tick();
        helper.assertTrue(boiler.waterTank().isEmpty() && boiler.steamTank().getAmount() == 160 && boiler.storedHeat() == 0,
                "one boiling step spends the water and HU");
        var visual = NbtCompat.getUpdateTag(boiler, level.registryAccess());
        helper.assertTrue(visual.contains("gt.boiler_visual") && !visual.contains("gt.steam"),
                "the gauge update does not include inventory");
        var saved = NbtCompat.saveWithoutMetadata(boiler, level.registryAccess());
        saved.remove("gt.steam");
        var oldWater = new CompoundTag();
        oldWater.put("Fluid", NbtCompat.saveFluid(water, level.registryAccess()));
        oldWater.putLong("Amount", 4500);
        oldWater.putLong("Capacity", 10000);
        saved.put("gt.water", oldWater);
        NbtCompat.loadBlockEntity(boiler, saved, level.registryAccess());
        helper.assertTrue(boiler.steamTank().isEmpty() && boiler.waterTank().getAmount() == 4500
                        && boiler.waterTank().baseCapacity() == 4000 && port.fill(water, execute) == 0,
                "the installed tanks reset missing contents, preserve overfill and reject additional water");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void engineBuffersKeepRotationCapacityAndDieselCreditDistinct(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var ru = GregTechTags.Energy.RU;
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var block = BuiltInRegistries.BLOCK.get(id("engine_rotation_bronze"));
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var rotation = (KineticRotationEngineBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(rotation.doEnergyInjection(ru, Direction.EAST, -24, Long.MAX_VALUE, false) == 2
                        && rotation.storedRu() == 0
                        && rotation.doEnergyInjection(ru, Direction.EAST, -24, Long.MAX_VALUE, true) == 2
                        && rotation.getEnergyDemanded(ru, Direction.EAST, 24) == 0
                        && rotation.getEnergyDemanded(ru, Direction.EAST, 16) == 1,
                "64 RU capacity admits two whole 24 RU packets and retains room for 16 RU");
        var saved = NbtCompat.saveWithoutMetadata(rotation, lookup);
        helper.assertTrue(saved.getLong("rotationRuBuffer") == 48 && saved.getBoolean("rotationNegativeInput"),
                "rotation input keeps magnitude and polarity separate");
        saved.putLong("rotationRuBuffer", Long.MAX_VALUE);
        NbtCompat.loadBlockEntity(rotation, saved, lookup);
        helper.assertTrue(rotation.storedRu() == 64, "rotation input is physically bounded on reload");
        rotation.tick();
        helper.assertTrue(rotation.storedRu() == 0, "an idle rotation engine dissipates the full tick budget");

        var dieselPos = pos.east(2);
        var dieselBlock = BuiltInRegistries.BLOCK.get(id("engine_diesel_invar"));
        level.setBlockAndUpdate(dieselPos, dieselBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var diesel = (KineticDieselEngineBlockEntity) level.getBlockEntity(dieselPos);
        long rate = diesel.spec().outputRate();
        var credit = new CompoundTag();
        credit.putLong("kuEnergy", 3 * rate + 7);
        NbtCompat.loadBlockEntity(diesel, credit, lookup);
        diesel.tick();
        helper.assertTrue(diesel.getEnergyStored(ru, null) == 2 * rate + 7
                        && NbtCompat.saveWithoutMetadata(diesel, lookup).getLong("kuEnergy") == 2 * rate + 7,
                "diesel credit survives the refill target and spends one packet even without a load");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void engineCoverAdmissionAndRedstoneSwitchAlignWithOriginalGt6(GameTestHelper helper) {
        var level = helper.getLevel();
        ItemStack redstoneSwitch = new ItemStack(BuiltInRegistries.ITEM.get(id("redstone_machine_switch")));

        // Full-cube engines: diesel (MultiTileEntityMotorLiquid) and rotation (MultiTileEntityEngineRotation)
        // inherit GT6 allowCovers = true on all 6 faces and support MachineControl switches.
        var dieselPos = helper.absolutePos(new BlockPos(2, 2, 2));
        var dieselBlock = (EngineBlock) BuiltInRegistries.BLOCK.get(id("engine_diesel_invar"));
        level.setBlockAndUpdate(
                dieselPos, dieselBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var diesel = (KineticDieselEngineBlockEntity) level.getBlockEntity(dieselPos);

        var rotationPos = helper.absolutePos(new BlockPos(4, 2, 2));
        var rotationBlock = (EngineBlock) BuiltInRegistries.BLOCK.get(id("engine_rotation_bronze"));
        level.setBlockAndUpdate(
                rotationPos, rotationBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
        var rotation = (KineticRotationEngineBlockEntity) level.getBlockEntity(rotationPos);

        for (Direction side : Direction.values()) {
            helper.assertTrue(
                    CoverAdmission.allowCovers(diesel, side)
                            && CoverPlacement.canPlace(level, dieselPos, side, redstoneSwitch),
                    "diesel engine accepts redstone_machine_switch on face " + side);
            helper.assertTrue(
                    CoverAdmission.allowCovers(rotation, side)
                            && CoverPlacement.canPlace(level, rotationPos, side, redstoneSwitch),
                    "rotation engine accepts redstone_machine_switch on face " + side);
        }

        // Recessed piston engines (steam, electric, flux) stay restricted to the two facing-axis faces.
        String[] pistonIds = {"engine_steam_bronze", "engine_electric_aluminium", "engine_flux_invar"};
        for (int i = 0; i < pistonIds.length; i++) {
            var pos = helper.absolutePos(new BlockPos(2 + i * 2, 2, 5));
            var block = (EngineBlock) BuiltInRegistries.BLOCK.get(id(pistonIds[i]));
            level.setBlockAndUpdate(
                    pos, block.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
            var be = level.getBlockEntity(pos);
            for (Direction side : Direction.values()) {
                boolean onAxis = side.getAxis() == Direction.Axis.Z;
                helper.assertTrue(
                        CoverAdmission.allowCovers(be, side) == onAxis,
                        pistonIds[i] + " cover admission on " + side + " expected " + onAxis);
            }
        }

        // Attach redstone_machine_switch on a non-axis side face (WEST) of both diesel and rotation engines
        // and verify redstone gating controls stopped state and RU intake.
        var dieselHost = (PanelCoverHost) diesel;
        var rotationHost = (PanelCoverHost) rotation;
        helper.assertTrue(
                dieselHost.attachCover(Direction.WEST, redstoneSwitch.copy()),
                "attach redstone_machine_switch to diesel side");
        helper.assertTrue(
                rotationHost.attachCover(Direction.WEST, redstoneSwitch.copy()),
                "attach redstone_machine_switch to rotation side");

        dieselHost.panels().beforeTick();
        rotationHost.panels().beforeTick();
        helper.assertTrue(diesel.isStopped(), "unpowered side switch stops diesel engine");
        helper.assertTrue(
                rotation.isStopped()
                        && !rotation.isEnergyAcceptingFrom(GregTechTags.Energy.RU, Direction.EAST, false)
                        && rotation.isEnergyAcceptingFrom(GregTechTags.Energy.RU, Direction.EAST, true)
                        && rotation.doInject(GregTechTags.Energy.RU, Direction.EAST, 32, 1, true) == 0,
                "unpowered side switch stops rotation engine RU intake while keeping theoretical connection");

        level.setBlockAndUpdate(dieselPos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(rotationPos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        dieselHost.panels().beforeTick();
        rotationHost.panels().beforeTick();
        helper.assertTrue(!diesel.isStopped(), "powered side switch re-enables diesel engine");
        helper.assertTrue(
                !rotation.isStopped()
                        && rotation.isEnergyAcceptingFrom(GregTechTags.Energy.RU, Direction.EAST, false)
                        && rotation.doInject(GregTechTags.Energy.RU, Direction.EAST, 32, 1, true) == 1,
                "powered side switch re-enables rotation engine RU intake");

        helper.succeed();
    }

    private static MaterialAnvilBlockEntity placeAnvil(GameTestHelper helper, BlockPos pos, Direction facing) {
        var steel = GTMaterialRegistry.get("Steel");
        var block = GTManualStations.ANVILS.stream()
                .map(entry -> entry.get())
                .filter(anvil -> anvil.material() == steel)
                .findFirst()
                .orElseThrow();
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState().setValue(MaterialAnvilBlock.FACING, facing));
        return (MaterialAnvilBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static Player mockPlayer(GameTestHelper helper) {
        return TestGameCompat.mockPlayer(helper);
    }

    private static void useBlock(GameTestHelper helper, Player player, BlockHitResult hit, ItemStack stack) {
        var level = helper.getLevel();
        var state = level.getBlockState(hit.getBlockPos());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        boolean used = TestGameCompat.useItemOn(state, stack, level, player, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(used, "block handled tool click " + hit);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("gt6ce", path);
    }
}
