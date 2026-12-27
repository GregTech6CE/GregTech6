package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.multiblock.VonDaGraaggSpawnInhibitor;
import gregtech.content.registry.GTMultiblocks;
import gregtech.engine.multiblock.tracking.StructurePlan;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.multiblock.tracking.WorldStructureClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ControllerLifecycleTests {
    @GameTest(template = "test_empty", batch = "controller_lifecycle", timeoutTicks = 100)
    public static void lightningRodsShareStrikesOnlyWhileLoaded(GameTestHelper helper) {
        var first = (LightningRodControllerBlockEntity) build(helper, 17998, 1);
        var second = (LightningRodControllerBlockEntity) build(helper, 17998, 4);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(first.isStructureOk() && second.isStructureOk(),
                        "Both lightning rods must form"))
                .thenExecute(() -> {
                    helper.assertTrue(first.strikeCandidates() == 2, "Both rods compete for a strike");
                    second.onChunkUnloaded();
                    helper.assertTrue(!second.isStructureOk() && first.strikeCandidates() == 1,
                            "A suspended rod must not compete, even when its controller is still present");
                    second.setRemoved();
                    second.clearRemoved();
                    StructureTracking.invalidate(second);
                    helper.assertTrue(!second.isStructureOk() && StructureTracking.tracker(second) == null,
                            "Clearing native removal must not let a query recreate a suspended tracker");
                    second.onLoad();
                    second.onLoad();
                })
                .thenWaitUntil(() -> helper.assertTrue(second.isStructureOk(), "The same controller must reform"))
                .thenExecute(() -> {
                    helper.assertTrue(first.strikeCandidates() == 2, "The reloaded rod competes exactly once");
                    helper.getLevel().removeBlock(second.getBlockPos(), false);
                    helper.assertTrue(first.strikeCandidates() == 1, "A removed rod no longer competes");
                    helper.getLevel().removeBlock(first.getBlockPos(), false);
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle", timeoutTicks = 100)
    public static void spawnFieldNeedsAPoweredTickAfterReload(GameTestHelper helper) {
        var machine = (VonDaGraaggControllerBlockEntity) build(helper, 17996, 2);
        var pos = machine.getBlockPos();
        var level = helper.getLevel();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "Spawn inhibitor must form"))
                .thenExecute(() -> {
                    powerField(helper, machine);
                    machine.onChunkUnloaded();
                    helper.assertTrue(!machine.isStructureOk() && !inhibits(helper, pos),
                            "Suspending the controller immediately unregisters the field");
                    machine.onLoad();
                    helper.assertTrue(machine.currentRange() > 0 && !inhibits(helper, pos),
                            "The saved display range does not enable an unvalidated field");
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "The same tower must reform"))
                .thenExecute(() -> {
                    helper.assertTrue(pos.equals(WorldStructureClaims.owner(level, pos.east())),
                            "The resumed controller owns its shell");
                    powerField(helper, machine);
                    var state = machine.getBlockState();
                    var saved = NbtCompat.saveWithoutMetadata(machine, level.registryAccess());
                    level.removeBlock(pos, false);
                    helper.assertTrue(WorldStructureClaims.owner(level, pos.east()) == null,
                            "Removing the resumed controller releases its shell");
                    level.setBlockAndUpdate(pos, state);
                    var replacement = (VonDaGraaggControllerBlockEntity) level.getBlockEntity(pos);
                    NbtCompat.loadBlockEntity(replacement, saved, level.registryAccess());
                    helper.assertTrue(replacement.currentRange() > 0 && !inhibits(helper, pos),
                            "A replacement must not inherit the old field registration");
                    level.removeBlock(pos, false);
                })
                .thenSucceed();
    }

    private static void powerField(GameTestHelper helper, VonDaGraaggControllerBlockEntity machine) {
        helper.assertTrue(machine.doEnergyInjection(EnergyType.EU, Direction.DOWN, 256, 1, true) == 1,
                "The controller accepts one packet from below");
        machine.tick();
        helper.assertTrue(inhibits(helper, machine.getBlockPos()), "A powered tick registers the spawn field");
    }

    private static boolean inhibits(GameTestHelper helper, BlockPos pos) {
        return VonDaGraaggSpawnInhibitor.inhibitsSpawn(helper.getLevel(), pos.getX(), pos.getY(), pos.getZ());
    }

    private static TrackedMultiblock build(GameTestHelper helper, int id, int x) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(x, 1, 2));
        level.setBlockAndUpdate(pos, GTMultiblocks.findPart(id).get().defaultBlockState());
        var machine = (TrackedMultiblock) level.getBlockEntity(pos);
        for (var cell : StructurePlan.preview(StructurePlan.compile(machine))) {
            level.setBlockAndUpdate(pos.offset(cell.offset()), cell.specification().block().defaultBlockState());
        }
        return machine;
    }
}
