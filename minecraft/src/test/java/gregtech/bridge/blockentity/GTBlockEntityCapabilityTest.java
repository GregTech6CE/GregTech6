package gregtech.bridge.blockentity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.bridge.energy.EnergyAdapters;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.bridge.fluid.FluidAdapters;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.bridge.inventory.ItemHandlerAdapters;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
//? if >=1.21.1 {
/*import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
//?}

/** Unit tests for declarative capability hosting and invalidation on {@link GTBlockEntity}. */
class GTBlockEntityCapabilityTest {

    @Test
    void fluidSourceIdentitySurvivesRewrappingButNotCapabilityReplacement() {
        var provider = mock(IFluidHandler.class);
        var source = FluidAdapters.fromNative(provider);
        assertTrue(FluidAdapters.sameHandler(source, FluidAdapters.fromNative(provider)));
        assertFalse(FluidAdapters.sameHandler(source, FluidAdapters.fromNative(mock(IFluidHandler.class))));
        assertFalse(FluidAdapters.sameHandler(source, null));
    }

    private static final Direction[] ALL_SLOTS = {
        Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, null
    };

    private static final class DefaultBlockEntity extends GTBlockEntity {
        DefaultBlockEntity(BlockPos pos) {
            super(null, pos, null);
        }

//? if >=1.21.1 {
        /*@Override
        public boolean isValidBlockState(BlockState state) {
            return true;
        }
*///?}
    }

    private static class StubCapabilityBlockEntity extends GTBlockEntity {
        final Map<Direction, GTItemHandler> items = new HashMap<>();
        final Map<Direction, GTFluidHandler> fluids = new HashMap<>();
        final Map<Direction, GTEnergyStorage> energies = new HashMap<>();

        final Map<Direction, AtomicInteger> itemCalls = new HashMap<>();
        final Map<Direction, AtomicInteger> fluidCalls = new HashMap<>();
        final Map<Direction, AtomicInteger> energyCalls = new HashMap<>();

        StubCapabilityBlockEntity(BlockPos pos) {
            super(null, pos, null);
        }

//? if >=1.21.1 {
        /*@Override
        public boolean isValidBlockState(BlockState state) {
            return true;
        }
*///?}

        @Override
        @Nullable
        protected GTItemHandler getItemCapability(@Nullable Direction side) {
            itemCalls.computeIfAbsent(side, k -> new AtomicInteger()).incrementAndGet();
            return items.get(side);
        }

        @Override
        @Nullable
        protected GTFluidHandler getFluidCapability(@Nullable Direction side) {
            fluidCalls.computeIfAbsent(side, k -> new AtomicInteger()).incrementAndGet();
            return fluids.get(side);
        }

        @Override
        @Nullable
        protected GTEnergyStorage getEnergyCapability(@Nullable Direction side) {
            energyCalls.computeIfAbsent(side, k -> new AtomicInteger()).incrementAndGet();
            return energies.get(side);
        }

        int itemCallCount(@Nullable Direction side) {
            AtomicInteger count = itemCalls.get(side);
            return count == null ? 0 : count.get();
        }

        int fluidCallCount(@Nullable Direction side) {
            AtomicInteger count = fluidCalls.get(side);
            return count == null ? 0 : count.get();
        }

        int energyCallCount(@Nullable Direction side) {
            AtomicInteger count = energyCalls.get(side);
            return count == null ? 0 : count.get();
        }
    }

    private static void populateAllSlots(StubCapabilityBlockEntity be) {
        for (Direction side : ALL_SLOTS) {
            be.items.put(side, mock(GTItemHandler.class));
            be.fluids.put(side, mock(GTFluidHandler.class));
            be.energies.put(side, mock(GTEnergyStorage.class));
        }
    }

    @Test
    void defaultsReturnNullAcrossAllSidesAndNullSide() {
        DefaultBlockEntity be = new DefaultBlockEntity(new BlockPos(1, 64, 1));
        for (Direction side : ALL_SLOTS) {
            assertNull(be.resolveItemCapability(side));
            assertNull(be.resolveGTFluidCapability(side));
            assertNull(be.resolveFluidCapability(side));
            assertNull(be.resolveEnergyCapability(side));
//? if <1.21.1 {
            assertFalse(be.cachedItemCapability(side).isPresent());
            assertFalse(be.cachedFluidCapability(side).isPresent());
            assertFalse(be.cachedEnergyCapability(side).isPresent());
//?}
        }
    }

