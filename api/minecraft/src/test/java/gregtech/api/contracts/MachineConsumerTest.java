package gregtech.api.contracts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.MachineRuntime;
import gregtech.api.platform.machine.MachineStates;
import gregtech.api.platform.machine.Machines;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PartKey;
import gregtech.api.platform.machine.PortKey;
import gregtech.api.platform.machine.ServerStep;
import java.util.List;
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
    void openingRequiresThePlatformBeforeInspectingTheHost() {
        var failure = assertThrows(IllegalStateException.class, () -> Machines.open(null, null));
        assertEquals("GregTech addon platform API is not installed", failure.getMessage());
    }

    private record Probe(PartContext context) {}

    // Compile-only addon consumer: no GT host classes, loader callbacks or game bootstrap.
    private static final class ProbeEntity extends BlockEntity {
        private static final PartKey<Probe> PROBE = new PartKey<>("example:probe", Probe.class);
        private static final PortKey<BooleanSupplier> READY = new PortKey<>("example:ready", BooleanSupplier.class);
        private final MachineRuntime machine;

        private ProbeEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, MachineEffects effects) {
            super(type, pos, state);
            machine = Machines.open(this, effects);
            Probe probe = machine.parts().add(PROBE, Probe::new);
            machine.parts().expose(READY, face -> face == null ? null : probe.context()::canMutate);
        }

        static ProbeEntity create(BlockEntityType<?> type, BlockPos pos, BlockState state, MachineEffects effects) {
            var entity = new ProbeEntity(type, pos, state, effects);
            entity.machine.seal();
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

        void detached(DetachReason reason) {
            machine.detach(reason);
        }

        void saveMachine(CompoundTag tag) {
            machine.save(MachineStates.writer(tag));
        }

        void loadMachine(CompoundTag tag) {
            machine.load(MachineStates.reader(tag));
        }
    }
}
