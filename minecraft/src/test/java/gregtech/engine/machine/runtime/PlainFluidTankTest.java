package gregtech.engine.machine.runtime;

import static gregtech.api.platform.machine.MachineStates.reader;
import static gregtech.api.platform.machine.MachineStates.writer;
import static gregtech.api.platform.machine.TransferMode.EXECUTE;
import static gregtech.api.platform.machine.TransferMode.SIMULATE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.PartKey;
import gregtech.api.platform.machine.PlainFluidPort;
import gregtech.api.platform.machine.PlainFluidTank;
import gregtech.api.platform.machine.PortKey;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlainFluidTankTest {
    private static final PortKey<PlainFluidPort> FLUID = new PortKey<>("demo:fluid", PlainFluidPort.class);
    private static final PartKey<PlainFluidTank> FEED = new PartKey<>("demo:feed", PlainFluidTank.class);
    private static final PartKey<PlainFluidTank> WATER = new PartKey<>("demo:water", PlainFluidTank.class);

    private final BlockEntity owner = mock(BlockEntity.class);
    private final MachineEffects effects = mock(MachineEffects.class);
    private final DefaultMachineRuntime runtime = new DefaultMachineRuntime(owner, effects);
    private final PlainFluidTank feed = runtime.parts().add(FEED, c -> new DefaultPlainFluidTank(c, 3_000_000_000L));
    private final PlainFluidTank water = runtime.parts().add(WATER, c -> new DefaultPlainFluidTank(c, 4_000));
    private PlainFluidTank input = feed;
    private int resolutions;

    @BeforeAll
    static void bootstrapRegistries() {
        MachineRuntimeTest.bootstrapRegistries();
    }

    @BeforeEach
    void assemble() {
        MachineRuntimeTest.serverLevel(owner);
        runtime.parts()
                .expose(
                        FLUID,
                        PlainFluidPort.route(
                                runtime.context(),
                                side -> {
                                    resolutions++;
                                    return side == Direction.UP ? input : null;
                                },
                                side -> side == Direction.DOWN ? feed : null));
        runtime.seal();
    }

    @Test
    void onlyCommittedTransfersNotifyAndNeverChangeFluidIdentity() {
        var stack = AddonFluidStack.of(Fluids.WATER, 500);
        assertEquals(0, feed.fill(stack, SIMULATE));
        runtime.attach();
        clearInvocations(effects);
        assertNull(runtime.port(FLUID, null));
        assertNull(runtime.port(FLUID, Direction.EAST));
        var top = runtime.port(FLUID, Direction.UP);
        var bottom = runtime.port(FLUID, Direction.DOWN);
        assertFalse(top instanceof PlainFluidTank);
        assertEquals(0, bottom.fill(stack, EXECUTE));
        assertEquals(0, top.fill(AddonFluidStack.EMPTY, EXECUTE));
        assertEquals(0, top.fill(AddonFluidStack.of(Fluids.FLOWING_WATER, 500), EXECUTE));
        assertEquals(500, top.fill(stack, SIMULATE));
        assertEquals(0, feed.amount());
        verifyNoInteractions(effects);

        assertEquals(500, top.fill(stack, EXECUTE));
        assertEquals(stack, feed.contents());
        assertEquals(0, top.fill(AddonFluidStack.of(Fluids.LAVA, 1), EXECUTE));
        assertSame(AddonFluidStack.EMPTY, top.drain(500, EXECUTE));
        assertSame(AddonFluidStack.EMPTY, bottom.drain(-1, EXECUTE));
        assertEquals(stack, bottom.drain(700, SIMULATE));
        assertEquals(500, feed.amount());
        verify(effects).flushChanges(Set.of(Change.SAVE, Change.INVENTORY));
        verifyNoMoreInteractions(effects);
        assertEquals(stack, bottom.drain(700, EXECUTE));
        assertSame(AddonFluidStack.EMPTY, feed.contents());
    }

    @Test
    void anEmptyTrackingUpdateCannotResetStorageOnlyParts() {
        runtime.attach();
        assertEquals(1_000, feed.fill(AddonFluidStack.of(Fluids.WATER, 1_000), EXECUTE));
        var update = new CompoundTag();
        runtime.writeTracking(writer(update));
        assertEquals(Set.of("gt.tracking"), update.getAllKeys());
        assertTrue(update.getCompound("gt.tracking").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> runtime.load(reader(update)));
        assertEquals(1_000, feed.amount());
        assertTrue(runtime.context().canMutate());
        runtime.load(reader(new CompoundTag()));
        assertEquals(0, feed.amount());
    }

    @Test
    void cachedFaceFollowsReroutingAndHostLifetimeWithoutExposingEitherTank() {
        runtime.attach();
        var top = runtime.port(FLUID, Direction.UP);
        var stack = AddonFluidStack.of(Fluids.WATER, 5_000);
        assertEquals(5_000, top.fill(stack, SIMULATE));
        input = null;
        runtime.context().invalidatePorts();
        assertNull(runtime.port(FLUID, Direction.UP));
        assertEquals(0, top.fill(stack, EXECUTE));
        input = water;
        runtime.context().invalidatePorts();
        assertEquals(4_000, top.fill(stack, SIMULATE));
        runtime.detach(DetachReason.UNLOAD);
        int before = resolutions;
        assertEquals(0, top.fill(stack, EXECUTE));
        assertEquals(0, water.fill(stack, EXECUTE));
        assertEquals(0, water.amount());
        assertEquals(before, resolutions);
        runtime.attach();
        assertEquals(4_000, top.fill(stack, EXECUTE));
        assertEquals(4_000, water.amount());
        assertEquals(0, feed.amount());
        runtime.detach(DetachReason.REMOVE);
        input = feed;
        runtime.attach();
        assertEquals(0, top.fill(stack, EXECUTE));
    }

    @Test
    void longVolumeSurvivesReloadAndOverCapacityCannotBeIncreased() {
        assertThrows(IllegalArgumentException.class, () -> new DefaultPlainFluidTank(runtime.context(), 0));
        runtime.attach();
        var maximum = AddonFluidStack.of(Fluids.WATER, Integer.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE, feed.fill(maximum, EXECUTE));
        assertEquals(3_000_000_000L - Integer.MAX_VALUE, feed.fill(maximum, EXECUTE));
        assertEquals(maximum, feed.contents());
        var tag = save();
        assertEquals(3_000_000_000L, feedData(tag).getLong("amount"));
        assertEquals(1_000, feed.drain(1_000, EXECUTE).amount());
        assertEquals(2_999_999_000L, feed.amount());
        runtime.load(reader(tag));
        assertEquals(3_000_000_000L, feed.amount());
        feedData(tag).putLong("amount", Long.MAX_VALUE);
        runtime.load(reader(tag));
        assertEquals(3_000_000_000L, feed.capacity());
        assertEquals(0, feed.fill(maximum, EXECUTE));
        assertEquals(maximum, feed.drain(Integer.MAX_VALUE, EXECUTE));
        assertEquals(Long.MAX_VALUE - Integer.MAX_VALUE, feed.amount());
        assertEquals(0, water.amount());
    }

    @Test
    void missingFluidOrUnexpectedMetadataCannotBecomeAnEmptyOrPlainTank() {
        var tag = save();
        var data = feedData(tag);
        data.putLong("amount", 5L);
        assertThrows(IllegalArgumentException.class, () -> feed.load(reader(data)));
        data.putString("fluid", "missing:fluid");
        assertThrows(IllegalArgumentException.class, () -> feed.load(reader(data)));
        data.putString("fluid", "minecraft:flowing_water");
        assertThrows(IllegalArgumentException.class, () -> feed.load(reader(data)));
        data.putString("fluid", "minecraft:water");
        data.put("components", new CompoundTag());
        runtime.load(reader(tag));
        runtime.attach();
        assertTrue(runtime.isQuarantined());
        assertNull(runtime.port(FLUID, Direction.UP));
        assertEquals(tag, save());
    }

    private CompoundTag save() {
        var tag = new CompoundTag();
        runtime.save(writer(tag));
        return tag;
    }

    private static CompoundTag feedData(CompoundTag tag) {
        return tag.getCompound("gt.machine")
                .getCompound("parts")
                .getCompound(FEED.id())
                .getCompound("data");
    }
}