    @Test
    void sideRoutingIsolatesAllSixDirectionsAndUnsidedNull() {
        StubCapabilityBlockEntity be = new StubCapabilityBlockEntity(new BlockPos(2, 64, 2));
        populateAllSlots(be);

        for (Direction side : ALL_SLOTS) {
            GTItemHandler expectedItem = be.items.get(side);
            GTFluidHandler expectedFluid = be.fluids.get(side);
            GTEnergyStorage expectedEnergy = be.energies.get(side);

            assertSame(expectedItem, ItemHandlerAdapters.fromNative(be.resolveItemCapability(side)));
            assertSame(expectedFluid, be.resolveGTFluidCapability(side));
            assertSame(expectedFluid, FluidAdapters.fromNative(be.resolveFluidCapability(side)));
            assertSame(expectedEnergy, EnergyAdapters.fromNative(be.resolveEnergyCapability(side)));

            for (Direction other : ALL_SLOTS) {
                if (other == side) continue;
                assertNotSame(expectedItem, ItemHandlerAdapters.fromNative(be.resolveItemCapability(other)));
                assertNotSame(expectedFluid, be.resolveGTFluidCapability(other));
                assertNotSame(expectedFluid, FluidAdapters.fromNative(be.resolveFluidCapability(other)));
                assertNotSame(expectedEnergy, EnergyAdapters.fromNative(be.resolveEnergyCapability(other)));
            }

//? if <1.21.1 {
            assertSame(
                    expectedItem,
                    ItemHandlerAdapters.fromNative(be.cachedItemCapability(side).orElseThrow(AssertionError::new)));
            assertSame(
                    expectedFluid,
                    FluidAdapters.fromNative(be.cachedFluidCapability(side).orElseThrow(AssertionError::new)));
            assertSame(
                    expectedEnergy,
                    EnergyAdapters.fromNative(be.cachedEnergyCapability(side).orElseThrow(AssertionError::new)));
//?}
        }
    }

    @Test
    void setRemovedSuppressesAllResolvedCapabilities() {
        StubCapabilityBlockEntity be = new StubCapabilityBlockEntity(new BlockPos(3, 64, 3));
        populateAllSlots(be);

//? if <1.21.1 {
        List<LazyOptional<?>> cached = new ArrayList<>();
        for (Direction side : ALL_SLOTS) {
            LazyOptional<IItemHandler> item = be.cachedItemCapability(side);
            LazyOptional<IFluidHandler> fluid = be.cachedFluidCapability(side);
            LazyOptional<IEnergyStorage> energy = be.cachedEnergyCapability(side);
            assertTrue(item.isPresent());
            assertTrue(fluid.isPresent());
            assertTrue(energy.isPresent());
            cached.add(item);
            cached.add(fluid);
            cached.add(energy);
        }
//?}

        be.setRemoved();

        for (Direction side : ALL_SLOTS) {
            assertNull(be.resolveItemCapability(side));
            assertNull(be.resolveGTFluidCapability(side));
            assertNull(be.resolveFluidCapability(side));
            assertNull(be.resolveEnergyCapability(side));
//? if <1.21.1 {
            assertFalse(be.cachedItemCapability(side).isPresent());
            assertFalse(be.cachedFluidCapability(side).isPresent());
            assertFalse(be.cachedEnergyCapability(side).isPresent());
//?}
        }
//? if <1.21.1 {
        for (LazyOptional<?> previous : cached) {
            assertFalse(previous.isPresent());
        }
//?}
    }

//? if <1.21.1 {
    @Test
    void forgeCachesLazyOptionalIdentityAcrossAllSevenSlots() {
        StubCapabilityBlockEntity be = new StubCapabilityBlockEntity(new BlockPos(4, 64, 4));
        populateAllSlots(be);

        for (Direction side : ALL_SLOTS) {
            LazyOptional<IItemHandler> item1 = be.cachedItemCapability(side);
            LazyOptional<IItemHandler> item2 = be.cachedItemCapability(side);
            assertTrue(item1.isPresent());
            assertSame(item1, item2);
            assertEquals(1, be.itemCallCount(side));

            LazyOptional<IFluidHandler> fluid1 = be.cachedFluidCapability(side);
            LazyOptional<IFluidHandler> fluid2 = be.cachedFluidCapability(side);
            assertTrue(fluid1.isPresent());
            assertSame(fluid1, fluid2);
            assertEquals(1, be.fluidCallCount(side));

            LazyOptional<IEnergyStorage> energy1 = be.cachedEnergyCapability(side);
            LazyOptional<IEnergyStorage> energy2 = be.cachedEnergyCapability(side);
            assertTrue(energy1.isPresent());
            assertSame(energy1, energy2);
            assertEquals(1, be.energyCallCount(side));
        }
    }

