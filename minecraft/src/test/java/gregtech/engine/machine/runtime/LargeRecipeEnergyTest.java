package gregtech.engine.machine.runtime;

import static gregtech.api.energy.EnergyType.EU;
import static gregtech.api.energy.EnergyType.LU;
import static gregtech.engine.multiblock.MultiblockLayout.Role.ENERGY_INPUT;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.testjunit.VanillaTestBootstrap;
import gregtech.engine.machine.FluidDelivery;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.content.world.GarbageData;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.material.Fluids;
import gregtech.api.energy.EnergyType;
import gregtech.bridge.capability.AdjacentCapabilityCache;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.machine.BasicMachineBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.FusionReactorControllerBlockEntity;
import gregtech.content.blockentity.machine.LargeRecipeMachineBlockEntity;
import gregtech.content.blockentity.machine.ProtocolSlot;
import gregtech.content.machine.OriginalBasicMachineRules;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.energy.MachineOverload;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.MachineInspection;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import gregtech.engine.multiblock.StructurePortHandlers;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Exercise the native packet gate as well as the controller's direct structure entry. */
class LargeRecipeEnergyTest {
    static final class Controller extends LargeRecipeMachineBlockEntity {
        boolean formed = true;

        Controller(BasicMachineSpec spec) {
            super(null, BlockPos.ZERO, mock(BlockState.class), spec);
            seal();
        }

//? if >=1.21.1 {
        /*@Override
        public boolean isValidBlockState(BlockState state) {
            return true;
        }
*///?}

        @Override
        public boolean isStructureOk() {
            return formed;
        }

        void output(Runnable delivery) {
            ioPorts.structureOutput(delivery).run();
        }

        void finishJob() {
            activity.complete();
        }
    }

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    static Controller controller(EnergyType auxiliary, boolean declared) {
        return controller(auxiliary, declared, mock(RecipeMap.class));
    }

    private static Controller controller(EnergyType auxiliary, boolean declared, RecipeMap recipes) {
        var spec = mock(BasicMachineSpec.class);
        when(spec.recipeMap()).thenReturn(recipes);
        when(spec.namespace()).thenReturn("example");
        when(spec.faceConfig()).thenReturn(new FaceConfig(0, 0, 0, 0, 1 << FaceConfig.FRONT, 0, -1, -1, -1, -1));
        var range = declared
                ? new BasicMachineSpec.InputRange(128, 512, true)
                : new BasicMachineSpec.InputRange(512, 4096, false);
        when(spec.energyTag()).thenReturn(EU);
        when(spec.energy()).thenReturn(new BasicMachineSpec.Energy(EU, 3, 256, 0, range));
        when(spec.energyInMin()).thenReturn(range.min());
        when(spec.energyInMax()).thenReturn(range.max());
        if (auxiliary != null)
            when(spec.auxiliaryEnergy())
                    .thenReturn(new BasicMachineSpec.AuxiliaryEnergy(auxiliary, 4, 1, 8, 128, 1 << FaceConfig.BACK, true));
        // The Forge capability token transformer is absent in JUnit; no item or fluid IO is exercised.
        Controller machine;
        try (var ignored = mockStatic(AdjacentCapabilityCache.class)) {
            machine = new Controller(spec);
        }
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(machine);
        machine.setLevel(level);
        return machine;
    }

    private static FusionReactorControllerBlockEntity fusion() {
        var spec = mock(BasicMachineSpec.class);
        when(spec.recipeMap()).thenReturn(mock(RecipeMap.class));
        when(spec.faceConfig()).thenReturn(new FaceConfig(0, 0, 0, 0, 0, 0, -1, -1, -1, -1));
        var machine = new FusionReactorControllerBlockEntity(null, BlockPos.ZERO, mock(BlockState.class), spec) {
//? if >=1.21.1 {
        /*@Override
        public boolean isValidBlockState(BlockState state) {
            return true;
        }
*///?}

        };
        machine.seal();
        return machine;
    }

