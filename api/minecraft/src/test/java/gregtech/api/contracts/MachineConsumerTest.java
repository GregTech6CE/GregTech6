package gregtech.api.contracts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.MachineMigration;
import gregtech.api.platform.machine.MachineRuntime;
import gregtech.api.platform.machine.MachineStates;
import gregtech.api.platform.machine.Machines;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PartKey;
import gregtech.api.platform.machine.PlainFluidPort;
import gregtech.api.platform.machine.PlainFluidTank;
import gregtech.api.platform.machine.PortKey;
import gregtech.api.platform.machine.ServerStep;
import gregtech.api.platform.machine.TransferMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

class MachineConsumerTest {
    @Test
    void keysRequireNamespacedIdsAndReferenceTypes() {
        String valid = "example:line_1/probe";
        assertEquals(valid, new PartKey<>(valid, Probe.class).id());
        assertEquals(valid, new PortKey<>(valid, BooleanSupplier.class).id());
        for (String id : List.of("", "probe", ":probe", "example:", "Example:probe", "example:a:b", "example:a b")) {
            assertThrows(IllegalArgumentException.class, () -> new PartKey<>(id, Probe.class), id);
            assertThrows(IllegalArgumentException.class, () -> new PortKey<>(id, BooleanSupplier.class), id);
        }
        assertThrows(IllegalArgumentException.class, () -> new PartKey<>(valid, int.class));
        assertThrows(IllegalArgumentException.class, () -> new PortKey<>(valid, void.class));
    }

    @Test
    void migrationsFreezeDistinctNamespacedPartIds() {
        var renames = new HashMap<>(Map.of("example:old", "example:new"));
        var step = new MachineMigration(1, renames);
        renames.clear();
        assertEquals(Map.of("example:old", "example:new"), step.renamedParts());
        assertThrows(UnsupportedOperationException.class, () -> step.renamedParts().clear());
        assertThrows(IllegalArgumentException.class, () -> new MachineMigration(0, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new MachineMigration(Integer.MAX_VALUE, Map.of()));
        for (var invalid : List.of(
                Map.of("bad", "example:new"),
                Map.of("example:old", "bad"),
                Map.of("example:one", "example:one"),
                Map.of("example:one", "example:new", "example:two", "example:new"),
                Map.of("example:one", "example:two", "example:two", "example:three"))) {
            assertThrows(IllegalArgumentException.class, () -> new MachineMigration(1, invalid));
        }
    }

    @Test
    void openingRequiresThePlatformBeforeInspectingTheHost() {
        var failure = assertThrows(IllegalStateException.class, () -> Machines.open(null, null));
        assertEquals("GregTech addon platform API is not installed", failure.getMessage());
        assertThrows(IllegalStateException.class, () -> PlainFluidTank.create(null, 1000));
    }

    private record Probe(PartContext context) {}

    // Compile-only addon consumer: no GT host classes, loader callbacks or game bootstrap.
    private static final class ProbeEntity extends BlockEntity {
        private static final PartKey<PlainFluidTank> FEED = new PartKey<>("example:feed", PlainFluidTank.class);
        private static final PartKey<PlainFluidTank> WATER = new PartKey<>("example:water", PlainFluidTank.class);
        private static final List<MachineMigration> HISTORY =
                List.of(new MachineMigration(1, Map.of("example:input", FEED.id())));
        private static final PortKey<BooleanSupplier> READY = new PortKey<>("example:ready", BooleanSupplier.class);
        private static final PortKey<PlainFluidPort> FLUID = new PortKey<>("example:fluid", PlainFluidPort.class);
        private final MachineRuntime machine;

        private ProbeEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, MachineEffects effects) {
            super(type, pos, state);
            machine = Machines.open(this, effects);
            Probe probe = new Probe(machine.context());
            PlainFluidTank feed = machine.parts().add(FEED, c -> PlainFluidTank.create(c, 16_000));
            PlainFluidTank water = machine.parts().add(WATER, c -> PlainFluidTank.create(c, 4_000));
            machine.parts().expose(FLUID, PlainFluidPort.route(
                    machine.context(),
                    face -> face == Direction.UP ? feed : face == Direction.NORTH ? water : null,
                    face -> face == Direction.DOWN ? feed : null));
            machine.parts().expose(READY, face -> face == null ? null : probe.context()::canMutate);
        }

        static ProbeEntity create(BlockEntityType<?> type, BlockPos pos, BlockState state, MachineEffects effects) {
            var entity = new ProbeEntity(type, pos, state, effects);
            entity.machine.seal(HISTORY);
            return entity;
        }

        void attached() {
            machine.attach();
        }

        void tick(ServerLevel level, ServerStep step) {
            machine.serverTick(level, step);
        }

        boolean ready(Direction face) {
            BooleanSupplier view = machine.port(READY, face);
            return view != null && view.getAsBoolean();
        }

        int fill(Direction face, AddonFluidStack offered, TransferMode mode) {
            PlainFluidPort view = machine.port(FLUID, face);
            return view == null ? 0 : view.fill(offered, mode);
        }

        void detached(DetachReason reason) {
            machine.detach(reason);
        }

        void saveMachine(CompoundTag tag) {
            machine.save(MachineStates.writer(tag));
        }

        void loadMachine(CompoundTag tag) {
            machine.load(MachineStates.reader(tag));
        }

        MachineRuntime.LoadResult reloadMachine(CompoundTag tag) {
            return machine.loadWithResult(MachineStates.reader(tag));
        }
    }
}