    @Test
    void forgeDoesNotCacheNullHookReturnAndPicksUpLaterAppearance() {
        StubCapabilityBlockEntity be = new StubCapabilityBlockEntity(new BlockPos(5, 64, 5));

        assertFalse(be.cachedItemCapability(Direction.NORTH).isPresent());
        assertFalse(be.cachedFluidCapability(null).isPresent());
        assertFalse(be.cachedEnergyCapability(Direction.SOUTH).isPresent());

        GTItemHandler item = mock(GTItemHandler.class);
        GTFluidHandler fluid = mock(GTFluidHandler.class);
        GTEnergyStorage energy = mock(GTEnergyStorage.class);
        be.items.put(Direction.NORTH, item);
        be.fluids.put(null, fluid);
        be.energies.put(Direction.SOUTH, energy);

        LazyOptional<IItemHandler> itemCap = be.cachedItemCapability(Direction.NORTH);
        LazyOptional<IFluidHandler> fluidCap = be.cachedFluidCapability(null);
        LazyOptional<IEnergyStorage> energyCap = be.cachedEnergyCapability(Direction.SOUTH);

        assertTrue(itemCap.isPresent());
        assertSame(item, ItemHandlerAdapters.fromNative(itemCap.orElseThrow(AssertionError::new)));
        assertSame(itemCap, be.cachedItemCapability(Direction.NORTH));

        assertTrue(fluidCap.isPresent());
        assertSame(fluid, FluidAdapters.fromNative(fluidCap.orElseThrow(AssertionError::new)));
        assertSame(fluidCap, be.cachedFluidCapability(null));

        assertTrue(energyCap.isPresent());
        assertSame(energy, EnergyAdapters.fromNative(energyCap.orElseThrow(AssertionError::new)));
        assertSame(energyCap, be.cachedEnergyCapability(Direction.SOUTH));
    }