    @Test
    void aReadOnlyReactorCanQuoteButNotAcceptAStartupPacket() {
        var machine = fusion();
        var job = new CompoundTag();
        job.putLong("totalCharge", 16);
        job.putLong("charge", 8);
        var saved = new CompoundTag();
        saved.put("gt.fusion", job);
        NbtCompat.loadBlockEntity(machine, saved, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var level = mock(Level.class);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(machine);
        machine.setLevel(level);
        try (var tracking = mockStatic(StructureTracking.class)) {
            tracking.when(() -> StructureTracking.query(machine)).thenReturn(true);
            assertEquals(2, machine.injectPortEnergy(ENERGY_INPUT, LU, 4, 3, false));
            assertEquals(0, machine.injectPortEnergy(ENERGY_INPUT, LU, 4, 3, true));
        }
        assertEquals(8, machine.chargeRemaining());
        assertEquals(8, machine.portEnergyStored(ENERGY_INPUT, LU));
        assertEquals(16, machine.portEnergyCapacity(ENERGY_INPUT, LU));
        assertEquals(0, machine.portEnergyStored(Role.ENERGY_OUTPUT, EU));
        assertEquals(0, machine.portEnergyCapacity(Role.ENERGY_OUTPUT, EU));
        assertEquals(0, machine.portEnergyStored(ENERGY_INPUT, EU));
        assertEquals(0, machine.portEnergyInputMax(Role.ENERGY_OUTPUT, LU));
        assertEquals(0, machine.portEnergyInputRecommended(ENERGY_INPUT, EU));
    }

    private enum ReactionCallback {
        RESET, UNLOAD, REFUSE, BREAK_STRUCTURE
    }

    @ParameterizedTest
    @EnumSource(ReactionCallback.class)
    void fusionSettlesOnlyTheOriginalReaction(ReactionCallback callback) {
        var machine = fusion();
        var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var job = new CompoundTag();
        job.put("products", new CompoundTag());
        job.putLong("duration", callback == ReactionCallback.BREAK_STRUCTURE ? 1 : 20);
        job.putLong("outputEU", 32);
        var tag = new CompoundTag();
        tag.put("gt.fusion", job);
        NbtCompat.loadBlockEntity(machine, tag, lookup);
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(machine);
        var state = machine.getBlockState();
        when(state.getValue(BasicMachineBlock.FACING)).thenReturn(NORTH);
        when(state.getValue(BasicMachineBlock.LIT)).thenReturn(false);
        when(state.getValue(BasicMachineBlock.RUNNING)).thenReturn(false);
        when(state.setValue(BasicMachineBlock.LIT, true)).thenReturn(state);
        when(state.setValue(BasicMachineBlock.RUNNING, true)).thenReturn(state);
        var player = mock(Player.class);
        var hammer = new ItemStack(Items.STICK);
        when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(hammer);
        when(player.mayBuild()).thenReturn(true);
        when(level.mayInteract(player, BlockPos.ZERO)).thenReturn(true);
        try (var tracking = mockStatic(StructureTracking.class);
                var ports = mockStatic(StructurePortHandlers.class);
                var tools = mockStatic(GTToolHelper.class)) {
            tools.when(() -> GTToolHelper.matchesTool(hammer, GTToolType.SOFT_HAMMER)).thenReturn(true);
            tracking.when(() -> StructureTracking.query(machine)).thenReturn(true);
            machine.setLevel(level);
            machine.machineControl(null);
            machine.structureFormedChanged(true);
            ports.when(() -> StructurePortHandlers.emitEnergy(
                            eq(machine), any(BlockPos.class), any(Direction.class), eq(EU), eq(32L), eq(1L)))
                    .thenAnswer(call -> {
                        switch (callback) {
                            case RESET -> machine.useMachineTool(player, InteractionHand.MAIN_HAND, null);
                            case UNLOAD -> machine.onChunkUnloaded();
                            case BREAK_STRUCTURE -> machine.structureFormedChanged(false);
                            case REFUSE -> { return 0L; }
                        }
                        return 1L;
                    });
            machine.tick();
            if (callback == ReactionCallback.BREAK_STRUCTURE) {
                assertFalse(machine.isRunning());
                assertFalse(machine.machineControl(null).running());
            }
            ports.verify(() -> StructurePortHandlers.emitEnergy(
                            eq(machine), any(BlockPos.class), any(Direction.class), eq(EU), eq(32L), eq(1L)),
                    times(callback == ReactionCallback.REFUSE ? 4 : 1));
        }
        var saved = NbtCompat.saveWithoutMetadata(machine, lookup).getCompound("gt.fusion");
        assertEquals(callback == ReactionCallback.RESET ? 0 : 1, saved.getLong("progress"));
        assertEquals(callback != ReactionCallback.RESET, saved.contains("products"));
        assertEquals(callback == ReactionCallback.RESET ? 0 : job.getLong("duration"), saved.getLong("duration"));
    }

    @Test
    void fusionRestoresOnlyItsOwnJobAndExposesItThroughTheSharedInspection() {
        var machine = fusion();
        var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var items = new ListTag();
        items.add(NbtCompat.saveItem(new ItemStack(Items.DIAMOND), lookup));
        var products = new CompoundTag();
        products.put("items", items);
        var job = new CompoundTag();
        job.put("products", products);
        job.putLong("totalCharge", 16);
        job.putLong("charge", 8);
        job.putLong("duration", 20);
        job.putBoolean("passive", true);
        job.putBoolean("processing", true);
        var saved = new CompoundTag();
        saved.put("gt.fusion", job);
        NbtCompat.loadBlockEntity(machine, saved, lookup);

        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(machine);
        machine.setLevel(level);
        var view = ProtocolSlot.INSPECTION.find(machine, null);
        assertNull(machine.autocraftingProgram());
        assertTrue(view.inspectionItems().program().isEmpty());
        assertEquals(1, view.inspectionPendingItemCount());
        assertEquals(new MachineInspection.Status(true, false, 0, 20), view.inspectionStatus());
        assertTrue(machine.machineControl(null).running());
        assertEquals(8, machine.portEnergyDemanded(ENERGY_INPUT, LU, 1));
        assertFalse(gregtech.api.addon.platform.EnergyBlock.class.isInstance(machine));

        var written = NbtCompat.saveWithoutMetadata(machine, lookup);
        assertEquals(8, written.getCompound("gt.fusion").getLong("charge"));
        assertEquals(0, written.getLong("gt.energy"));
        assertFalse(written.contains("gt.progress"));
        assertFalse(written.contains("gt.machine_tools"));
        assertFalse(written.contains("gt.autocrafting.program"));

        var legacyTools = new CompoundTag();
        legacyTools.putByte("mode", (byte) 3);
        legacyTools.putByte("disabled_transfers", (byte) 15);
        saved.put("gt.machine_tools", legacyTools);
        NbtCompat.loadBlockEntity(machine, saved, lookup);
        var restored = NbtCompat.saveWithoutMetadata(machine, lookup);
        assertEquals(3, restored.getCompound("gt.machine_tools").getByte("mode"));
        assertFalse(restored.getCompound("gt.machine_tools").contains("disabled_transfers"));
        assertEquals(8, machine.chargeRemaining());
        assertEquals(1, view.inspectionPendingItemCount());

        NbtCompat.loadBlockEntity(machine, written, lookup);
        assertFalse(NbtCompat.saveWithoutMetadata(machine, lookup).contains("gt.machine_tools"));
    }

    @Test
    void replacedControllerRejectsTheFirstRealPacketEvenBeforeRemovalNotification() {
        var machine = controller(null, true);
        machine.machineControl(null);
        var replacement = mock(BlockEntity.class);
        when(machine.getLevel().getBlockEntity(BlockPos.ZERO)).thenReturn(replacement);
        assertEquals(0, machine.doEnergyInjection(EU, NORTH, 256, 1, true));
        assertEquals(0, machine.getEnergyStored(EU, NORTH));
    }

    @Test
    void idleTicksAndQueriesSkipIdentityChecksButPacketCommitAndNotificationDoNot() {
        var machine = controller(null, true);
        var level = machine.getLevel();
        machine.machineControl(null);
        try (var ignored = mockStatic(OriginalBasicMachineRules.class)) {
            BasicMachineBlockEntity.serverTick(level, BlockPos.ZERO, machine.getBlockState(), machine);
            clearInvocations(level);
            BasicMachineBlockEntity.serverTick(level, BlockPos.ZERO, machine.getBlockState(), machine);
        }
        gregtech.api.addon.platform.EnergyBlock endpoint = machine;
        assertEquals(512, endpoint.getEnergyCapacity(EU, NORTH));
        assertEquals(2, endpoint.getEnergyDemanded(EU, NORTH, 256));
        assertEquals(1, endpoint.doEnergyInjection(EU, NORTH, 256, 1, false));
        assertEquals(0, endpoint.getEnergyStored(EU, NORTH));
        verify(level, never()).hasChunkAt(BlockPos.ZERO);
        verify(level, never()).getBlockEntity(BlockPos.ZERO);
        assertEquals(1, endpoint.doEnergyInjection(EU, NORTH, 256, 1, true));
        assertEquals(256, endpoint.getEnergyStored(EU, NORTH));
        assertEquals(1, endpoint.getEnergyDemanded(EU, NORTH, 256));
        verify(level, times(2)).hasChunkAt(BlockPos.ZERO);
        verify(level, times(2)).getBlockEntity(BlockPos.ZERO);
    }

    @Test
    void emptyFacesDoNotResolveControlsAndInspectionSamplesTheCompletedJobOnce() {
        var machine = controller(null, true);
        var control = machine.machineControl(null);
        var level = machine.getLevel();
        clearInvocations(level);
        machine.panels().beforeTick();
        verify(level, never()).getBlockEntity(BlockPos.ZERO);
        var inspection = ProtocolSlot.INSPECTION.find(machine, null);
        machine.finishJob();
        assertEquals(new MachineInspection.Status(true, false, 1, 1), inspection.inspectionStatus());
        verify(level).getBlockEntity(BlockPos.ZERO);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
        assertEquals(new MachineInspection.Status(false, false, 0, 0), inspection.inspectionStatus());
        assertFalse(control.available());
        assertEquals(0, control.progress());
    }

    @Test
    void replacementDuringOverloadClosesTheNativeGateIncludingUndersizedPackets() {
        var machine = controller(null, true);
        var level = machine.getLevel();
        assertEquals(0, machine.doEnergyInjection(EU, SOUTH, 256, 1, true));
        assertEquals(1, machine.doEnergyInjection(EU, NORTH, 256, 1, false));
        assertEquals(0, machine.getEnergyTick());
        try (var overload = mockStatic(MachineOverload.class)) {
            overload.when(() -> MachineOverload.apply(machine, 513, EU)).thenAnswer(call -> {
                assertTrue(Thread.holdsLock(machine));
                when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
                return null;
            });
            assertEquals(1, machine.doEnergyInjection(EU, NORTH, 513, 1, true));
        }
        assertEquals(0, machine.doEnergyInjection(EU, NORTH, 4, 1, true));
        assertFalse(machine.isEnergyInsufficient());
        assertEquals(0, machine.doInject(EU, NORTH, 256, 1, true));
        assertEquals(0, machine.getEnergyTick());
    }

    @Test
    void equalTypesSelectByFaceAndTheWallNeverUsesTheLegacyUnsidedRoute() {
        var machine = controller(EU, true);
        assertEquals(128, machine.getEnergySizeInputMin(EU, NORTH));
        assertEquals(512, machine.getEnergySizeInputMax(EU, NORTH));
        assertEquals(256, machine.getEnergySizeInputRecommended(EU, NORTH));
        assertEquals(256, machine.portEnergyInputRecommended(ENERGY_INPUT, EU));
        assertEquals(1, machine.getEnergySizeInputMin(EU, SOUTH));
        assertEquals(8, machine.getEnergySizeInputMax(EU, SOUTH));
        assertEquals(4, machine.getEnergySizeInputRecommended(EU, SOUTH));
        assertEquals(4, machine.getEnergySizeInputRecommended(EU, null));
        try (var overload = mockStatic(MachineOverload.class)) {
            assertEquals(1, machine.doEnergyInjection(EU, SOUTH, 4, 1, false));
            assertEquals(32, machine.getEnergyDemanded(EU, SOUTH, 4));
            assertEquals(1, machine.doEnergyInjection(EU, SOUTH, 4, 1, true));
            assertEquals(1, machine.doEnergyInjection(EU, null, 4, 1, true));
            assertEquals(30, machine.getEnergyDemanded(EU, SOUTH, 4));
            assertEquals(1, machine.injectPortEnergy(ENERGY_INPUT, EU, 256, 1, false));
            assertEquals(0, machine.getEnergyTick());
            assertEquals(1, machine.injectPortEnergy(ENERGY_INPUT, EU, 256, 1, true));
            assertEquals(256, machine.getEnergyTick());
            assertEquals(1, machine.portEnergyDemanded(ENERGY_INPUT, EU, 256));
            assertEquals(1, machine.doEnergyInjection(EU, NORTH, 256, 1, true));
            assertEquals(512, machine.getEnergyTick());
            assertEquals(30, machine.getEnergyDemanded(EU, SOUTH, 4));
            overload.verifyNoInteractions();
            assertEquals(1, machine.doEnergyInjection(EU, SOUTH, 9, 1, true));
            overload.verify(() -> MachineOverload.apply(machine, 9, EU));
            overload.verifyNoMoreInteractions();
        }
    }

    @Test
    void differentTypesKeepTheAuxiliaryOffTheStructureAndRespectThePrimaryGate() {
        var machine = controller(LU, true);
        assertEquals(4, machine.getEnergySizeInputRecommended(LU, SOUTH));
        assertEquals(1, machine.doEnergyInjection(LU, SOUTH, 4, 1, true));
        assertEquals(31, machine.getEnergyDemanded(LU, SOUTH, 4));
        assertEquals(0, machine.injectPortEnergy(ENERGY_INPUT, LU, 4, 1, true));
        assertEquals(0, machine.injectPortEnergy(Role.FLUID_INPUT, EU, 256, 1, true));
        assertEquals(1, machine.injectPortEnergy(ENERGY_INPUT, EU, 4, 1, false));
        assertFalse(machine.isEnergyInsufficient());
        assertEquals(1, machine.injectPortEnergy(ENERGY_INPUT, EU, 4, 1, true));
        assertTrue(machine.isEnergyInsufficient());
        assertEquals(0, machine.getEnergyTick());
        machine.formed = false;
        assertEquals(0, machine.injectPortEnergy(ENERGY_INPUT, EU, 256, 1, true));
    }

    @Test
    void undeclaredPrimaryOnlyKeepsTheLargePacketDefaultAndRejectsStaleCalls() {
        var machine = controller(null, false);
        assertEquals(512, machine.getEnergySizeInputRecommended(EU, NORTH));
        assertEquals(512, machine.portEnergyInputRecommended(ENERGY_INPUT, EU));
        assertEquals(1, machine.injectPortEnergy(ENERGY_INPUT, EU, 512, 1, true));
        assertEquals(512, machine.getEnergyTick());
        when(machine.getLevel().getBlockEntity(BlockPos.ZERO)).thenReturn(mock(BlockEntity.class));
        assertEquals(0, machine.injectPortEnergy(ENERGY_INPUT, EU, 512, 1, true));
        assertEquals(512, machine.getEnergyTick());
    }

    @Test
    void plungerCannotTrashAnOutputWhileTheReceiverIsAcceptingIt() {
        var map = new RecipeMap(RecipeMapSpec.builder("test_plunger", "Test", "textures/gui/test")
                .fluids(1, 1, 0).build());
        try (var tools = mockStatic(GTToolHelper.class); var garbage = mockStatic(GarbageData.class)) {
            var machine = controller(null, true, map);
            machine.machineControl(null);
            var water = FluidAmount.of(Fluids.WATER, 1000);
            var tank = machine.getTanksOutput()[0];
            tank.setFluid(water);
            machine.getTanksInput()[0].setFluid(water);
            var player = mock(Player.class);
            var plunger = new ItemStack(Items.STICK);
            when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(plunger);
            when(player.mayBuild()).thenReturn(true);
            when(machine.getLevel().mayInteract(player, BlockPos.ZERO)).thenReturn(true);
            tools.when(() -> GTToolHelper.matchesTool(plunger, GTToolType.PLUNGER)).thenReturn(true);
            var trash = new GarbageData();
            garbage.when(() -> GarbageData.get(machine.getLevel())).thenReturn(trash);
            var receiver = mock(GTFluidHandler.class);
            when(receiver.fill(any(), any(), any())).thenCallRealMethod();
            when(receiver.fill(water, GTFluidHandler.FluidAction.EXECUTE)).thenAnswer(call -> {
                assertEquals(InteractionResult.PASS, machine.useMachineTool(player, InteractionHand.MAIN_HAND, null));
                return 1000;
            });
            machine.output(() -> assertEquals(1000, FluidDelivery.send(tank, receiver, water, machine::revalidateAfterCallback)));
            assertTrue(tank.isEmpty());
            assertEquals(water, machine.getTanksInput()[0].getFluid());
            assertEquals(0, trash.fluidCount());
            assertEquals(InteractionResult.CONSUME, machine.useMachineTool(player, InteractionHand.MAIN_HAND, null));
            assertEquals(water, trash.viewFluid(0));
        } finally {
            RecipeMap.unregister(map);
        }
    }

    @Test
    void pollingMayLoseTheShellBeforeProgressOrDelivery() {
        var map = new RecipeMap(RecipeMapSpec.builder("test_poll", "Test", "textures/gui/test")
                .items(0, 1, 0)
                .build());
        try (var ignored = mockStatic(OriginalBasicMachineRules.class)) {
            pollWithJob(map, 8, false);
            pollWithJob(map, 8, true);
            pollWithJob(map, 1024, true);
        } finally {
            RecipeMap.unregister(map);
        }
    }

    private static void pollWithJob(RecipeMap map, long progress, boolean breakShell) {
        var machine = controller(null, true, map);
        var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var items = new ListTag();
        items.add(NbtCompat.saveItem(new ItemStack(Items.IRON_INGOT), lookup));
        var pending = new CompoundTag();
        pending.put("items", items);
        var job = new CompoundTag();
        job.putLong("gt.progress", progress);
        job.putLong("gt.max_progress", 1024);
        job.put("gt.pending_outputs", pending);
        NbtCompat.loadBlockEntity(machine, job, lookup);
        machine.structureFormedChanged(true);
        var source = mock(BasicMachineBlockEntity.class);
        var level = machine.getLevel();
        when(level.hasChunkAt(BlockPos.ZERO.north())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.north())).thenReturn(source);
        when(source.isEnergyEmittingTo(EU, SOUTH, false)).thenReturn(true);
        when(source.getEnergyOffered(EU, SOUTH, 256)).thenReturn(1L);
        when(source.doEnergyExtraction(EU, SOUTH, 256, 1, true)).thenAnswer(call -> {
            if (breakShell) {
                machine.structureFormedChanged(false);
                machine.onStructureBroken();
            }
            return 1L;
        });

        machine.tick();
        verify(source).doEnergyExtraction(EU, SOUTH, 256, 1, true);
        assertEquals(new MachineInspection.Status(true, !breakShell, breakShell ? progress : 264, 1024),
                ProtocolSlot.INSPECTION.find(machine, null).inspectionStatus());
        assertEquals(0, machine.getEnergyTick());
        assertTrue(machine.inventory().getStackInSlot(0).isEmpty());
        assertTrue(ProtocolSlot.INSPECTION.find(machine, null).inspectionPendingItems().get(0).is(Items.IRON_INGOT));
        if (breakShell && progress == 1024) {
            when(source.getEnergyOffered(EU, SOUTH, 256)).thenReturn(0L);
            machine.structureFormedChanged(true);
            machine.tick();
            assertTrue(machine.inventory().getStackInSlot(0).is(Items.IRON_INGOT));
            assertEquals(0, ProtocolSlot.INSPECTION.find(machine, null).inspectionPendingItemCount());
        }
    }
}
