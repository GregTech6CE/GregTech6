package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.bridge.capability.AdjacentCapabilityCache;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.block.machine.BoilerTankBlock;
import gregtech.content.block.misc.AdvancedCraftingTableBlock;
import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.blockentity.EnergyRelayBlockEntity;
import gregtech.content.blockentity.machine.BoilerTankBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import gregtech.content.world.GarbageData;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.BoilerSpec;
import gregtech.engine.machine.CrucibleSpec;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.util.GTItemDrops;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MachineContentLifecycleTest {
    @BeforeAll
    static void bootstrapRegistries() {
        MachineRuntimeTest.bootstrapRegistries();
    }

    private static BlockEntityType<?> validType() {
        var type = mock(BlockEntityType.class);
        when(type.isValid(any())).thenReturn(true);
        return type;
    }

    private static final class Table extends AdvancedCraftingTableBlockEntity {
        Table() {
            super(validType(), BlockPos.ZERO, mock(BlockState.class));
        }

        void reload() {
            var tag = new CompoundTag();
            tag.putInt("Modes", 3);
            loadDataAndAttachments(tag, null);
        }
    }

    private static ServerLevel attach(MachineBlockEntity machine) {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(machine);
        machine.seal();
        machine.setLevel(level);
        machine.onLoad();
        return level;
    }

    @Test
    void boilerPlungerWaitsForSteamDeliveryAndCannotEmptyASuspendedTank() {
        var state = mock(BlockState.class);
        var block = mock(BoilerTankBlock.class);
        when(state.getBlock()).thenReturn(block);
        when(block.spec()).thenReturn(new BoilerSpec("test", null, false, 8, 1, "Test"));
        var above = mock(BlockEntity.class);
        when(above.getBlockPos()).thenReturn(BlockPos.ZERO.above());
        var receiver = mock(GTFluidHandler.class);
        @SuppressWarnings("unchecked")
        AdjacentCapabilityCache<GTFluidHandler> cache = mock(AdjacentCapabilityCache.class);
        when(cache.get(above, Direction.DOWN)).thenReturn(receiver);
        BoilerTankBlockEntity boiler;
        try (var caches = mockStatic(AdjacentCapabilityCache.class)) {
            caches.when(() -> AdjacentCapabilityCache.fluids(any())).thenReturn(cache);
            boiler = new BoilerTankBlockEntity(validType(), BlockPos.ZERO, state);
        }
        var level = attach(boiler);
        when(level.hasChunkAt(BlockPos.ZERO.above())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.above())).thenReturn(above);
        long half = boiler.steamTank().capacity() / 2;
        boiler.steamTank().setFluid(FluidAmount.of(Fluids.WATER, half + 8));
        boiler.waterTank().setFluid(FluidAmount.of(Fluids.WATER, 500));
        var player = mock(Player.class);
        var plunger = new ItemStack(Items.STICK);
        when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(plunger);
        Supplier<InteractionResult> use = () -> boiler.onBlockActivated(state, player, InteractionHand.MAIN_HAND, null);
        try (var tools = mockStatic(GTToolHelper.class);
                var garbage = mockStatic(GarbageData.class)) {
            var pool = new GarbageData();
            garbage.when(() -> GarbageData.get(level)).thenReturn(pool);
            tools.when(() -> GTToolHelper.matchesTool(plunger, GTToolType.PLUNGER))
                    .thenReturn(true);
            when(receiver.fill(any(), any(), any())).thenCallRealMethod();
            when(receiver.fill(any(), any())).thenAnswer(call -> {
                assertEquals(InteractionResult.PASS, use.get());
                return 8;
            });
            boiler.tick();
            assertEquals(half, boiler.steamTank().getAmount());
            boiler.onChunkUnloaded();
            assertEquals(InteractionResult.PASS, use.get());
            assertEquals(half, boiler.steamTank().getAmount());
            assertEquals(500, boiler.waterTank().getAmount());
            assertEquals(0, pool.fluidCount());
            boiler.onLoad();
            assertEquals(InteractionResult.CONSUME, use.get());
            tools.verify(() -> GTToolHelper.damageForToolClickReturn(plunger, 100L, player, EquipmentSlot.MAINHAND));
            assertTrue(boiler.waterTank().isEmpty());
            assertEquals(half, boiler.steamTank().getAmount());
            assertEquals(500, pool.viewFluid(0).amount());
            assertEquals(InteractionResult.CONSUME, use.get());
            assertTrue(boiler.steamTank().isEmpty());
            assertEquals(half + 500, pool.viewFluid(0).amount());
        }
    }

    @Test
    void relayChecksTheLiveFaceForBothNativeAndGtEnergy() {
        var relay = new EnergyRelayBlockEntity(validType(), BlockPos.ZERO, mock(BlockState.class)) {
            boolean open = true;

            @Override
            protected boolean supportsEnergy() {
                return true;
            }

            @Override
            protected boolean exposes(Direction side) {
                return open && side == Direction.UP;
            }

            @Override
            protected Target target(Direction side) {
                return new Target(BlockPos.ZERO.below(), Direction.UP);
            }
        };
        var level = attach(relay);
        var neighbor = mock(BlockEntity.class, withSettings().extraInterfaces(EnergyBlock.class));
        var gt = (EnergyBlock) neighbor;
        var fe = mock(GTEnergyStorage.class);
        when(level.hasChunkAt(BlockPos.ZERO.below())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.below())).thenReturn(neighbor);
        when(gt.getEnergyStored(EnergyType.EU, Direction.UP)).thenReturn(32L);
        when(gt.doEnergyInjection(EnergyType.EU, Direction.UP, 8, 1, true)).thenReturn(1L);
        when(fe.getEnergyStored()).thenReturn(64);
        when(fe.receiveEnergy(8, false)).thenReturn(8);
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.energyStorage(neighbor, Direction.UP))
                    .thenReturn(fe);
            var held = relay.resolveEnergyCapability(Direction.UP);
            assertEquals(64, held.getEnergyStored());
            assertEquals(32, relay.getEnergyStored(EnergyType.EU, Direction.UP));
            relay.open = false;
            assertNull(relay.resolveEnergyCapability(Direction.UP));
            assertEquals(0, held.receiveEnergy(8, false));
            assertEquals(0, relay.doEnergyInjection(EnergyType.EU, Direction.UP, 8, 1, true));
            assertEquals(0, relay.getEnergyStored(EnergyType.EU, Direction.UP));
            relay.open = true;
            relay.onChunkUnloaded();
            assertEquals(0, held.getEnergyStored());
            assertEquals(0, relay.getEnergyStored(EnergyType.EU, Direction.UP));
            relay.onLoad();
            assertEquals(8, held.receiveEnergy(8, false));
            assertEquals(1, relay.doEnergyInjection(EnergyType.EU, Direction.UP, 8, 1, true));
            when(level.getBlockEntity(BlockPos.ZERO.below()))
                    .thenReturn(neighbor)
                    .thenReturn(null);
            assertEquals(0, relay.doEnergyInjection(EnergyType.EU, Direction.UP, 8, 1, true));
            when(level.getBlockEntity(BlockPos.ZERO.below())).thenReturn(neighbor);
            capabilities
                    .when(() -> BlockCapabilities.energyStorage(neighbor, Direction.UP))
                    .thenAnswer(call -> {
                        relay.open = false;
                        return fe;
                    });
            assertEquals(0, held.receiveEnergy(8, false));
            verify(fe).receiveEnergy(8, false);
            verify(gt).doEnergyInjection(EnergyType.EU, Direction.UP, 8, 1, true);
        }
    }

    @Test
    void tableReloadPublishesOnlyTheRestoredAutomationView() {
        var table = mock(Table.class, withSettings().useConstructor().defaultAnswer(CALLS_REAL_METHODS));
        attach(table);
        var held = table.resolveItemCapability(Direction.UP);
        assertTrue(held.getSlots() > 1);
        clearInvocations(table);
        doAnswer(call -> {
                    var fresh = table.resolveItemCapability(Direction.UP);
                    assertNotNull(fresh);
                    assertEquals(1, fresh.getSlots());
                    return null;
                })
                .when(table)
                .invalidateBlockCapabilities();
        table.reload();
        verify(table).invalidateBlockCapabilities();
        assertEquals(0, held.getSlots());
    }

    @Test
    void tableReplacementClosesRetainedPortsAndEmptiesAllSlotsBeforeSpawning() {
        var table = new Table();
        table.items().setStackInSlot(0, new ItemStack(Items.APPLE, 2));
        table.items().setStackInSlot(31, new ItemStack(Items.STICK));
        table.items().setStackInSlot(32, new ItemStack(Items.STICK));
        table.items().setStackInSlot(33, new ItemStack(Items.IRON_INGOT, 3));
        var level = attach(table);
        var held = table.resolveItemCapability(Direction.UP);
        assertEquals(3, held.extractItem(0, 3, true).getCount());
        var block = mock(AdvancedCraftingTableBlock.class);
        var state = table.getBlockState();
        var air = Blocks.AIR.defaultBlockState();
        doCallRealMethod().when(block).onRemove(state, level, BlockPos.ZERO, air, false);
        var counts = new ArrayList<Integer>();
        try (var drops = mockStatic(GTItemDrops.class)) {
            drops.when(() -> GTItemDrops.dropItemStack(eq(level), eq(0.5), eq(0.5), eq(0.5), any()))
                    .thenAnswer(call -> {
                        assertNull(table.resolveItemCapability(Direction.UP));
                        assertEquals(0, held.getSlots());
                        assertTrue(held.extractItem(0, 3, false).isEmpty());
                        for (int i = 0; i < table.items().getSlots(); i++)
                            assertTrue(table.items().getStackInSlot(i).isEmpty());
                        counts.add(call.<ItemStack>getArgument(4).getCount());
                        table.dropContents();
                        return null;
                    });
            block.onRemove(state, level, BlockPos.ZERO, air, false);
        }
        assertEquals(List.of(2, 3), counts);
    }

    @Test
    void crucibleHeatTransfersRequireALiveServerHostForWrites() {
        var crucible = new SmeltingCrucibleBlockEntity(
                validType(), BlockPos.ZERO, mock(BlockState.class), mock(CrucibleSpec.class)) {};
        assertEquals(8, crucible.insertHeat(8, true));
        assertEquals(0, crucible.insertHeat(8, false));
        var level = attach(crucible);
        assertEquals(8, crucible.insertHeat(8, false));
        assertEquals(-4, crucible.insertHeat(-4, true));
        assertEquals(8, crucible.heatStored());
        assertEquals(4, crucible.extractHeat(4, false));
        crucible.onChunkUnloaded();
        assertEquals(0, crucible.insertHeat(8, true));
        assertEquals(0, crucible.extractHeat(4, false));
        crucible.onLoad();
        assertEquals(-2, crucible.extractHeat(-2, false));
        var replacement = mock(BlockEntity.class);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(replacement);
        assertEquals(0, crucible.extractHeat(6, false));
        assertEquals(0, crucible.insertHeat(3, false));
        assertEquals(6, crucible.heatStored());
    }
}