    @Test
    void invalidateBlockCapabilitiesInvalidatesAllAndLazilyRecreatesOnForge() {
        StubCapabilityBlockEntity be = new StubCapabilityBlockEntity(new BlockPos(6, 64, 6));
        populateAllSlots(be);

        LazyOptional<IItemHandler> eastItem = be.cachedItemCapability(Direction.EAST);
        LazyOptional<IFluidHandler> eastFluid = be.cachedFluidCapability(Direction.EAST);
        LazyOptional<IEnergyStorage> eastEnergy = be.cachedEnergyCapability(Direction.EAST);
        LazyOptional<IItemHandler> nullItem = be.cachedItemCapability(null);
        LazyOptional<IFluidHandler> nullFluid = be.cachedFluidCapability(null);
        LazyOptional<IEnergyStorage> nullEnergy = be.cachedEnergyCapability(null);

        AtomicInteger listenerCalls = new AtomicInteger();
        eastItem.addListener(opt -> listenerCalls.incrementAndGet());
        eastFluid.addListener(opt -> listenerCalls.incrementAndGet());
        eastEnergy.addListener(opt -> listenerCalls.incrementAndGet());
        nullItem.addListener(opt -> listenerCalls.incrementAndGet());
        nullFluid.addListener(opt -> listenerCalls.incrementAndGet());
        nullEnergy.addListener(opt -> listenerCalls.incrementAndGet());

        GTItemHandler newEastItem = mock(GTItemHandler.class);
        GTFluidHandler newEastFluid = mock(GTFluidHandler.class);
        GTEnergyStorage newEastEnergy = mock(GTEnergyStorage.class);
        GTItemHandler newNullItem = mock(GTItemHandler.class);
        GTFluidHandler newNullFluid = mock(GTFluidHandler.class);
        GTEnergyStorage newNullEnergy = mock(GTEnergyStorage.class);
        be.items.put(Direction.EAST, newEastItem);
        be.fluids.put(Direction.EAST, newEastFluid);
        be.energies.put(Direction.EAST, newEastEnergy);
        be.items.put(null, newNullItem);
        be.fluids.put(null, newNullFluid);
        be.energies.put(null, newNullEnergy);

        be.invalidateBlockCapabilities();

        assertEquals(6, listenerCalls.get());
        assertFalse(eastItem.isPresent());
        assertFalse(eastFluid.isPresent());
        assertFalse(eastEnergy.isPresent());
        assertFalse(nullItem.isPresent());
        assertFalse(nullFluid.isPresent());
        assertFalse(nullEnergy.isPresent());

        LazyOptional<IItemHandler> recreatedEastItem = be.cachedItemCapability(Direction.EAST);
        LazyOptional<IFluidHandler> recreatedEastFluid = be.cachedFluidCapability(Direction.EAST);
        LazyOptional<IEnergyStorage> recreatedEastEnergy = be.cachedEnergyCapability(Direction.EAST);
        LazyOptional<IItemHandler> recreatedNullItem = be.cachedItemCapability(null);
        LazyOptional<IFluidHandler> recreatedNullFluid = be.cachedFluidCapability(null);
        LazyOptional<IEnergyStorage> recreatedNullEnergy = be.cachedEnergyCapability(null);

        assertNotSame(eastItem, recreatedEastItem);
        assertNotSame(eastFluid, recreatedEastFluid);
        assertNotSame(eastEnergy, recreatedEastEnergy);
        assertNotSame(nullItem, recreatedNullItem);
        assertNotSame(nullFluid, recreatedNullFluid);
        assertNotSame(nullEnergy, recreatedNullEnergy);

        assertSame(newEastItem, ItemHandlerAdapters.fromNative(recreatedEastItem.orElseThrow(AssertionError::new)));
        assertSame(newEastFluid, FluidAdapters.fromNative(recreatedEastFluid.orElseThrow(AssertionError::new)));
        assertSame(newEastEnergy, EnergyAdapters.fromNative(recreatedEastEnergy.orElseThrow(AssertionError::new)));
        assertSame(newNullItem, ItemHandlerAdapters.fromNative(recreatedNullItem.orElseThrow(AssertionError::new)));
        assertSame(newNullFluid, FluidAdapters.fromNative(recreatedNullFluid.orElseThrow(AssertionError::new)));
        assertSame(newNullEnergy, EnergyAdapters.fromNative(recreatedNullEnergy.orElseThrow(AssertionError::new)));
        assertEquals(2, be.itemCallCount(Direction.EAST));
        assertEquals(2, be.fluidCallCount(null));
    }

