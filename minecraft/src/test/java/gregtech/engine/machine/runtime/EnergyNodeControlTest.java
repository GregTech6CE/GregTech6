package gregtech.engine.machine.runtime;

import static gregtech.api.energy.EnergyType.CU;
import static gregtech.api.energy.EnergyType.EU;
import static gregtech.api.energy.EnergyType.HU;
import static gregtech.api.energy.EnergyType.MU;
import static gregtech.api.energy.EnergyType.RF;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.testjunit.VanillaTestBootstrap;
import gregtech.api.mod.ModData;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.block.energy.EnergyNodeBlock;
import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.engine.energy.EnergyNodeSpec;
import gregtech.engine.energy.EnergyNodeSpec.DeviceType;
import gregtech.engine.energy.EnergyNodeSpec.Kind;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.energy.MachineOverload;
import gregtech.engine.material.GTMaterialRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class EnergyNodeControlTest {
    private static final class Node extends EnergyNodeBlockEntity {
        Node(BlockState state) {
            super(null, BlockPos.ZERO, state);
            seal();
        }

        void unload() {
            onChunkUnloaded();
            level = null;
        }

//? if >=1.21.1 {
        /*@Override
        public boolean isValidBlockState(BlockState state) {
            return true;
        }
*///?}
    }

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
        // Converter controls consult material properties even with a mocked node specification.
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another fixture in this JVM may already have installed the platform.
        }
        gregtech.content.data.MaterialPrefixes.bootstrap();
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
    }

    private static Node node(Level level, DeviceType type) {
        var spec = mock(EnergyNodeSpec.class);
        when(spec.deviceType()).thenReturn(type);
        when(spec.kind()).thenReturn(Kind.CONVERTER);
        when(spec.inType()).thenReturn(EU);
        when(spec.outType()).thenReturn(RF);
        when(spec.inputRate()).thenReturn(32L);
        when(spec.outputRate()).thenReturn(8L);
        when(spec.capacity()).thenReturn(128L);
        when(spec.batterySlots()).thenReturn(4);
        var block = mock(EnergyNodeBlock.class);
        when(block.getDescriptionId()).thenReturn("test.node");
        when(block.spec()).thenReturn(spec);
        var state = mock(BlockState.class);
        when(state.getBlock()).thenReturn(block);
        var node = new Node(state);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(node);
        node.setLevel(level);
        node.onLoad();
        return node;
    }

    @ParameterizedTest
    @EnumSource(DeviceType.class)
    void aReadOnlyControlCanInspectButNotChangeItsDevice(DeviceType type) {
        var control = node(mock(Level.class), type).machineControl(null);
        assertTrue(control.available());
        int mode = control.mode();
        if (control.supportsMode()) control.setMode(3);
        control.setEnabled(false);
        assertEquals(mode, control.mode());
        assertTrue(control.enabled());
    }

    @ParameterizedTest
    @EnumSource(DeviceType.class)
    void retainedControlsRevalidateBeforeChangingState(DeviceType type) {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var control = node(level, type).machineControl(null);
        control.setEnabled(false);
        assertFalse(control.enabled());
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
        control.setEnabled(true);
        assertFalse(control.enabled());
        assertFalse(control.available());
    }

    @ParameterizedTest
    @EnumSource(value = DeviceType.class, names = {"MAGNET", "COOLER"})
    void eachOutputIsMeteredEvenWhenItsReceiverUnloadsTheConverter(DeviceType type) {
        for (boolean unloadAtFront : new boolean[] {true, false}) {
            var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
            var node = node(level, type);
            boolean magnet = type == DeviceType.MAGNET;
            when(node.spec().outType()).thenReturn(magnet ? MU : CU);
            var front = mock(BasicMachineBlockEntity.class);
            var rear = mock(BasicMachineBlockEntity.class);
            when(level.hasChunkAt(BlockPos.ZERO.north())).thenReturn(true);
            when(level.hasChunkAt(BlockPos.ZERO.south())).thenReturn(true);
            when(level.getBlockEntity(BlockPos.ZERO.north())).thenReturn(front);
            when(level.getBlockEntity(BlockPos.ZERO.south())).thenReturn(rear);
            long size = magnet ? 8 : 1;
            long packets = magnet ? 1 : 8;
            when(front.doEnergyInjection(magnet ? MU : CU, SOUTH, size, packets, true)).thenAnswer(call -> {
                if (unloadAtFront) node.unload();
                return packets;
            });
            when(rear.doEnergyInjection(magnet ? MU : HU, NORTH, magnet ? -size : size, packets, true))
                    .thenAnswer(call -> {
                        node.unload();
                        return packets;
                    });
            assertEquals(1, node.doEnergyInjection(EU, EAST, 32, 1, true));
            node.tick();
            if (unloadAtFront) verifyNoInteractions(rear);
            assertEquals(magnet && !unloadAtFront ? 16 : 8, node.conversionMeter().output(1));
            assertEquals(!magnet && !unloadAtFront ? 8 : 0, node.conversionMeter().auxiliaryOutput(1));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aForgeReceiverCanDetachItsSourceDuringEitherPhase(boolean simulate) {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var node = node(level, DeviceType.BUFFERED);
        assertEquals(2, node.doEnergyInjection(EU, SOUTH, 32, 2, true));
        var adjacent = BlockPos.ZERO.north();
        var neighbor = mock(BlockEntity.class);
        when(level.hasChunkAt(adjacent)).thenReturn(true);
        when(level.getBlockEntity(adjacent)).thenReturn(neighbor);
        var port = mock(GTEnergyStorage.class);
        when(port.canReceive()).thenReturn(true);
        when(port.receiveEnergy(8, true)).thenReturn(8);
        when(port.receiveEnergy(8, simulate)).thenAnswer(call -> {
            when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
            return 8;
        });
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities.when(() -> BlockCapabilities.energyStorage(neighbor, SOUTH)).thenReturn(port);
            node.tick();
        }
        verify(port).receiveEnergy(8, true);
        if (simulate) verify(port, never()).receiveEnergy(8, false);
        else verify(port).receiveEnergy(8, false);
        assertEquals(simulate ? 64 : 32, node.stored());
        assertFalse(node.machineControl(null).available());
    }

    @Test
    void destructiveOverloadDoesNotDrainAReplacedTransformer() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var node = node(level, DeviceType.ELECTRIC_TRANSFORMER);
        for (int i = 0; i < 100; i++) assertEquals(1, node.doEnergyInjection(EU, NORTH, 65, 1, true));
        assertEquals(100, node.converterOverloads());
        assertEquals(1, node.doEnergyInjection(EU, NORTH, 32, 1, true));
        try (var overload = mockStatic(MachineOverload.class)) {
            overload.when(() -> MachineOverload.apply(node, 65, EU)).thenAnswer(call -> {
                when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
                return null;
            });
            assertEquals(1, node.doEnergyInjection(EU, NORTH, 65, 1, true));
            overload.verify(() -> MachineOverload.apply(node, 65, EU));
        }
        assertEquals(32, node.stored());
        assertFalse(node.machineControl(null).available());
    }
}
