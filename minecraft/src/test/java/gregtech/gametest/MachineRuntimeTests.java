package gregtech.gametest;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.MachineMigration;
import gregtech.api.platform.machine.MachineRuntime;
import gregtech.api.platform.machine.MachineStates;
import gregtech.api.platform.machine.Machines;
import gregtech.api.platform.machine.PartKey;
import gregtech.api.platform.machine.PlainFluidPort;
import gregtech.api.platform.machine.PlainFluidTank;
import gregtech.api.platform.machine.PortKey;
import gregtech.api.platform.machine.StateReader;
import gregtech.api.platform.machine.StateWriter;
import gregtech.api.platform.machine.StoredPart;
import gregtech.api.platform.machine.TransferMode;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.ComponentCoverFallback;
import gregtech.content.cover.CoverAdmission;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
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
    public static void liveEngineReloadRebindsTheNativeFace(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = Mc.block(Mc.gregtechId("engine_steam_bronze")).defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var engine = level.getBlockEntity(pos);
        var input = BlockCapabilities.fluidHandler(engine, Direction.SOUTH);
        helper.assertTrue(input != null && input.getTanks() == 1, "Rear steam input missing");
        var saved = NbtCompat.saveWithoutMetadata(engine, level.registryAccess());
        saved.putInt("fc_fluidOut", saved.getInt("fc_fluidIn"));
        saved.putInt("fc_fluidIn", 0);
        NbtCompat.loadBlockEntity(engine, saved, level.registryAccess());
        helper.assertTrue(input.getTanks() == 0, "A retained input must not switch to the water tank");
        var output = BlockCapabilities.fluidHandler(engine, Direction.SOUTH);
        helper.assertTrue(output != null && output.getTanks() == 1, "A fresh query must see the water outlet");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void craftingTableHostsRespectCoverAdmission(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        for (String id : List.of("advanced_crafting_table", "charging_crafting_table")) {
            level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId(id)).defaultBlockState());
            var table = level.getBlockEntity(pos);
            helper.assertTrue(ComponentCoverFallback.eligible(table) && ComponentCoverFallback.uses(table)
                            && CoverAdmission.allowCovers(table, Direction.DOWN) && !CoverAdmission.allowCovers(table, Direction.UP),
                    "Wrong cover ownership or vertical faces: " + id);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void retainedDrumPortFollowsFaceUnloadAndReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = Mc.block(Mc.gregtechId("drum_steel")).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var drum = (TankBlockEntity) level.getBlockEntity(pos);
        var bottom = BlockCapabilities.fluidHandler(drum, Direction.DOWN);
        var tap = drum.fluidToolHandler(Direction.DOWN, false);
        var funnel = drum.fluidToolHandler(Direction.UP, true);
        var water = FluidAmount.of(Fluids.WATER, 250);
        helper.assertTrue(bottom != null && bottom.fill(water, FluidAction.SIMULATE) == 250 && drum.getFluidTank().isEmpty()
                        && bottom.fill(water, FluidAction.EXECUTE) == 250, "The drum must fill once");
        var saved = NbtCompat.saveWithoutMetadata(drum, level.registryAccess());
        helper.assertTrue(!saved.contains("gt.machine") && saved.contains("gt.tank"), "Duplicated drum save");
        drum.toggleAutoOutput();
        helper.assertTrue(bottom.drain(250, FluidAction.EXECUTE).isEmpty(), "The automatic outlet must close a retained face");
        drum.toggleAutoOutput();
        helper.assertTrue(bottom.drain(250, FluidAction.SIMULATE).amount() == 250, "Opening the face must restore access");
        drum.onChunkUnloaded();
        helper.assertTrue(bottom.getTanks() == 0 && bottom.fill(water, FluidAction.EXECUTE) == 0, "Suspended drum still accessible");
        helper.assertTrue(tap.drain(250, FluidAction.SIMULATE).isEmpty() && tap.drain(250, FluidAction.EXECUTE).isEmpty()
                        && funnel.fill(water, FluidAction.EXECUTE) == 0 && drum.fluidToolHandler(Direction.UP, true) == null,
                "Suspended drum still accessible through a tool");
        drum.onLoad();
        helper.assertTrue(bottom.getFluidInTank(0).amount() == 250, "Unloading lost the stored water");
        helper.assertTrue(tap.drain(250, FluidAction.SIMULATE).amount() == 250 && funnel.fill(water, FluidAction.SIMULATE) == 250,
                "A retained tool did not resume on reload");
        NbtCompat.loadBlockEntity(drum, new CompoundTag(), level.registryAccess());
        helper.assertTrue(bottom.getFluidInTank(0).isEmpty(), "A missing tank on full reload retained old fluid");
        saved.getCompound("gt.tank").putLong("Capacity", Long.MAX_VALUE);
        NbtCompat.loadBlockEntity(drum, saved, level.registryAccess());
        helper.assertTrue(drum.getFluidTank().baseCapacity() == drum.spec().capacity()
                        && bottom.drain(250, FluidAction.EXECUTE).amount() == 250, "Reload must restore only the contents");
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, state);
        helper.assertTrue(bottom.fill(water, FluidAction.EXECUTE) == 0 && funnel.fill(water, FluidAction.EXECUTE) == 0
                        && drum.getFluidTank().isEmpty()
                        && ((TankBlockEntity) level.getBlockEntity(pos)).getFluidTank().isEmpty(),
                "A retired port must not address a replacement");
        helper.succeed();
    }

    private static final class Stock implements StoredPart {
        private ItemStack stack = ItemStack.EMPTY;

        @Override public void save(StateWriter out) {
            out.putItem("stack", stack);
        }

        @Override public void load(StateReader in) {
            stack = in.getItem("stack");
        }
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void sdkTanksAndItemsSurviveALiveReload(GameTestHelper helper) {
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
        var parts = runtime.parts();
        var feed = parts.add(new PartKey<>("demo:feed", PlainFluidTank.class), c -> PlainFluidTank.create(c, 4000));
        var water = parts.add(new PartKey<>("demo:water", PlainFluidTank.class), c -> PlainFluidTank.create(c, 1000));
        var stock = parts.add(new PartKey<>("demo:stock", Stock.class), c -> new Stock());
        var key = new PortKey<>("demo:fluid", PlainFluidPort.class);
        parts.expose(key, PlainFluidPort.route(runtime.context(),
                face -> face == Direction.UP ? feed : face == Direction.NORTH ? water : null,
                face -> face == Direction.DOWN ? feed : null));
        runtime.seal(List.of(new MachineMigration(1, Map.of("demo:input", "demo:feed", "demo:items", "demo:stock"))));
        runtime.attach();
        helper.assertFalse(ComponentCoverFallback.eligible(runtime.context().owner()),
                "The SDK runtime alone must not turn a vanilla barrel into a cover host");

        var top = runtime.port(key, Direction.UP);
        var north = runtime.port(key, Direction.NORTH);
        var bottom = runtime.port(key, Direction.DOWN);
        var lava = AddonFluidStack.of(Fluids.LAVA, 2000);
        helper.assertTrue(top.fill(lava, TransferMode.SIMULATE) == 2000 && batches.isEmpty(), "Simulation wrote state");
        runtime.context().batch(() -> {
            helper.assertTrue(top.fill(lava, TransferMode.EXECUTE) == 2000, "Missing feed input");
            helper.assertTrue(north.fill(AddonFluidStack.of(Fluids.WATER, 1500), TransferMode.EXECUTE) == 1000,
                    "Secondary tank ignored capacity");
            stock.stack = new ItemStack(Items.IRON_PICKAXE, 257);
            stock.stack.setDamageValue(5);
            runtime.context().changed(Change.INVENTORY);
        });
        helper.assertTrue(batches.size() == 1 && batches.get(0).equals(Set.of(Change.INVENTORY, Change.SAVE)),
                "Transfers were not batched");
        var update = new CompoundTag();
        runtime.writeTracking(MachineStates.writer(update, level.registryAccess()));
        helper.assertTrue(update.getAllKeys().equals(Set.of("gt.tracking")) && update.getCompound("gt.tracking").isEmpty(),
                "Storage-only parts must produce an explicit empty projection");
        try {
            runtime.load(MachineStates.reader(update, level.registryAccess()));
            helper.fail("Accepted a tracking-only update as a full save");
        } catch (IllegalArgumentException expected) {
            helper.assertTrue(feed.contents().equals(lava) && stock.stack.getCount() == 257,
                    "Rejected update damaged the live inventory");
        }
        var tag = new CompoundTag();
        runtime.save(MachineStates.writer(tag, level.registryAccess()));
        var legacy = tag.copy();
        var root = legacy.getCompound("gt.machine");
        root.putInt("version", 1);
        var entries = root.getCompound("parts");
        entries.put("demo:input", entries.getCompound("demo:feed"));
        entries.remove("demo:feed");
        entries.put("demo:items", entries.getCompound("demo:stock"));
        entries.remove("demo:stock");
        stock.stack.setDamageValue(10);
        bottom.drain(2000, TransferMode.EXECUTE);
        helper.assertTrue(runtime.loadWithResult(MachineStates.reader(legacy, level.registryAccess()))
                == MachineRuntime.LoadResult.APPLIED, "Migration did not commit");
        var upgraded = new CompoundTag();
        runtime.save(MachineStates.writer(upgraded, level.registryAccess()));
        helper.assertTrue(upgraded.equals(tag), "Migrated sections failed to round-trip under the new keys");
        runtime.load(MachineStates.reader(upgraded, level.registryAccess()));
        helper.assertTrue(stock.stack.is(Items.IRON_PICKAXE) && stock.stack.getDamageValue() == 5
                && stock.stack.getCount() == 257, "Item identity, native data or full count lost");
        helper.assertTrue(bottom.drain(3000, TransferMode.EXECUTE).equals(lava)
                && water.contents().equals(AddonFluidStack.of(Fluids.WATER, 1000)), "Tank routing changed after reload");
        runtime.detach(DetachReason.REMOVE);
        helper.succeed();
    }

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