    @Test
    void invalidateBlockCapabilityOnlyInvalidatesTargetSideOnForge() {
        StubCapabilityBlockEntity be = new StubCapabilityBlockEntity(new BlockPos(7, 64, 7));
        populateAllSlots(be);

        LazyOptional<IItemHandler> northItem = be.cachedItemCapability(Direction.NORTH);
        LazyOptional<IFluidHandler> northFluid = be.cachedFluidCapability(Direction.NORTH);
        LazyOptional<IEnergyStorage> northEnergy = be.cachedEnergyCapability(Direction.NORTH);

        LazyOptional<IItemHandler> southItem = be.cachedItemCapability(Direction.SOUTH);
        LazyOptional<IFluidHandler> southFluid = be.cachedFluidCapability(Direction.SOUTH);
        LazyOptional<IEnergyStorage> southEnergy = be.cachedEnergyCapability(Direction.SOUTH);

        LazyOptional<IItemHandler> nullItem = be.cachedItemCapability(null);
        LazyOptional<IFluidHandler> nullFluid = be.cachedFluidCapability(null);
        LazyOptional<IEnergyStorage> nullEnergy = be.cachedEnergyCapability(null);

        AtomicInteger northListeners = new AtomicInteger();
        AtomicInteger southListeners = new AtomicInteger();
        AtomicInteger nullListeners = new AtomicInteger();
        northItem.addListener(opt -> northListeners.incrementAndGet());
        northFluid.addListener(opt -> northListeners.incrementAndGet());
        northEnergy.addListener(opt -> northListeners.incrementAndGet());
        southItem.addListener(opt -> southListeners.incrementAndGet());
        southFluid.addListener(opt -> southListeners.incrementAndGet());
        southEnergy.addListener(opt -> southListeners.incrementAndGet());
        nullItem.addListener(opt -> nullListeners.incrementAndGet());
        nullFluid.addListener(opt -> nullListeners.incrementAndGet());
        nullEnergy.addListener(opt -> nullListeners.incrementAndGet());

        GTItemHandler updatedNorthItem = mock(GTItemHandler.class);
        be.items.put(Direction.NORTH, updatedNorthItem);

        be.invalidateBlockCapability(Direction.NORTH);

        assertEquals(3, northListeners.get());
        assertEquals(0, southListeners.get());
        assertEquals(0, nullListeners.get());
        assertFalse(northItem.isPresent());
        assertFalse(northFluid.isPresent());
        assertFalse(northEnergy.isPresent());

        assertSame(southItem, be.cachedItemCapability(Direction.SOUTH));
        assertSame(southFluid, be.cachedFluidCapability(Direction.SOUTH));
        assertSame(southEnergy, be.cachedEnergyCapability(Direction.SOUTH));
        assertSame(nullItem, be.cachedItemCapability(null));
        assertSame(nullFluid, be.cachedFluidCapability(null));
        assertSame(nullEnergy, be.cachedEnergyCapability(null));

        LazyOptional<IItemHandler> recreatedNorthItem = be.cachedItemCapability(Direction.NORTH);
        assertNotSame(northItem, recreatedNorthItem);
        assertSame(updatedNorthItem, ItemHandlerAdapters.fromNative(recreatedNorthItem.orElseThrow(AssertionError::new)));

        GTItemHandler updatedNullItem = mock(GTItemHandler.class);
        be.items.put(null, updatedNullItem);
        be.invalidateBlockCapability(null);

        assertEquals(3, nullListeners.get());
        assertEquals(0, southListeners.get());
        assertFalse(nullItem.isPresent());
        assertFalse(nullFluid.isPresent());
        assertFalse(nullEnergy.isPresent());
        assertSame(recreatedNorthItem, be.cachedItemCapability(Direction.NORTH));
        assertSame(southItem, be.cachedItemCapability(Direction.SOUTH));
        assertSame(
                updatedNullItem,
                ItemHandlerAdapters.fromNative(be.cachedItemCapability(null).orElseThrow(AssertionError::new)));
    }

    @Test
    void invalidateCapsDisablesCachingUntilReviveCapsOnForge() {
        StubCapabilityBlockEntity be = new StubCapabilityBlockEntity(new BlockPos(8, 64, 8));
        populateAllSlots(be);

        LazyOptional<IItemHandler> itemBefore = be.cachedItemCapability(Direction.UP);
        LazyOptional<IFluidHandler> fluidBefore = be.cachedFluidCapability(Direction.UP);
        LazyOptional<IEnergyStorage> energyBefore = be.cachedEnergyCapability(Direction.UP);
        assertEquals(1, be.itemCallCount(Direction.UP));
        assertEquals(1, be.fluidCallCount(Direction.UP));
        assertEquals(1, be.energyCallCount(Direction.UP));

        be.onChunkUnloaded();

        assertFalse(itemBefore.isPresent());
        assertFalse(fluidBefore.isPresent());
        assertFalse(energyBefore.isPresent());

        assertFalse(be.cachedItemCapability(Direction.UP).isPresent());
        assertFalse(be.cachedFluidCapability(Direction.UP).isPresent());
        assertFalse(be.cachedEnergyCapability(Direction.UP).isPresent());
        assertEquals(1, be.itemCallCount(Direction.UP));
        assertEquals(1, be.fluidCallCount(Direction.UP));
        assertEquals(1, be.energyCallCount(Direction.UP));

        be.reviveBlockCapabilities();

        LazyOptional<IItemHandler> itemAfter = be.cachedItemCapability(Direction.UP);
        LazyOptional<IFluidHandler> fluidAfter = be.cachedFluidCapability(Direction.UP);
        LazyOptional<IEnergyStorage> energyAfter = be.cachedEnergyCapability(Direction.UP);
        assertTrue(itemAfter.isPresent());
        assertTrue(fluidAfter.isPresent());
        assertTrue(energyAfter.isPresent());
        assertNotSame(itemBefore, itemAfter);
        assertSame(itemAfter, be.cachedItemCapability(Direction.UP));
        assertEquals(2, be.itemCallCount(Direction.UP));
        assertEquals(2, be.fluidCallCount(Direction.UP));
        assertEquals(2, be.energyCallCount(Direction.UP));
    }

