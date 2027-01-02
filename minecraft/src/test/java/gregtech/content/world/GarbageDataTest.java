package gregtech.content.world;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.testcompat.TestGameCompat.taggedWater;
import static net.minecraft.core.Direction.UP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.content.blockentity.inventory.EnderGarbageDumpBlockEntity;
import gregtech.content.blockentity.inventory.IsolatedGarbageDump;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GarbageDataTest {
    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private static final class Bin extends GarbageData {
        GarbageData reload() {
            var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            var saved = saveData(new CompoundTag(), lookup);
            assertEquals(Set.of("Items", "Fluids"), saved.getAllKeys());
            return GarbageData.load(saved, lookup);
        }
    }

    private void dumpTo(GarbageData data, GTFluidHandler target, long gameTime) {
        dumpTo(data, null, target, gameTime, () -> true);
    }

    private void dumpTo(
            GarbageData data, GTItemHandler items, GTFluidHandler target, long gameTime, BooleanSupplier attached) {
        var level = mock(ServerLevel.class);
        var dump = mock(IsolatedGarbageDump.class);
        when(dump.garbage()).thenReturn(data);
        var neighbor = mock(BlockEntity.class);
        var pos = BlockPos.ZERO;
        when(level.hasChunkAt(pos.above())).thenReturn(true);
        when(level.getBlockEntity(pos.above())).thenAnswer(call -> attached.getAsBoolean() ? dump : null);
        when(level.getBlockEntity(pos)).thenReturn(neighbor);
        when(level.getGameTime()).thenReturn(gameTime);
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities.when(() -> BlockCapabilities.itemHandler(neighbor, UP)).thenReturn(items);
            capabilities
                    .when(() -> BlockCapabilities.fluidHandler(neighbor, UP))
                    .thenReturn(target);
            EnderGarbageDumpBlockEntity.serverTick(level, pos.above(), Blocks.AIR.defaultBlockState(), dump);
        }
    }

    @Test
    void itemPushReservesOnlyTheOfferedStackAcrossAllDumps() {
        var data = new Bin();
        data.trash(new ItemStack(Items.IRON_INGOT, 64));
        data.trash(new ItemStack(Items.IRON_INGOT, 6));
        var sink = new GTItemStackHandler(1) {
            @Override
            protected void onContentsChanged(int slot) {
                assertEquals(6, data.viewItem(0).getCount());
                assertEquals(6, data.extractItem(0, 64, false).getCount());
                assertTrue(data.viewItem(0).isEmpty());
                data.trash(new ItemStack(Items.IRON_INGOT, 2));
            }

            @Override
            public int getSlotLimit(int slot) {
                return 3;
            }
        };
        dumpTo(data, sink, null, 0, () -> true);
        assertEquals(3, sink.getStackInSlot(0).getCount());
        assertEquals(63, data.reload().viewItem(0).getCount());
    }

    @Test
    void evictionDuringInsertionDoesNotDebitTheNextPile() {
        var data = new Bin();
        data.trash(new ItemStack(Items.IRON_INGOT, 4));
        data.trash(new ItemStack(Items.GOLD_INGOT, 5));
        for (int i = 2; i < GarbageData.MAX_ENTRIES; i++) {
            var entry = new ItemStack(Items.STONE);
            Mc.setCustomName(entry, Component.literal("test" + i));
            data.trash(entry);
        }
        var sink = new GTItemStackHandler(1) {
            @Override
            protected void onContentsChanged(int slot) {
                data.trash(new ItemStack(Items.DIAMOND));
                assertEquals(GarbageData.MAX_ENTRIES, data.entryCount());
                assertTrue(data.viewItem(0).is(Items.GOLD_INGOT));
            }
        };
        dumpTo(data, sink, null, 0, () -> true);
        assertEquals(4, sink.getStackInSlot(0).getCount());
        var reloaded = data.reload();
        assertTrue(reloaded.viewItem(0).is(Items.GOLD_INGOT));
        assertEquals(5, reloaded.viewItem(0).getCount());
        assertTrue(reloaded.viewItem(GarbageData.MAX_ENTRIES - 1).is(Items.DIAMOND));
    }

    @Test
    void dumpRemovedAfterFirstSlotSettlesThatSlotAndStopsBeforeFluids() {
        var data = new Bin();
        data.trash(new ItemStack(Items.IRON_INGOT, 8));
        var water = FluidAmount.of(Fluids.WATER, 500);
        data.trash(water);
        var attached = new AtomicBoolean(true);
        var sink = new GTItemStackHandler(2) {
            @Override
            protected void onContentsChanged(int slot) {
                attached.set(false);
            }

            @Override
            public int getSlotLimit(int slot) {
                return 3;
            }
        };
        var tank = new FluidTankGT(500);
        dumpTo(data, sink, tank, 0, attached::get);
        assertEquals(3, sink.getStackInSlot(0).getCount());
        assertTrue(sink.getStackInSlot(1).isEmpty());
        assertTrue(tank.getFluid().isEmpty());
        var reloaded = data.reload();
        assertEquals(5, reloaded.viewItem(0).getCount());
        assertEquals(water, reloaded.viewFluid(0));
    }

    @Test
    void itemReservationIsReleasedOnFailureAndCannotCrossPileBoundaries() {
        var data = new Bin();
        data.trash(new ItemStack(Items.IRON_INGOT, 8));
        data.trash(new ItemStack(Items.GOLD_INGOT, 5));
        assertThrows(
                IllegalArgumentException.class,
                () -> data.pushItem(8, offered -> {
                    assertTrue(data.extractItem(0, 8, false).isEmpty());
                    throw new IllegalArgumentException();
                }));
        assertThrows(IllegalStateException.class, () -> data.pushItem(4, offered -> 5));
        assertEquals(8, data.extractItem(0, 8, false).getCount());
        assertTrue(data.viewItem(0).is(Items.GOLD_INGOT));
    }

    @ParameterizedTest
    @ValueSource(ints = {1000, 125})
    void dumpChargesTheOriginalWaterPileWhenLavaIsAddedDuringFill(int capacity) {
        var data = new Bin();
        var water = FluidAmount.of(Fluids.WATER, 500);
        var lava = FluidAmount.of(Fluids.LAVA, 500);
        data.trash(water);
        var target = new FluidTankGT(capacity);
        target.setOnChanged(() -> {
            target.setOnChanged(() -> {});
            data.trash(lava);
        });

        dumpTo(data, target, 0);
        var first = List.of(target.getFluid(), data.viewFluid(0), data.viewFluid(1));
        dumpTo(data, target, 10);
        var second = List.of(target.getFluid(), data.viewFluid(0), data.viewFluid(1));
        var accepted = Math.min(500, capacity);
        var expected = accepted == 500
                ? List.of(water, lava, FluidAmount.EMPTY)
                : List.of(water.withAmount(accepted), water.minus(accepted), lava);
        assertEquals(List.of(expected, expected), List.of(first, second), "target and queue at t=0 and 10");

        var reloaded = data.reload();
        if (accepted < 500) assertEquals(water.minus(accepted), reloaded.drain(500, false));
        assertEquals(lava, reloaded.drain(500, false));
        assertEquals(0, reloaded.fluidCount());
    }

    @Test
    void dumpMergesIdenticalTrashAndEvictsTheOldestPileAtTheLimit() {
        var data = new Bin();
        var water = taggedWater("feed");
        data.trash(water);
        var target = new FluidTankGT(125).setOnChanged(() -> data.trash(water));
        dumpTo(data, target, 0);
        assertEquals(water.withAmount(125), target.getFluid());
        assertEquals(water.withAmount(875), data.viewFluid(0));
        assertEquals(1, data.fluidCount());

        for (int i = 0; i < GarbageData.MAX_ENTRIES; i++) data.trash(taggedWater("other" + i));
        var reloaded = data.reload();
        assertEquals(GarbageData.MAX_ENTRIES, reloaded.fluidCount());
        assertEquals(taggedWater("other0"), reloaded.viewFluid(0));
    }

    @Test
    void dumpOnlyExposesTheUnreservedRemainderDuringFill() {
        var data = new Bin();
        var water = FluidAmount.of(Fluids.WATER, 16_010);
        data.trash(water);
        var target = new FluidTankGT(125).setOnChanged(() -> {
            assertEquals(water.withAmount(10), data.viewFluid(0));
            assertEquals(water.withAmount(10), data.drain(500, false));
            assertTrue(data.drainAt(0, 500, false).isEmpty());
            data.trash(water.withAmount(20));
        });
        dumpTo(data, target, 0);
        assertEquals(water.withAmount(125), target.getFluid());
        assertEquals(water.withAmount(16_000 - 125 + 20), data.reload().viewFluid(0));
    }

    @Test
    void dumpDoesNotDebitTheNextPileIfTheBinEvictsTheSourceDuringFill() {
        var data = new Bin();
        for (int i = 0; i < GarbageData.MAX_ENTRIES; i++) data.trash(taggedWater("pile" + i));
        var newest = taggedWater("new");
        var target = new FluidTankGT(500).setOnChanged(() -> data.trash(newest));
        dumpTo(data, target, 0);
        assertEquals(taggedWater("pile0"), target.getFluid());
        assertEquals(GarbageData.MAX_ENTRIES, data.fluidCount());
        assertEquals(taggedWater("pile1"), data.viewFluid(0));
        assertEquals(newest, data.viewFluid(GarbageData.MAX_ENTRIES - 1));
    }

    @Test
    void dumpReleasesTheOfferWhenTheReceiverFails() {
        var fluids = mock(GTFluidHandler.class);
        var data = new Bin();
        var water = FluidAmount.of(Fluids.WATER, 500);
        data.trash(water);
        when(fluids.fill(water, EXECUTE))
                .thenThrow(new IllegalArgumentException())
                .thenReturn(501);
        assertThrows(IllegalArgumentException.class, () -> dumpTo(data, fluids, 0));
        assertThrows(IllegalStateException.class, () -> dumpTo(data, fluids, 10));
        assertEquals(water, data.drain(500, false));
    }
}
