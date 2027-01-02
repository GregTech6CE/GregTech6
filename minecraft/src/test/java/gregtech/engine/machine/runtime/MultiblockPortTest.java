package gregtech.engine.machine.runtime;

import static gregtech.api.energy.EnergyType.EU;
import static gregtech.content.block.machine.MultiblockPortBlock.CRUCIBLE_FORMED;
import static gregtech.engine.multiblock.MultiblockLayout.Role.ENERGY_INPUT;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.testjunit.VanillaTestBootstrap;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.engine.energy.MachineOverload;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.WorldStructureClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MultiblockPortTest {
    private static final BlockPos PART = BlockPos.ZERO.east();

    private static class Wall extends MultiblockPortBlockEntity {
        Wall() {
            super(null, PART, mock(BlockState.class));
            seal();
        }

//? if >=1.21.1 {
        /*@Override
        public boolean isValidBlockState(BlockState state) {
            return true;
        }
*///?}

        @Override
        protected BlockPos controllerPos() {
            return BlockPos.ZERO;
        }
    }

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private static Wall energyInput(Level level) {
        var wall = new Wall();
        wall.bind(BlockPos.ZERO, ENERGY_INPUT);
        place(level, wall);
        return wall;
    }

    private static void place(Level level, Wall wall) {
        when(level.hasChunkAt(PART)).thenReturn(true);
        when(level.getBlockEntity(PART)).thenReturn(wall);
        wall.setLevel(level);
    }

    @Test
    void wallReportsUndersizedPacketsToThePrimaryBankOnlyOnExecution() {
        var machine = LargeRecipeEnergyTest.controller(EU, true);
        var wall = energyInput(machine.getLevel());
        try (var ignored = mockStatic(StructureTracking.class)) {
            assertEquals(3, wall.doEnergyInjection(EU, NORTH, 4, 3, false));
            assertEquals(0, machine.getEnergyTick());
            assertFalse(machine.isEnergyInsufficient());
            assertEquals(3, wall.doEnergyInjection(EU, NORTH, 4, 3, true));
            assertTrue(machine.isEnergyInsufficient());
            assertEquals(0, machine.getEnergyTick());
            assertEquals(32, machine.getEnergyDemanded(EU, SOUTH, 4));
        }
    }

    @Test
    void stopRejectsEvenUndersizedPacketsBeforeTheWallCanConsumeThem() {
        var machine = LargeRecipeEnergyTest.controller(EU, true);
        var wall = energyInput(machine.getLevel());
        try (var ignored = mockStatic(StructureTracking.class)) {
            var control = machine.machineControl(null);
            control.setEnabled(false);
            for (boolean execute : new boolean[] {false, true}) {
                assertEquals(0, machine.injectPortEnergy(ENERGY_INPUT, EU, 4, 1, execute));
                assertEquals(0, wall.doEnergyInjection(EU, NORTH, 4, 1, execute));
                assertEquals(0, wall.doEnergyInjection(EU, NORTH, 256, 1, execute));
            }
            assertEquals(0, machine.getEnergyTick());
            assertEquals(0, machine.getEnergyStored(EU, SOUTH));
            assertFalse(wall.isEnergyAcceptingFrom(EU, NORTH, false));
            assertTrue(wall.isEnergyAcceptingFrom(EU, NORTH, true));
            assertEquals(0, wall.getEnergyDemanded(EU, NORTH, 256));
            assertFalse(machine.isEnergyInsufficient());
            control.setEnabled(true);
            assertTrue(wall.isEnergyAcceptingFrom(EU, NORTH, false));
            assertEquals(1, wall.doEnergyInjection(EU, NORTH, 256, 1, false));
            assertEquals(0, machine.getEnergyTick());
            assertEquals(1, wall.doEnergyInjection(EU, NORTH, 256, 1, true));
            assertEquals(256, machine.getEnergyTick());
            machine.formed = false;
            assertEquals(0, wall.doEnergyInjection(EU, NORTH, 4, 1, true));
            assertFalse(machine.isEnergyInsufficient());
        }
    }

    @Test
    void restartingRestoresTheSameUndervoltageBoundaryAtWallAndController() {
        var machine = LargeRecipeEnergyTest.controller(null, true);
        var wall = energyInput(machine.getLevel());
        try (var ignored = mockStatic(StructureTracking.class)) {
            var control = machine.machineControl(null);
            control.setEnabled(false);
            for (boolean execute : new boolean[] {false, true}) {
                assertEquals(0, machine.doEnergyInjection(EU, NORTH, 127, 2, execute));
                assertEquals(0, wall.doEnergyInjection(EU, NORTH, 127, 2, execute));
            }
            control.setEnabled(true);
            assertEquals(2, machine.doEnergyInjection(EU, NORTH, 127, 2, false));
            assertEquals(2, wall.doEnergyInjection(EU, NORTH, 127, 2, false));
            assertFalse(machine.isEnergyInsufficient());
            assertEquals(2, wall.doEnergyInjection(EU, NORTH, 127, 2, true));
            assertTrue(machine.isEnergyInsufficient());
            assertEquals(2, machine.doEnergyInjection(EU, NORTH, 127, 2, true));
            assertEquals(0, machine.getEnergyTick());
            assertEquals(1, wall.doEnergyInjection(EU, NORTH, 128, 1, true));
            assertEquals(128, machine.getEnergyTick());
        }
    }

    @Test
    void wallRejectsInvalidPacketsAndLosesAccessWhenOverloadReplacesTheController() {
        var machine = LargeRecipeEnergyTest.controller(EU, true);
        var level = machine.getLevel();
        var wall = energyInput(level);
        try (var ignored = mockStatic(StructureTracking.class);
                var overload = mockStatic(MachineOverload.class)) {
            assertEquals(0, wall.doEnergyInjection(null, NORTH, 4, 1, true));
            assertEquals(0, wall.doEnergyInjection(EU, NORTH, Long.MIN_VALUE, 1, true));
            assertEquals(0, wall.doEnergyInjection(EU, NORTH, 4, 0, true));
            overload.verifyNoInteractions();
            overload.when(() -> MachineOverload.apply(machine, 513, EU)).thenAnswer(call -> {
                assertTrue(Thread.holdsLock(wall));
                assertTrue(Thread.holdsLock(machine));
                when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
                return null;
            });
            assertEquals(1, wall.doEnergyInjection(EU, NORTH, 513, 1, true));
            overload.verify(() -> MachineOverload.apply(machine, 513, EU));
            assertEquals(0, wall.doEnergyInjection(EU, NORTH, 4, 1, true));
            assertEquals(0, wall.getEnergyDemanded(EU, NORTH, 256));
            assertFalse(machine.isEnergyInsufficient());
        }
    }

    @Test
    void wallAndControllerDemandTheLastWholePacketTheyWouldAccept() {
        var machine = LargeRecipeEnergyTest.controller(EU, true);
        var wall = energyInput(machine.getLevel());
        try (var ignored = mockStatic(StructureTracking.class)) {
            assertEquals(1, wall.doEnergyInjection(EU, NORTH, 384, 1, true));
            assertEquals(1, machine.getEnergyDemanded(EU, NORTH, 256));
            assertEquals(1, wall.getEnergyDemanded(EU, NORTH, 256));
            assertEquals(1, wall.getEnergyDemanded(EU, NORTH, -256));
            assertEquals(1, machine.portEnergyDemanded(ENERGY_INPUT, EU, 256));
            assertEquals(1, wall.doEnergyInjection(EU, NORTH, 256, 2, false));
            assertEquals(384, machine.getEnergyTick());
            assertEquals(1, wall.doEnergyInjection(EU, NORTH, 256, 2, true));
            assertEquals(512, machine.getEnergyTick());
            assertEquals(0, wall.getEnergyDemanded(EU, NORTH, 256));
        }
    }

    private static Wall orphan(ServerLevel level, BlockState cleared) {
        var wall = mock(Wall.class, withSettings().useConstructor().defaultAnswer(CALLS_REAL_METHODS));
        wall.applyStructureDesign(3);
        place(level, wall);
        var formed = mock(BlockState.class);
        when(level.getBlockState(PART)).thenReturn(formed);
        when(formed.hasProperty(CRUCIBLE_FORMED)).thenReturn(true);
        when(formed.getValue(CRUCIBLE_FORMED)).thenReturn(true);
        when(formed.setValue(CRUCIBLE_FORMED, false)).thenReturn(cleared);
        return wall;
    }

    @Test
    void replacementDuringPublicationDoesNotClearTheNewWallsVisuals() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var cleared = mock(BlockState.class);
        var wall = orphan(level, cleared);
        var replacement = new Wall();
        doAnswer(call -> {
                    wall.replaced();
                    place(level, replacement);
                    return null;
                })
                .doNothing()
                .when(wall)
                .invalidateBlockCapabilities();
        wall.onLoad();
        verify(level, never()).setBlock(PART, cleared, 3);
        assertEquals(3, wall.structureDesign());
        replacement.onLoad();
        verify(level).setBlock(PART, cleared, 3);
    }

    @Test
    void unloadingDuringPublicationKeepsClaimsSuspendedUntilReload() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var cleared = mock(BlockState.class);
        var wall = orphan(level, cleared);
        try (var claims = mockStatic(WorldStructureClaims.class)) {
            doAnswer(call -> {
                        wall.onChunkUnloaded();
                        return null;
                    })
                    .doNothing()
                    .when(wall)
                    .invalidateBlockCapabilities();
            wall.onLoad();
            wall.setRemoved();
            claims.verify(() -> WorldStructureClaims.partUnloaded(level, PART));
            claims.verify(() -> WorldStructureClaims.partRemoved(level, PART), never());
            verify(level, never()).setBlock(PART, cleared, 3);
            wall.clearRemoved();
            wall.onLoad();
            verify(level).setBlock(PART, cleared, 3);
            assertEquals(0, wall.structureDesign());
            wall.setRemoved();
            claims.verify(() -> WorldStructureClaims.partRemoved(level, PART));
        }
    }
}