    @Test
    void reentrantListenerDuringInvalidateBlockCapabilitiesGetsFreshHandler() {
        StubCapabilityBlockEntity be = new StubCapabilityBlockEntity(new BlockPos(9, 64, 9));
        GTItemHandler first = mock(GTItemHandler.class);
        GTItemHandler second = mock(GTItemHandler.class);
        be.items.put(Direction.EAST, first);

        LazyOptional<IItemHandler> oldCap = be.cachedItemCapability(Direction.EAST);
        AtomicReference<LazyOptional<IItemHandler>> fromListener = new AtomicReference<>();
        oldCap.addListener(opt -> fromListener.set(be.cachedItemCapability(Direction.EAST)));

        be.items.put(Direction.EAST, second);
        be.invalidateBlockCapabilities();

        LazyOptional<IItemHandler> observed = fromListener.get();
        assertTrue(observed != null && observed.isPresent());
        assertNotSame(oldCap, observed);
        assertSame(second, ItemHandlerAdapters.fromNative(observed.orElseThrow(AssertionError::new)));
        assertSame(observed, be.cachedItemCapability(Direction.EAST));
    }

    @Test
    void reentrantListenerDuringInvalidateCapsGetsEmptyWithoutRepopulating() {
        StubCapabilityBlockEntity be = new StubCapabilityBlockEntity(new BlockPos(10, 64, 10));
        be.items.put(Direction.EAST, mock(GTItemHandler.class));

        LazyOptional<IItemHandler> oldCap = be.cachedItemCapability(Direction.EAST);
        int callsBefore = be.itemCallCount(Direction.EAST);
        AtomicReference<LazyOptional<IItemHandler>> fromListener = new AtomicReference<>();
        oldCap.addListener(opt -> fromListener.set(be.cachedItemCapability(Direction.EAST)));

        be.invalidateCaps();

        LazyOptional<IItemHandler> observed = fromListener.get();
        assertTrue(observed != null && !observed.isPresent());
        assertEquals(callsBefore, be.itemCallCount(Direction.EAST));
        assertFalse(be.cachedItemCapability(Direction.EAST).isPresent());
        assertEquals(callsBefore, be.itemCallCount(Direction.EAST));
    }
//?}

//? if >=1.21.1 {
    /*@Test
    void neoForgeResolvesDirectlyWithoutCachingStaleHandler() {
        StubCapabilityBlockEntity be = new StubCapabilityBlockEntity(new BlockPos(11, 64, 11));
        GTItemHandler item1 = mock(GTItemHandler.class);
        GTItemHandler item2 = mock(GTItemHandler.class);
        GTItemHandler item3 = mock(GTItemHandler.class);
        GTFluidHandler fluid1 = mock(GTFluidHandler.class);
        GTFluidHandler fluid2 = mock(GTFluidHandler.class);
        GTEnergyStorage energy1 = mock(GTEnergyStorage.class);
        GTEnergyStorage energy2 = mock(GTEnergyStorage.class);

        be.items.put(Direction.WEST, item1);
        be.fluids.put(Direction.WEST, fluid1);
        be.energies.put(Direction.WEST, energy1);
        assertSame(item1, ItemHandlerAdapters.fromNative(be.resolveItemCapability(Direction.WEST)));
        assertSame(fluid1, be.resolveGTFluidCapability(Direction.WEST));
        assertSame(fluid1, FluidAdapters.fromNative(be.resolveFluidCapability(Direction.WEST)));
        assertSame(energy1, EnergyAdapters.fromNative(be.resolveEnergyCapability(Direction.WEST)));

        be.items.put(Direction.WEST, item2);
        be.fluids.put(Direction.WEST, fluid2);
        be.energies.put(Direction.WEST, energy2);
        assertSame(item2, ItemHandlerAdapters.fromNative(be.resolveItemCapability(Direction.WEST)));
        assertSame(fluid2, be.resolveGTFluidCapability(Direction.WEST));
        assertSame(fluid2, FluidAdapters.fromNative(be.resolveFluidCapability(Direction.WEST)));
        assertSame(energy2, EnergyAdapters.fromNative(be.resolveEnergyCapability(Direction.WEST)));

        be.items.remove(Direction.WEST);
        be.fluids.remove(Direction.WEST);
        be.energies.remove(Direction.WEST);
        assertNull(be.resolveItemCapability(Direction.WEST));
        assertNull(be.resolveGTFluidCapability(Direction.WEST));
        assertNull(be.resolveFluidCapability(Direction.WEST));
        assertNull(be.resolveEnergyCapability(Direction.WEST));

        be.items.put(Direction.WEST, item3);
        assertSame(item3, ItemHandlerAdapters.fromNative(be.resolveItemCapability(Direction.WEST)));
    }

    @Test
    void neoForgeInvalidateBlockCapabilitiesDelegatesToLevel() {
        BlockPos pos = new BlockPos(12, 64, 12);
        DefaultBlockEntity be = new DefaultBlockEntity(pos);

        // Safe no-ops while level is null.
        be.invalidateBlockCapabilities();
        be.invalidateBlockCapability(Direction.UP);

        Level level = mock(Level.class);
        be.setLevel(level);
        be.invalidateBlockCapabilities();
        be.invalidateBlockCapability(Direction.UP);

        verify(level, times(2)).invalidateCapabilities(pos);
    }
*///?}

