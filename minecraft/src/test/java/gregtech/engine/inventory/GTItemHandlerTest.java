package gregtech.engine.inventory;

import gregtech.bridge.inventory.ItemHandlerAdapters;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.engine.inventory.menu.GTItemSlot;
import gregtech.bridge.stack.HandlerNbt;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.util.flag.FeatureFlagLoader;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
*///?} else {
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.network.NetworkHooks;
//?}

/**
 * Unit tests for {@link GTItemStackHandler}, {@link GTItemHandlers}, {@link GTItemSlot},
 * {@link ItemHandlerAdapters}, and {@link HandlerNbt}.
 */
class GTItemHandlerTest {
    private static HolderLookup.Provider lookup;

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
//? if >=1.21.1 {
        /*try (var ignored = mockStatic(FeatureFlagLoader.class)) {
            Bootstrap.bootStrap();
        }
*///?} else {
        try (var ignored = mockStatic(NetworkHooks.class)) {
            Bootstrap.bootStrap();
        }
//?}
        lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @Test
    void stackHandlerInsertExtractLimitsAndValidation() {
        List<Integer> changedSlots = new ArrayList<>();
        GTItemStackHandler handler = new GTItemStackHandler(2) {
            @Override
            public int getSlotLimit(int slot) {
                return slot == 0 ? 16 : super.getSlotLimit(slot);
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return slot != 0 || !stack.is(Items.COBBLESTONE);
            }

            @Override
            protected void onContentsChanged(int slot) {
                changedSlots.add(slot);
            }
        };

        assertEquals(2, handler.getSlots());
//? if >=1.21.1 {
        /*assertEquals(99, handler.getSlotLimit(1));
*///?} else {
        assertEquals(64, handler.getSlotLimit(1));
//?}
        assertEquals(StackCompat.defaultSlotLimit(), handler.getSlotLimit(1));
        assertThrows(RuntimeException.class, () -> handler.getStackInSlot(-1));
        assertThrows(RuntimeException.class, () -> handler.getStackInSlot(2));

        // Empty insert and invalid item rejection do not mutate or notify.
        assertTrue(handler.insertItem(0, ItemStack.EMPTY, false).isEmpty());
        ItemStack cobble = new ItemStack(Items.COBBLESTONE, 4);
        assertSame(cobble, handler.insertItem(0, cobble, false));
        assertTrue(changedSlots.isEmpty());

        // Simulate insert respects slot limit (16) without mutating.
        ItemStack simRem = handler.insertItem(0, new ItemStack(Items.IRON_INGOT, 20), true);
        assertEquals(4, simRem.getCount());
        assertTrue(handler.getStackInSlot(0).isEmpty());
        assertTrue(changedSlots.isEmpty());

        // Real insert fills up to 10, then merges 6 more and returns 4 remainder.
        assertTrue(handler.insertItem(0, new ItemStack(Items.IRON_INGOT, 10), false).isEmpty());
        assertEquals(10, handler.getStackInSlot(0).getCount());
        ItemStack mergeRem = handler.insertItem(0, new ItemStack(Items.IRON_INGOT, 10), false);
        assertEquals(4, mergeRem.getCount());
        assertEquals(16, handler.getStackInSlot(0).getCount());
        assertEquals(List.of(0, 0), changedSlots);

        // Incompatible item or custom data does not merge.
        assertEquals(2, handler.insertItem(0, new ItemStack(Items.GOLD_INGOT, 2), false).getCount());
        ItemStack taggedIron = new ItemStack(Items.IRON_INGOT, 1);
        StackData.putBoolean(taggedIron, "marked", true);
        handler.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 1));
        assertEquals(1, handler.insertItem(1, taggedIron, false).getCount());

        // Extract edge cases: zero, negative, simulate, partial, full, and maxStackSize cap.
        assertTrue(handler.extractItem(0, 0, false).isEmpty());
        assertTrue(handler.extractItem(0, -5, false).isEmpty());
        int beforeSim = changedSlots.size();
        ItemStack simExt = handler.extractItem(0, 6, true);
        assertEquals(6, simExt.getCount());
        assertEquals(16, handler.getStackInSlot(0).getCount());
        assertEquals(beforeSim, changedSlots.size());

        ItemStack partial = handler.extractItem(0, 6, false);
        assertEquals(6, partial.getCount());
        assertEquals(10, handler.getStackInSlot(0).getCount());

        ItemStack rest = handler.extractItem(0, 64, false);
        assertEquals(10, rest.getCount());
        assertTrue(handler.getStackInSlot(0).isEmpty());
        assertTrue(handler.extractItem(0, 1, false).isEmpty());

        // Extract caps at existing.getMaxStackSize().
        handler.setStackInSlot(1, new ItemStack(Items.ENDER_PEARL, 24));
        ItemStack capped = handler.extractItem(1, 24, false);
        assertEquals(16, capped.getCount());
        assertEquals(8, handler.getStackInSlot(1).getCount());

        // setSize resets slot count and clears contents.
        handler.setSize(4);
        assertEquals(4, handler.getSlots());
        assertTrue(handler.getStackInSlot(1).isEmpty());
    }

    @Test
    void stackHandlerSaveLoadNbtAndHandlerNbtOverloads() {
        AtomicInteger loadCount = new AtomicInteger();
        AtomicInteger changeCount = new AtomicInteger();
        GTItemStackHandler source = new GTItemStackHandler(3);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 12));
        ItemStack tagged = new ItemStack(Items.GOLD_INGOT, 5);
        StackData.putString(tagged, "origin", "unit");
        source.setStackInSlot(2, tagged);

        CompoundTag saved = HandlerNbt.save(source, lookup);
        assertEquals(3, saved.getInt("Size"));
        assertEquals(2, saved.getList("Items", Tag.TAG_COMPOUND).size());
        CompoundTag snapshotBeforeLoad = saved.copy();

        GTItemStackHandler target = new GTItemStackHandler(1) {
            @Override
            protected void onLoad() {
                loadCount.incrementAndGet();
            }

            @Override
            protected void onContentsChanged(int slot) {
                changeCount.incrementAndGet();
            }
        };
        HandlerNbt.load(target, saved, lookup);

        assertEquals(snapshotBeforeLoad, saved, "loadNbt must not mutate source tag");
        assertEquals(1, loadCount.get(), "onLoad must run once");
        assertEquals(0, changeCount.get(), "onContentsChanged must not fire during load");
        assertEquals(3, target.getSlots());
        assertTrue(target.getStackInSlot(0).is(Items.IRON_INGOT));
        assertEquals(12, target.getStackInSlot(0).getCount());
        assertTrue(target.getStackInSlot(1).isEmpty());
        assertTrue(target.getStackInSlot(2).is(Items.GOLD_INGOT));
        assertEquals(5, target.getStackInSlot(2).getCount());
        assertEquals("unit", StackData.getString(target.getStackInSlot(2), "origin", ""));

        // Legacy 1.20.1 Count/tag row does not mutate source tag and loads cleanly on both nodes.
        CompoundTag legacyTag = new CompoundTag();
        legacyTag.putInt("Size", 2);
        ListTag legacyItems = new ListTag();
        CompoundTag legacyRow = new CompoundTag();
        legacyRow.putInt("Slot", 1);
        legacyRow.putString("id", "minecraft:diamond");
        legacyRow.putByte("Count", (byte) 7);
        CompoundTag customTag = new CompoundTag();
        customTag.putInt("level", 3);
        legacyRow.put("tag", customTag);
        legacyItems.add(legacyRow);
        CompoundTag outOfRangeRow = new CompoundTag();
        outOfRangeRow.putInt("Slot", 99);
        outOfRangeRow.putString("id", "minecraft:stick");
        outOfRangeRow.putByte("Count", (byte) 1);
        legacyItems.add(outOfRangeRow);
        legacyTag.put("Items", legacyItems);
        CompoundTag legacySnapshot = legacyTag.copy();

        GTItemStackHandler legacyLoaded = new GTItemStackHandler(2);
        legacyLoaded.loadNbt(legacyTag, lookup);
        assertEquals(legacySnapshot, legacyTag, "legacy loadNbt must not mutate source tag");
        assertTrue(legacyLoaded.getStackInSlot(0).isEmpty());
        assertTrue(legacyLoaded.getStackInSlot(1).is(Items.DIAMOND));
        assertEquals(7, legacyLoaded.getStackInSlot(1).getCount());
        assertEquals(3, StackData.getInt(legacyLoaded.getStackInSlot(1), "level", 0));

        // Parent 4-arg HandlerNbt save/load patches Size to the live slot count without mutating parent.
        CompoundTag parent = new CompoundTag();
        HandlerNbt.save(parent, "inv", source, lookup);
        assertEquals(3, parent.getCompound("inv").getInt("Size"));
        CompoundTag parentSnapshot = parent.copy();

        GTItemStackHandler resized = new GTItemStackHandler(5);
        HandlerNbt.load(parent, "inv", resized, lookup);
        assertEquals(parentSnapshot, parent, "parent load must not mutate parent tag");
        assertEquals(5, resized.getSlots(), "parent load must retain live handler size");
        assertEquals(12, resized.getStackInSlot(0).getCount());
        assertEquals(5, resized.getStackInSlot(2).getCount());
        assertTrue(resized.getStackInSlot(4).isEmpty());

        // Missing key is a safe no-op.
        HandlerNbt.load(parent, "missing", resized, lookup);
        assertEquals(12, resized.getStackInSlot(0).getCount());
    }

    @Test
    void itemHandlersHelpersRangeContainerAndEmpty() {
        // Null and empty stack passthrough.
        ItemStack probe = new ItemStack(Items.COAL, 3);
        assertSame(probe, GTItemHandlers.insertItem(null, probe, false));
        assertSame(probe, GTItemHandlers.insertItemStacked(null, probe, false));

        // insertItemStacked merges into existing matching stack in slot 1 before empty slot 0.
        GTItemStackHandler handler = new GTItemStackHandler(3);
        handler.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 10));
        assertTrue(GTItemHandlers.insertItemStacked(handler, new ItemStack(Items.IRON_INGOT, 5), false).isEmpty());
        assertTrue(handler.getStackInSlot(0).isEmpty(), "empty slot 0 stays unused while slot 1 can merge");
        assertEquals(15, handler.getStackInSlot(1).getCount());

        // Overflow spills into empty slot 0 after filling slot 1 to 64.
        assertTrue(GTItemHandlers.insertItemStacked(handler, new ItemStack(Items.IRON_INGOT, 55), false).isEmpty());
        assertEquals(64, handler.getStackInSlot(1).getCount());
        assertEquals(6, handler.getStackInSlot(0).getCount());

        // Non-stackable falls back to slot-order insertItem.
        assertTrue(GTItemHandlers.insertItemStacked(handler, new ItemStack(Items.DIAMOND_SWORD), false).isEmpty());
        assertTrue(handler.getStackInSlot(2).is(Items.DIAMOND_SWORD));

        // Range wrapper validation, offset delegation, and out-of-range guards.
        assertThrows(IllegalArgumentException.class, () -> GTItemHandlers.range(handler, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> GTItemHandlers.range(handler, 2, 2));
        assertThrows(IllegalArgumentException.class, () -> GTItemHandlers.range(handler, 3, 1));

        GTItemStackHandler backing = new GTItemStackHandler(4);
        GTItemHandlerModifiable slice = GTItemHandlers.range(backing, 1, 3);
        assertEquals(2, slice.getSlots());
        slice.setStackInSlot(0, new ItemStack(Items.APPLE, 4));
        assertEquals(4, backing.getStackInSlot(1).getCount());
        assertTrue(slice.insertItem(1, new ItemStack(Items.BREAD, 3), false).isEmpty());
        assertEquals(3, backing.getStackInSlot(2).getCount());
        assertEquals(2, slice.extractItem(0, 2, false).getCount());
        assertEquals(2, backing.getStackInSlot(1).getCount());
        assertEquals(backing.getSlotLimit(1), slice.getSlotLimit(0));
        assertTrue(slice.isItemValid(0, new ItemStack(Items.APPLE)));

        // Out-of-bounds local slots are safe no-ops.
        ItemStack rejected = new ItemStack(Items.STICK, 2);
        assertTrue(slice.getStackInSlot(-1).isEmpty());
        assertTrue(slice.getStackInSlot(2).isEmpty());
        assertSame(rejected, slice.insertItem(-1, rejected, false));
        assertSame(rejected, slice.insertItem(2, rejected, false));
        assertTrue(slice.extractItem(-1, 1, false).isEmpty());
        assertTrue(slice.extractItem(2, 1, false).isEmpty());
        assertEquals(0, slice.getSlotLimit(-1));
        assertEquals(0, slice.getSlotLimit(2));
        assertFalse(slice.isItemValid(-1, rejected));
        assertFalse(slice.isItemValid(2, rejected));
        slice.setStackInSlot(-1, rejected);
        slice.setStackInSlot(2, rejected);

        // Container wrapper (ofContainer).
        SimpleContainer container = new SimpleContainer(2);
        GTItemHandlerModifiable inv = GTItemHandlers.ofContainer(container);
        assertEquals(inv, GTItemHandlers.ofContainer(container));
        assertEquals(inv.hashCode(), GTItemHandlers.ofContainer(container).hashCode());
        assertNotEquals(inv, GTItemHandlers.ofContainer(new SimpleContainer(2)));
        assertEquals(2, inv.getSlots());
        assertEquals(container.getMaxStackSize(), inv.getSlotLimit(0));
        assertTrue(inv.insertItem(0, new ItemStack(Items.COAL, 10), true).isEmpty());
        assertTrue(container.getItem(0).isEmpty());
        assertTrue(inv.insertItem(0, new ItemStack(Items.COAL, 10), false).isEmpty());
        assertEquals(6, inv.insertItem(0, new ItemStack(Items.COAL, 60), false).getCount());
        assertEquals(64, container.getItem(0).getCount());
        assertEquals(4, inv.extractItem(0, 4, true).getCount());
        assertEquals(64, container.getItem(0).getCount());
        assertEquals(4, inv.extractItem(0, 4, false).getCount());
        assertEquals(60, container.getItem(0).getCount());
        assertTrue(inv.extractItem(0, 0, false).isEmpty());
        assertTrue(inv.extractItem(0, -1, false).isEmpty());
        inv.setStackInSlot(1, new ItemStack(Items.STICK, 5));
        assertEquals(5, container.getItem(1).getCount());

        // Empty singleton.
        GTItemHandlerModifiable empty = GTItemHandlers.empty();
        assertSame(empty, GTItemHandlers.empty());
        assertEquals(0, empty.getSlots());
        assertTrue(empty.getStackInSlot(0).isEmpty());
        assertSame(rejected, empty.insertItem(0, rejected, false));
        assertTrue(empty.extractItem(0, 1, false).isEmpty());
        assertEquals(0, empty.getSlotLimit(0));
        assertFalse(empty.isItemValid(0, rejected));
        empty.setStackInSlot(0, rejected);
    }

    @Test
    void gtItemSlotDelegatesWithoutMutatingDuringCapacityQuery() {
        AtomicInteger mutations = new AtomicInteger();
        GTItemStackHandler handler = new GTItemStackHandler(2) {
            @Override
            public int getSlotLimit(int slot) {
                return 32;
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return stack.is(Items.IRON_INGOT);
            }

            @Override
            protected void onContentsChanged(int slot) {
                mutations.incrementAndGet();
            }
        };
        handler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));
        int mutationsAfterSeed = mutations.get();

        GTItemSlot slot0 = new GTItemSlot(handler, 0, 8, 16);
        GTItemSlot slot1 = new GTItemSlot(handler, 1, 26, 16);
        GTItemSlot otherHandlerSlot = new GTItemSlot(new GTItemStackHandler(1), 0, 0, 0);
        Slot vanillaSlot = new Slot(new SimpleContainer(1), 0, 0, 0);

        assertSame(handler, slot0.getItemHandler());
        assertFalse(slot0.mayPlace(ItemStack.EMPTY));
        assertTrue(slot0.mayPlace(new ItemStack(Items.IRON_INGOT)));
        assertFalse(slot0.mayPlace(new ItemStack(Items.GOLD_INGOT)));
        assertEquals(10, slot0.getItem().getCount());

        // Capacity queries must never temporarily empty or mutate the backing handler.
        assertEquals(32, slot0.getMaxStackSize());
        assertEquals(32, slot0.getMaxStackSize(new ItemStack(Items.IRON_INGOT)));
        assertEquals(16, slot0.getMaxStackSize(new ItemStack(Items.ENDER_PEARL)));
        assertEquals(1, slot0.getMaxStackSize(new ItemStack(Items.DIAMOND_SWORD)));
        assertEquals(mutationsAfterSeed, mutations.get(), "getMaxStackSize must not mutate backing slot");
        assertEquals(10, handler.getStackInSlot(0).getCount());

        assertTrue(slot0.mayPickup(null));
        assertFalse(slot1.mayPickup(null));
        assertEquals(4, slot0.remove(4).getCount());
        assertEquals(6, slot0.getItem().getCount());

        slot1.set(new ItemStack(Items.IRON_INGOT, 3));
        assertEquals(3, handler.getStackInSlot(1).getCount());

        assertTrue(slot0.isSameInventory(slot1));
        assertFalse(slot0.isSameInventory(otherHandlerSlot));
        assertFalse(slot0.isSameInventory(vanillaSlot));
    }

    @Test
    void itemHandlerAdaptersRoundTripAndPreserveModifiable() {
        assertNull(ItemHandlerAdapters.toNative(null));
        assertNull(ItemHandlerAdapters.fromNative(null));

        // Modifiable GT -> Native -> GT preserves identity and IItemHandlerModifiable.
        GTItemStackHandler gtModifiable = new GTItemStackHandler(2);
        IItemHandler nativeFromModifiable = ItemHandlerAdapters.toNative(gtModifiable);
        IItemHandlerModifiable nativeMod = assertInstanceOf(IItemHandlerModifiable.class, nativeFromModifiable);
        assertSame(gtModifiable, ItemHandlerAdapters.fromNative(nativeMod));

        nativeMod.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        assertEquals(8, gtModifiable.getStackInSlot(0).getCount());
        assertTrue(nativeMod.insertItem(1, new ItemStack(Items.GOLD_INGOT, 4), false).isEmpty());
        assertEquals(4, gtModifiable.getStackInSlot(1).getCount());
        assertEquals(3, nativeMod.extractItem(0, 3, false).getCount());
        assertEquals(5, nativeMod.getStackInSlot(0).getCount());
        assertEquals(gtModifiable.getSlots(), nativeMod.getSlots());
        assertEquals(gtModifiable.getSlotLimit(0), nativeMod.getSlotLimit(0));
        assertTrue(nativeMod.isItemValid(0, new ItemStack(Items.IRON_INGOT)));

        // Non-modifiable GT -> Native -> GT stays non-modifiable and preserves identity.
        GTItemHandler gtReadOnly = mock(GTItemHandler.class);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 2);
        when(gtReadOnly.getSlots()).thenReturn(1);
        when(gtReadOnly.getStackInSlot(0)).thenReturn(iron);
        when(gtReadOnly.insertItem(0, iron, true)).thenReturn(ItemStack.EMPTY);
        when(gtReadOnly.extractItem(0, 1, false)).thenReturn(new ItemStack(Items.IRON_INGOT, 1));
        when(gtReadOnly.getSlotLimit(0)).thenReturn(16);
        when(gtReadOnly.isItemValid(0, iron)).thenReturn(true);

        IItemHandler nativeReadOnly = ItemHandlerAdapters.toNative(gtReadOnly);
        assertFalse(nativeReadOnly instanceof IItemHandlerModifiable);
        assertSame(gtReadOnly, ItemHandlerAdapters.fromNative(nativeReadOnly));
        assertEquals(1, nativeReadOnly.getSlots());
        assertSame(iron, nativeReadOnly.getStackInSlot(0));
        assertTrue(nativeReadOnly.insertItem(0, iron, true).isEmpty());
        assertEquals(1, nativeReadOnly.extractItem(0, 1, false).getCount());
        assertEquals(16, nativeReadOnly.getSlotLimit(0));
        assertTrue(nativeReadOnly.isItemValid(0, iron));

        // Modifiable Native -> GT -> Native preserves identity and GTItemHandlerModifiable.
        IItemHandlerModifiable extMod = mock(IItemHandlerModifiable.class);
        when(extMod.getSlots()).thenReturn(3);
        when(extMod.getStackInSlot(1)).thenReturn(iron);
        when(extMod.insertItem(1, iron, false)).thenReturn(ItemStack.EMPTY);
        when(extMod.extractItem(1, 2, true)).thenReturn(iron);
        when(extMod.getSlotLimit(1)).thenReturn(64);
        when(extMod.isItemValid(1, iron)).thenReturn(true);

        GTItemHandler gtFromExtMod = ItemHandlerAdapters.fromNative(extMod);
        GTItemHandlerModifiable gtMod = assertInstanceOf(GTItemHandlerModifiable.class, gtFromExtMod);
        assertSame(extMod, ItemHandlerAdapters.toNative(gtMod));
        assertEquals(3, gtMod.getSlots());
        assertSame(iron, gtMod.getStackInSlot(1));
        assertTrue(gtMod.insertItem(1, iron, false).isEmpty());
        assertSame(iron, gtMod.extractItem(1, 2, true));
        assertEquals(64, gtMod.getSlotLimit(1));
        assertTrue(gtMod.isItemValid(1, iron));
        gtMod.setStackInSlot(1, iron);
        verify(extMod).setStackInSlot(1, iron);

        // Non-modifiable Native -> GT -> Native stays non-modifiable and preserves identity.
        IItemHandler extReadOnly = mock(IItemHandler.class);
        when(extReadOnly.getSlots()).thenReturn(4);
        when(extReadOnly.getStackInSlot(0)).thenReturn(iron);
        when(extReadOnly.insertItem(0, iron, true)).thenReturn(iron);
        when(extReadOnly.extractItem(0, 1, true)).thenReturn(ItemStack.EMPTY);
        when(extReadOnly.getSlotLimit(0)).thenReturn(8);
        when(extReadOnly.isItemValid(0, iron)).thenReturn(false);

        GTItemHandler gtFromExtReadOnly = ItemHandlerAdapters.fromNative(extReadOnly);
        assertFalse(gtFromExtReadOnly instanceof GTItemHandlerModifiable);
        assertSame(extReadOnly, ItemHandlerAdapters.toNative(gtFromExtReadOnly));
        assertEquals(4, gtFromExtReadOnly.getSlots());
        assertSame(iron, gtFromExtReadOnly.getStackInSlot(0));
        assertSame(iron, gtFromExtReadOnly.insertItem(0, iron, true));
        assertTrue(gtFromExtReadOnly.extractItem(0, 1, true).isEmpty());
        assertEquals(8, gtFromExtReadOnly.getSlotLimit(0));
        assertFalse(gtFromExtReadOnly.isItemValid(0, iron));
    }
}
