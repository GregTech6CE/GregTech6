package gregtech.gametest;

import gregtech.api.material.GTValues;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.block.machine.MoldItemData;
import gregtech.content.blockentity.machine.MoldBasinBlockEntity;
import gregtech.content.blockentity.machine.MoldBlockEntity;
import gregtech.content.blockentity.machine.SmelteryBlockEntityHelper;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.crucible.CrucibleMaterialStack;
import gregtech.engine.machine.crucible.MoldShapes;
import gregtech.engine.machine.crucible.ThermalStep;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.bridge.stack.NbtCompat;
import gregtech.testcompat.TestGameCompat;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Multi-cavity mold carving, synchronous casting, out-of-order slot extraction, and basin stacking (#355). */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MoldMultiCavityTests {
    private static final String BATCH = "mold_multi_cavity";

    // Three 2x1 bolts separated by solid walls (top two touch diagonally at a corner).
    private static final int[][] THREE_BOLTS_CELLS = {
        {0, 0}, {1, 0}, {2, 1}, {3, 1}, {0, 3}, {1, 3}
    };

    // Raw pickaxe head (rows 0..1) + bolt (row 3), separated by empty row 2.
    private static final int[][] PICKAXE_AND_BOLT_CELLS = {
        {1, 0}, {2, 0}, {3, 0}, {0, 1}, {4, 1}, {1, 3}, {2, 3}
    };

    // Ingot (cols 0..2) + stick (col 4), separated by empty col 3.
    private static final int[][] INGOT_AND_STICK_CELLS = {
        {0, 0}, {0, 1}, {0, 2}, {0, 3}, {0, 4},
        {1, 0}, {1, 1}, {1, 2}, {1, 3}, {1, 4},
        {2, 0}, {2, 1}, {2, 2}, {2, 3}, {2, 4},
        {4, 0}, {4, 1}, {4, 2}, {4, 3}, {4, 4}
    };

    // Stick (col 0, rows 0..4) + isolated 1x1 cell (col 2, row 2), separated by empty col 1.
    private static final int[][] STICK_AND_NUGGET_CELLS = {
        {0, 0}, {0, 1}, {0, 2}, {0, 3}, {0, 4}, {2, 2}
    };

    private MoldMultiCavityTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void rubberYieldIsSettledBeforeTheFirstHotPour(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, block("smelting_crucible_ceramic").defaultBlockState());
        level.setBlockAndUpdate(pos.east(), block("mold_ceramic").defaultBlockState());
        var crucible = (SmeltingCrucibleBlockEntity) level.getBlockEntity(pos);
        var mold = (MoldBlockEntity) level.getBlockEntity(pos.east());
        helper.assertTrue(mold.setDungeonShape(MoldShapes.SHAPE_MASK), "plate mold");
        var rubber = GTMaterialRegistry.get("Rubber");
        helper.assertTrue(crucible.addMaterialStacks(List.of(CrucibleMaterialStack.of(rubber, 3 * GTValues.U)), 289),
                "cold rubber charge");
        long cost = ThermalStep.requiredEnergy(
                crucible.spec().smeltingThermalMassKg() + CrucibleMaterialStack.weight(crucible.getContentView()));
        crucible.insertHeat((rubber.getMeltingPoint() - crucible.getTemperature()) * cost, false);
        SmeltingCrucibleBlockEntity.serverTick(level, pos, crucible.getBlockState(), crucible);
        helper.assertTrue(crucible.fillMoldAtSide(mold, Direction.EAST.ordinal(), Direction.WEST.ordinal()),
                "first pour at melting point");
        helper.assertTrue(crucible.getCrucibleContentAmount() == GTValues.U, "one plate left after an immediate pour");
        SmeltingCrucibleBlockEntity.serverTick(level, pos, crucible.getBlockState(), crucible);
        helper.assertTrue(crucible.getCrucibleContentAmount() == GTValues.U, "next tick must not melt the charge twice");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void hotCrucibleCastsTwoPlatesFromThreeRubberDusts(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, block("smelting_crucible_ceramic").defaultBlockState());
        level.setBlockAndUpdate(pos.east(), block("mold_ceramic").defaultBlockState());
        var crucible = (SmeltingCrucibleBlockEntity) level.getBlockEntity(pos);
        var mold = (MoldBlockEntity) level.getBlockEntity(pos.east());
        setCrucibleTemperature(crucible, level, 620);
        helper.assertTrue(mold.setDungeonShape(MoldShapes.SHAPE_MASK), "plate mold");
        var rubber = GTMaterialRegistry.get("Rubber");
        var dusts = GTItems.getStack(MaterialPrefix.dust, rubber, 3);
        var drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, dusts);
        helper.assertTrue(level.addFreshEntity(drop), "rubber feed");
        for (int i = 1; i <= 3; i++) {
            SmeltingCrucibleBlockEntity.serverTick(level, pos, crucible.getBlockState(), crucible);
            helper.assertTrue(crucible.getCrucibleContentAmount() == i * 2L * GTValues.U3,
                    "only the incoming rubber dust should lose a third");
        }
        for (int i = 0; i < 2; i++) {
            helper.assertTrue(crucible.fillMoldAtSide(mold, Direction.EAST.ordinal(), Direction.WEST.ordinal()),
                    "enough molten rubber for plate " + (i + 1));
            coolMoldTo(mold, 200);
            MoldBlockEntity.serverTick(level, pos.east(), mold.getBlockState(), mold);
            helper.assertTrue(ItemStack.matches(mold.extractAutomaticOutput(1, false),
                    GTItems.getStack(MaterialPrefix.plate, rubber)), "rubber plate");
        }
        helper.assertTrue(crucible.getCrucibleContentAmount() == 0, "two full charges consumed");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void threeBoltMoldPoursSynchronouslyAndDeliversAllBolts(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos cruciblePos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos moldPos = cruciblePos.east();

        level.setBlockAndUpdate(cruciblePos, block("smelting_crucible_ceramic").defaultBlockState());
        level.setBlockAndUpdate(moldPos, block("mold_ceramic").defaultBlockState());
        var crucible = (SmeltingCrucibleBlockEntity) level.getBlockEntity(cruciblePos);
        var mold = (MoldBlockEntity) level.getBlockEntity(moldPos);
        helper.assertTrue(crucible != null && mold != null, "crucible or mold fixture missing");

        var player = mockPlayer(helper);
        carveCells(helper, mold, player, THREE_BOLTS_CELLS);

        MoldShapes.CastingPlan plan = mold.getCastingPlan();
        long expectedUnits = 3L * MaterialPrefix.bolt.getMaterialWeight();
        helper.assertTrue(
                !plan.nuggetFallback()
                        && plan.outputs().size() == 1
                        && plan.outputs().get(0).recipe().itemPrefix() == MaterialPrefix.bolt
                        && plan.outputs().get(0).count() == 3
                        && mold.getMoldRequiredMaterialUnits() == expectedUnits,
                "three-bolt carving must resolve to 3x bolt requiring 3 * U/8 units");

        var iron = GTMaterialRegistry.get("Iron");
        setCrucibleTemperature(crucible, level, 2000L);
        helper.assertTrue(
                crucible.addMaterialStacks(List.of(CrucibleMaterialStack.of(iron, 2L * GTValues.U)), 2000L),
                "adding molten Iron to crucible failed");
        helper.assertTrue(
                crucible.fillMoldAtSide(mold, Direction.EAST.ordinal(), Direction.WEST.ordinal()),
                "crucible did not pour into three-bolt mold");
        helper.assertTrue(
                mold.getMoldContentMaterial() == iron
                        && mold.getMoldContentAmount() == expectedUnits
                        && crucible.getCrucibleContentAmount() == 2L * GTValues.U - expectedUnits,
                "pour must synchronously consume exactly 3 bolts worth of Iron");

        coolMoldTo(mold, 300L);
        MoldBlockEntity.serverTick(level, moldPos, level.getBlockState(moldPos), mold);
        helper.assertTrue(mold.isContentSolidified(), "three-bolt casting did not solidify");

        helper.assertTrue(mold.tryPickupWithPincers(player, true), "pincers pickup failed");
        Item expectedBolt = GTItems.getStack(MaterialPrefix.bolt, iron).getItem();
        helper.assertTrue(
                countInInventory(player, expectedBolt) == 3
                        && mold.getMoldContentMaterial() == null
                        && mold.getMoldContentAmount() == 0
                        && !mold.hasSolidOutput(),
                "pickup must deliver 3 iron bolts and clear the mold");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void mixedCavityMoldValidatesMaterialSupportsOutOfOrderExtractionAndGuardsBusyState(
            GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos moldPos = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(moldPos, block("mold_ceramic").defaultBlockState());
        var mold = (MoldBlockEntity) level.getBlockEntity(moldPos);
        helper.assertTrue(mold != null, "mold fixture missing");

        var player = mockPlayer(helper);
        carveCells(helper, mold, player, PICKAXE_AND_BOLT_CELLS);

        long pickaxeUnits = MaterialPrefix.toolHeadRawPickaxe.getMaterialWeight();
        long boltUnits = MaterialPrefix.bolt.getMaterialWeight();
        long totalUnits = pickaxeUnits + boltUnits;
        helper.assertTrue(
                mold.getMoldRequiredMaterialUnits() == totalUnits,
                "pickaxe + bolt required units must sum both cavities");

        var tin = GTMaterialRegistry.get("Tin");
        var iron = GTMaterialRegistry.get("Iron");
        // Tin has bolt but no raw pickaxe head: all-or-nothing validation must reject the pour.
        helper.assertTrue(
                mold.fillMold(tin, 4L * GTValues.U, 700L, Direction.UP.ordinal()) == 0
                        && mold.getMoldContentMaterial() == null,
                "material missing any cavity output must be rejected completely");
        // Insufficient Iron (< totalUnits) must also be rejected without partial fill.
        helper.assertTrue(
                mold.fillMold(iron, totalUnits - 1L, 2000L, Direction.UP.ordinal()) == 0
                        && mold.getMoldContentMaterial() == null,
                "insufficient molten Iron must be rejected");
        // Full Iron charge succeeds synchronously.
        helper.assertTrue(
                mold.fillMold(iron, 4L * GTValues.U, 2000L, Direction.UP.ordinal()) == totalUnits,
                "sufficient molten Iron must fill both cavities synchronously");

        long safeTemp = Math.min(200L, SmelteryBlockEntityHelper.environmentTemperature(level, moldPos));
        coolMoldTo(mold, safeTemp);
        MoldBlockEntity.serverTick(level, moldPos, level.getBlockState(moldPos), mold);

        GTItemHandler handler = BlockCapabilities.itemHandler(mold, Direction.DOWN);
        Item expectedPickaxe = GTItems.getStack(MaterialPrefix.toolHeadRawPickaxe, iron).getItem();
        Item expectedBolt = GTItems.getStack(MaterialPrefix.bolt, iron).getItem();
        helper.assertTrue(
                handler.getSlots() == MoldBlockEntity.MAX_OUTPUT_SLOTS,
                "mold automation must expose fixed 6 output slots");
        helper.assertTrue(
                handler.getStackInSlot(0).is(expectedPickaxe)
                        && handler.getStackInSlot(0).getCount() == 1
                        && handler.getStackInSlot(1).is(expectedBolt)
                        && handler.getStackInSlot(1).getCount() == 1
                        && handler.getStackInSlot(2).isEmpty(),
                "automation slots must expose pickaxe in slot 0 and bolt in slot 1");

        // Simulated extraction of slot 1 must not mutate mold state.
        ItemStack simBolt = handler.extractItem(1, 1, true);
        helper.assertTrue(
                simBolt.is(expectedBolt)
                        && simBolt.getCount() == 1
                        && !mold.hasSolidOutput()
                        && mold.getMoldContentMaterial() == iron,
                "simulated out-of-order extraction must not mutate state");

        // Real out-of-order extraction of slot 1 leaves slot 0 intact and blocks re-pour and chiseling.
        ItemStack extractedBolt = handler.extractItem(1, 1, false);
        helper.assertTrue(
                extractedBolt.is(expectedBolt)
                        && extractedBolt.getCount() == 1
                        && mold.hasSolidOutput()
                        && handler.getStackInSlot(0).is(expectedPickaxe)
                        && handler.getStackInSlot(1).isEmpty(),
                "out-of-order extraction of slot 1 must retain slot 0");
        helper.assertTrue(
                mold.fillMold(iron, 4L * GTValues.U, 2000L, Direction.UP.ordinal()) == 0,
                "mold must refuse re-pour while partial solid outputs remain");
        helper.assertFalse(
                carveCell(mold, player, 0, 4),
                "mold must refuse chiseling while partial solid outputs remain");

        // Extracting remaining slot 0 empties the mold and re-enables pouring.
        ItemStack extractedPickaxe = handler.extractItem(0, 1, false);
        helper.assertTrue(
                extractedPickaxe.is(expectedPickaxe)
                        && extractedPickaxe.getCount() == 1
                        && !mold.hasSolidOutput()
                        && handler.getStackInSlot(0).isEmpty(),
                "extracting final slot must clear all solid outputs");
        helper.assertTrue(
                mold.fillMold(iron, 4L * GTValues.U, 2000L, Direction.UP.ordinal()) == totalUnits,
                "emptied mold must accept a fresh multi-cavity pour");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void multiCavityDropsKeepShapeDropAllOutputsAndLoadLegacySolidOutputNbt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos moldPos = helper.absolutePos(new BlockPos(2, 1, 2));
        Block moldBlock = block("mold_ceramic");
        level.setBlockAndUpdate(moldPos, moldBlock.defaultBlockState());
        var mold = (MoldBlockEntity) level.getBlockEntity(moldPos);
        helper.assertTrue(mold != null, "mold fixture missing");

        var player = mockPlayer(helper);
        carveCells(helper, mold, player, INGOT_AND_STICK_CELLS);
        int multiShape = mold.getMoldShape();
        long expectedUnits = GTValues.U + GTValues.U2;
        helper.assertTrue(
                mold.getMoldRequiredMaterialUnits() == expectedUnits,
                "ingot + stick mold must require 1.5U");

        var iron = GTMaterialRegistry.get("Iron");
        helper.assertTrue(
                mold.fillMold(iron, 2L * GTValues.U, 2000L, Direction.UP.ordinal()) == expectedUnits,
                "ingot + stick mold should accept molten Iron");
        coolMoldTo(mold, 300L);
        MoldBlockEntity.serverTick(level, moldPos, level.getBlockState(moldPos), mold);
        helper.assertTrue(mold.isContentSolidified(), "ingot + stick casting did not solidify");

        // Block drop preserves full 25-bit multi-cavity mask.
        List<ItemStack> blockDrops = Block.getDrops(level.getBlockState(moldPos), level, moldPos, mold);
        helper.assertTrue(
                blockDrops.size() == 1 && MoldItemData.shape(blockDrops.get(0)) == multiShape,
                "breaking multi-cavity mold must keep its full 25-bit shape");

        // dropContent drops both solidified ingot and stick.
        clearItemsNear(level, moldPos);
        mold.dropContents();
        Item expectedIngot = GTItems.getStack(MaterialPrefix.ingot, iron).getItem();
        Item expectedStick = GTItems.getStack(MaterialPrefix.stick, iron).getItem();
        List<ItemEntity> contentDrops = itemsNear(level, moldPos);
        boolean hasIngot = contentDrops.stream().anyMatch(e -> e.getItem().is(expectedIngot) && e.getItem().getCount() == 1);
        boolean hasStick = contentDrops.stream().anyMatch(e -> e.getItem().is(expectedStick) && e.getItem().getCount() == 1);
        helper.assertTrue(
                contentDrops.size() == 2 && hasIngot && hasStick,
                "solidified ingot + stick mold must drop both outputs on break");
        clearItemsNear(level, moldPos);

        // Legacy single-stack NBT ("gt.mold.solid_output") loads into slot 0 and re-saves under new format.
        var lookup = level.registryAccess();
        ItemStack legacyBolts = GTItems.getStack(MaterialPrefix.bolt, iron, 2);
        CompoundTag legacyTag = NbtCompat.saveWithoutMetadata(mold, lookup);
        legacyTag.remove("gt.mold.solid_outputs");
        legacyTag.put("gt.mold.solid_output", NbtCompat.saveItem(legacyBolts, lookup));
        NbtCompat.loadBlockEntity(mold, legacyTag, lookup);
        helper.assertTrue(
                mold.hasSolidOutput()
                        && mold.getSolidOutputs().size() == 1
                        && mold.getSolidOutputs().get(0).is(legacyBolts.getItem())
                        && mold.getSolidOutputs().get(0).getCount() == 2,
                "legacy gt.mold.solid_output NBT must load into solidOutputs");

        CompoundTag roundtripTag = NbtCompat.saveWithoutMetadata(mold, lookup);
        helper.assertTrue(roundtripTag.contains("gt.mold.solid_outputs"), "saved mold must emit gt.mold.solid_outputs");
        var freshPos = helper.absolutePos(new BlockPos(3, 1, 2));
        level.setBlockAndUpdate(freshPos, moldBlock.defaultBlockState());
        var reloaded = (MoldBlockEntity) level.getBlockEntity(freshPos);
        NbtCompat.loadBlockEntity(reloaded, roundtripTag, lookup);
        helper.assertTrue(
                reloaded != null
                        && reloaded.getMoldShape() == multiShape
                        && reloaded.hasSolidOutput()
                        && reloaded.getSolidOutputs().size() == 1
                        && reloaded.getSolidOutputs().get(0).is(legacyBolts.getItem())
                        && reloaded.getSolidOutputs().get(0).getCount() == 2,
                "roundtrip NBT must preserve multi-cavity shape and solidOutputs");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void multiCavityMoldOnBasinConsumesTotalUnitsAndOutputsAllCavities(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos basinPos = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos moldPos = basinPos.above();

        level.setBlockAndUpdate(basinPos, block("mold_basin_ceramic").defaultBlockState());
        level.setBlockAndUpdate(moldPos, block("mold_ceramic").defaultBlockState());
        var basin = (MoldBasinBlockEntity) level.getBlockEntity(basinPos);
        var mold = (MoldBlockEntity) level.getBlockEntity(moldPos);
        helper.assertTrue(basin != null && mold != null, "basin or mold fixture missing");

        var player = mockPlayer(helper);
        carveCells(helper, mold, player, THREE_BOLTS_CELLS);
        long batchUnits = 3L * MaterialPrefix.bolt.getMaterialWeight();
        var iron = GTMaterialRegistry.get("Iron");

        // Pouring through the mold above redirects 9U into the basin below.
        helper.assertTrue(
                mold.fillMold(iron, 9L * GTValues.U, 2000L, Direction.UP.ordinal()) == 9L * GTValues.U
                        && basin.getMoldContentAmount() == 9L * GTValues.U,
                "mold-on-basin pour must fill the basin below with 9U");

        // Cooling the basin lets the mold above solidify one 3-bolt batch from the basin.
        setTemperatureViaNbt(basin, level, 300L);
        MoldBlockEntity.serverTick(level, moldPos, level.getBlockState(moldPos), mold);
        helper.assertTrue(
                mold.isContentSolidified()
                        && mold.getMoldContentAmount() == batchUnits
                        && basin.getMoldContentAmount() == 9L * GTValues.U - batchUnits,
                "mold above cooled basin must consume one 3-bolt batch");

        // First pickup collects the solidified batch from the mold.
        Item expectedBolt = GTItems.getStack(MaterialPrefix.bolt, iron).getItem();
        helper.assertTrue(mold.tryPickupWithPincers(player, true), "first pickup from mold failed");
        helper.assertTrue(countInInventory(player, expectedBolt) == 3, "first pickup must deliver 3 iron bolts");

        // Second immediate pickup draws another 3-bolt batch directly from the cooled basin below.
        helper.assertTrue(mold.tryPickupWithPincers(player, true), "second direct pickup from basin failed");
        helper.assertTrue(
                countInInventory(player, expectedBolt) == 6
                        && basin.getMoldContentAmount() == 9L * GTValues.U - 2L * batchUnits,
                "second pickup must draw another 3 bolts and deduct exact total units from basin");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void stickAndIsolatedCellCastAsStickAndNugget(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos cruciblePos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos moldPos = cruciblePos.east();

        level.setBlockAndUpdate(cruciblePos, block("smelting_crucible_ceramic").defaultBlockState());
        level.setBlockAndUpdate(moldPos, block("mold_ceramic").defaultBlockState());
        var crucible = (SmeltingCrucibleBlockEntity) level.getBlockEntity(cruciblePos);
        var mold = (MoldBlockEntity) level.getBlockEntity(moldPos);
        helper.assertTrue(crucible != null && mold != null, "crucible or mold fixture missing");

        var player = mockPlayer(helper);
        carveCells(helper, mold, player, STICK_AND_NUGGET_CELLS);

        MoldShapes.CastingPlan plan = mold.getCastingPlan();
        long expectedUnits = GTValues.U2 + GTValues.U9;
        helper.assertTrue(
                !plan.nuggetFallback()
                        && plan.outputs().size() == 2
                        && plan.outputs().get(0).recipe().itemPrefix() == MaterialPrefix.stick
                        && plan.outputs().get(0).count() == 1
                        && plan.outputs().get(1).recipe().itemPrefix() == MaterialPrefix.nugget
                        && plan.outputs().get(1).count() == 1
                        && mold.getMoldRequiredMaterialUnits() == expectedUnits,
                "stick + isolated 1x1 cell must resolve to 1x stick + 1x nugget requiring U/2 + U9 units");

        var iron = GTMaterialRegistry.get("Iron");
        setCrucibleTemperature(crucible, level, 2000L);
        helper.assertTrue(
                crucible.addMaterialStacks(List.of(CrucibleMaterialStack.of(iron, 2L * GTValues.U)), 2000L),
                "adding molten Iron to crucible failed");
        helper.assertTrue(
                crucible.fillMoldAtSide(mold, Direction.EAST.ordinal(), Direction.WEST.ordinal()),
                "crucible did not pour into stick + nugget mold");
        helper.assertTrue(
                mold.getMoldContentMaterial() == iron
                        && mold.getMoldContentAmount() == expectedUnits
                        && crucible.getCrucibleContentAmount() == 2L * GTValues.U - expectedUnits,
                "pour must synchronously consume exactly U/2 + U9 units of Iron");

        long safeTemp = Math.min(200L, SmelteryBlockEntityHelper.environmentTemperature(level, moldPos));
        coolMoldTo(mold, safeTemp);
        MoldBlockEntity.serverTick(level, moldPos, level.getBlockState(moldPos), mold);
        helper.assertTrue(mold.isContentSolidified(), "stick + nugget casting did not solidify");

        Item expectedStick = GTItems.getStack(MaterialPrefix.stick, iron).getItem();
        Item expectedNugget = GTItems.getStack(MaterialPrefix.nugget, iron).getItem();
        GTItemHandler handler = BlockCapabilities.itemHandler(mold, Direction.DOWN);
        helper.assertTrue(
                handler.getStackInSlot(0).is(expectedStick)
                        && handler.getStackInSlot(0).getCount() == 1
                        && handler.getStackInSlot(1).is(expectedNugget)
                        && handler.getStackInSlot(1).getCount() == 1
                        && handler.getStackInSlot(2).isEmpty(),
                "automation slots must expose 1x iron stick in slot 0 and 1x iron nugget in slot 1");

        helper.assertTrue(mold.tryPickupWithPincers(player, true), "pickup of stick + nugget failed");
        helper.assertTrue(
                countInInventory(player, expectedStick) == 1
                        && countInInventory(player, expectedNugget) == 1
                        && mold.getMoldContentMaterial() == null
                        && !mold.hasSolidOutput(),
                "pickup must deliver both 1 iron stick and 1 iron nugget and clear the mold");

        // Bridging the gap orthogonally merges both cavities into one unrecognized 7-cell nugget fallback.
        helper.assertTrue(carveCell(mold, player, 1, 2), "bridging cell (1,2) failed");
        MoldShapes.CastingPlan merged = mold.getCastingPlan();
        helper.assertTrue(
                merged.nuggetFallback()
                        && merged.outputs().size() == 1
                        && merged.outputs().get(0).recipe().itemPrefix() == MaterialPrefix.nugget
                        && merged.outputs().get(0).count() == 7
                        && mold.getMoldRequiredMaterialUnits() == 7L * GTValues.U9,
                "orthogonally bridging stick and cell must fall back to 7x nugget");

        helper.succeed();
    }

    private static void carveCells(GameTestHelper helper, MoldBlockEntity mold, Player player, int[][] cells) {
        for (int[] cell : cells) {
            helper.assertTrue(
                    carveCell(mold, player, cell[0], cell[1]),
                    "carving cell (" + cell[0] + "," + cell[1] + ") failed");
        }
    }

    private static boolean carveCell(MoldBlockEntity mold, Player player, int col, int row) {
        double hitX = (2.0 + (col + 0.5) * (12.0 / 5.0)) / 16.0;
        double hitZ = (2.0 + (row + 0.5) * (12.0 / 5.0)) / 16.0;
        return mold.trySelectShape(player, InteractionHand.MAIN_HAND, hitX, hitZ);
    }

    private static void coolMoldTo(MoldBlockEntity mold, long targetTempK) {
        long delta = mold.getTemperature() - targetTempK;
        if (delta > 0) {
            mold.doInject(GregTechTags.Energy.CU, Direction.DOWN, delta, 1, true);
        }
    }

    private static int countInInventory(Player player, Item item) {
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    private static Block block(String path) {
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        if (block == Blocks.AIR) throw new IllegalStateException("missing block gt6ce:" + path);
        return block;
    }

    private static void setCrucibleTemperature(SmeltingCrucibleBlockEntity crucible, ServerLevel level, long tempK) {
        var lookup = level.registryAccess();
        CompoundTag tag = NbtCompat.saveWithoutMetadata(crucible, lookup);
        tag.putLong("gt.temperature", tempK);
        tag.putLong("gt.temperature.old", tempK);
        NbtCompat.loadBlockEntity(crucible, tag, lookup);
    }

    private static void setTemperatureViaNbt(BlockEntity entity, ServerLevel level, long tempK) {
        var lookup = level.registryAccess();
        CompoundTag tag = NbtCompat.saveWithoutMetadata(entity, lookup);
        tag.putLong("gt.temperature", tempK);
        NbtCompat.loadBlockEntity(entity, tag, lookup);
    }

    private static List<ItemEntity> itemsNear(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.25));
    }

    private static void clearItemsNear(ServerLevel level, BlockPos pos) {
        for (ItemEntity entity : itemsNear(level, pos)) entity.discard();
    }

    private static Player mockPlayer(GameTestHelper helper) {
        return TestGameCompat.mockPlayer(helper);
    }
}