    @Test
    void energyAdaptersRoundTripAndDelegateSymmetrically() {
        assertNull(EnergyAdapters.toNative(null));
        assertNull(EnergyAdapters.fromNative(null));

        GTEnergyStorage gt = mock(GTEnergyStorage.class);
        when(gt.receiveEnergy(100, true)).thenReturn(40);
        when(gt.extractEnergy(50, false)).thenReturn(20);
        when(gt.getEnergyStored()).thenReturn(300);
        when(gt.getMaxEnergyStored()).thenReturn(1000);
        when(gt.canExtract()).thenReturn(true);
        when(gt.canReceive()).thenReturn(true);

        IEnergyStorage adaptedNative = EnergyAdapters.toNative(gt);
        assertSame(gt, EnergyAdapters.fromNative(adaptedNative));
        assertEquals(40, adaptedNative.receiveEnergy(100, true));
        assertEquals(20, adaptedNative.extractEnergy(50, false));
        assertEquals(300, adaptedNative.getEnergyStored());
        assertEquals(1000, adaptedNative.getMaxEnergyStored());
        assertEquals(true, adaptedNative.canExtract());
        assertEquals(true, adaptedNative.canReceive());

        IEnergyStorage external = mock(IEnergyStorage.class);
        when(external.receiveEnergy(80, false)).thenReturn(80);
        when(external.extractEnergy(30, true)).thenReturn(15);
        when(external.getEnergyStored()).thenReturn(250);
        when(external.getMaxEnergyStored()).thenReturn(500);
        when(external.canExtract()).thenReturn(false);
        when(external.canReceive()).thenReturn(true);

        GTEnergyStorage adaptedGt = EnergyAdapters.fromNative(external);
        assertSame(external, EnergyAdapters.toNative(adaptedGt));
        assertEquals(80, adaptedGt.receiveEnergy(80, false));
        assertEquals(15, adaptedGt.extractEnergy(30, true));
        assertEquals(250, adaptedGt.getEnergyStored());
        assertEquals(500, adaptedGt.getMaxEnergyStored());
        assertEquals(false, adaptedGt.canExtract());
        assertEquals(true, adaptedGt.canReceive());
    }

