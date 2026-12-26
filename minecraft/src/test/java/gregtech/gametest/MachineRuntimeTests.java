package gregtech.gametest;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.Machines;
import gregtech.api.platform.machine.PortKey;
import java.util.ArrayList;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Exercise the installed SDK service against a real position without registering a new machine. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineRuntimeTests {
    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void replacingTheHostDuringAStepClosesItsPorts(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var batches = new ArrayList<Set<Change>>();
        var runtime = Machines.open(level.getBlockEntity(pos), new MachineEffects() {
            @Override public void flushChanges(Set<Change> changes) {
                batches.add(changes);
            }

            @Override public void invalidatePorts() {}
        });
        var key = new PortKey<>("demo:ready", BooleanSupplier.class);
        runtime.parts().expose(key, side -> side == Direction.UP ? runtime.context()::canMutate : null);
        runtime.seal();
        runtime.attach();
        BooleanSupplier ready = runtime.port(key, Direction.UP);
        helper.assertTrue(ready != null && ready.getAsBoolean(), "The placed host never became writable");
        runtime.serverTick(level, server -> {
            runtime.context().changed(Change.INVENTORY);
            server.setBlockAndUpdate(pos, Blocks.FURNACE.defaultBlockState());
        });
        helper.assertTrue(level.getBlockEntity(pos) != runtime.context().owner(), "The server step did not replace the host");
        helper.assertTrue(!ready.getAsBoolean() && runtime.port(key, Direction.UP) == null, "Stale port still active");
        helper.assertTrue(batches.isEmpty(), "Old host notified the replacement");
        runtime.detach(DetachReason.REMOVE);
        helper.succeed();
    }
}