    private static final class SidedAccessBlockEntity extends StubCapabilityBlockEntity
            implements GTBlockEntity.SidedAccess {
        final Map<Direction, GTItemHandler> filteredItems = new HashMap<>();
        final Map<Direction, GTFluidHandler> filteredFluids = new HashMap<>();
        final Map<Direction, Boolean> gatedSides = new HashMap<>();
        int itemFilterCalls;
        int fluidFilterCalls;

        SidedAccessBlockEntity(BlockPos pos) {
            super(pos);
        }

        @Override
        public boolean filtersSide(Direction side) {
            return Boolean.TRUE.equals(gatedSides.get(side));
        }

        @Override
        public GTItemHandler filterItems(Direction side, GTItemHandler source) {
            itemFilterCalls++;
            assertSame(items.get(side), source);
            return filteredItems.get(side);
        }

        @Override
        public GTFluidHandler filterFluids(Direction side, GTFluidHandler source) {
            fluidFilterCalls++;
            assertSame(fluids.get(side), source);
            return filteredFluids.get(side);
        }
    }

    @Test
    void resolveAppliesSidedAccessOnlyToFilteredItemAndFluidSides() {
        SidedAccessBlockEntity be = new SidedAccessBlockEntity(new BlockPos(13, 64, 13));
        GTItemHandler northItem = mock(GTItemHandler.class);
        GTItemHandler northItemGated = mock(GTItemHandler.class);
        GTItemHandler southItem = mock(GTItemHandler.class);
        GTItemHandler unsidedItem = mock(GTItemHandler.class);
        GTFluidHandler northFluid = mock(GTFluidHandler.class);
        GTFluidHandler northFluidGated = mock(GTFluidHandler.class);
        GTFluidHandler southFluid = mock(GTFluidHandler.class);
        GTFluidHandler unsidedFluid = mock(GTFluidHandler.class);
        GTEnergyStorage northEnergy = mock(GTEnergyStorage.class);

        be.items.put(Direction.NORTH, northItem);
        be.filteredItems.put(Direction.NORTH, northItemGated);
        be.items.put(Direction.SOUTH, southItem);
        be.items.put(null, unsidedItem);
        be.fluids.put(Direction.NORTH, northFluid);
        be.filteredFluids.put(Direction.NORTH, northFluidGated);
        be.fluids.put(Direction.SOUTH, southFluid);
        be.fluids.put(null, unsidedFluid);
        be.energies.put(Direction.NORTH, northEnergy);
        be.gatedSides.put(Direction.NORTH, true);
        be.gatedSides.put(Direction.WEST, true);

        // Filtered side wraps item and fluid capabilities, leaves energy and raw resolveGTFluidCapability untouched.
        assertSame(northItemGated, ItemHandlerAdapters.fromNative(be.resolveItemCapability(Direction.NORTH)));
        assertSame(northFluidGated, FluidAdapters.fromNative(be.resolveFluidCapability(Direction.NORTH)));
        assertSame(northFluid, be.resolveGTFluidCapability(Direction.NORTH));
        assertSame(northEnergy, EnergyAdapters.fromNative(be.resolveEnergyCapability(Direction.NORTH)));
        assertEquals(1, be.itemFilterCalls);
        assertEquals(1, be.fluidFilterCalls);

        // Missing raw capability on a gated side returns null without invoking filters.
        assertNull(be.resolveItemCapability(Direction.WEST));
        assertNull(be.resolveFluidCapability(Direction.WEST));
        assertEquals(1, be.itemFilterCalls);
        assertEquals(1, be.fluidFilterCalls);

        // Unfiltered side and unsided null queries bypass SidedAccess completely.
        assertSame(southItem, ItemHandlerAdapters.fromNative(be.resolveItemCapability(Direction.SOUTH)));
        assertSame(southFluid, FluidAdapters.fromNative(be.resolveFluidCapability(Direction.SOUTH)));
        assertSame(unsidedItem, ItemHandlerAdapters.fromNative(be.resolveItemCapability(null)));
        assertSame(unsidedFluid, FluidAdapters.fromNative(be.resolveFluidCapability(null)));
        assertEquals(1, be.itemFilterCalls);
        assertEquals(1, be.fluidFilterCalls);

        // Removed hosts return null without invoking filters.
        be.setRemoved();
        assertNull(be.resolveItemCapability(Direction.NORTH));
        assertNull(be.resolveFluidCapability(Direction.NORTH));
        assertNull(be.resolveGTFluidCapability(Direction.NORTH));
        assertNull(be.resolveEnergyCapability(Direction.NORTH));
        assertEquals(1, be.itemFilterCalls);
        assertEquals(1, be.fluidFilterCalls);
    }
}
