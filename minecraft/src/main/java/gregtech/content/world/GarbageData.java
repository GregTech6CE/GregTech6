package gregtech.content.world;

import gregtech.bridge.stack.GTSavedData;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.engine.fluid.FluidAmount;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * GT6 {@code GarbageGT}: the server-wide "Garbage Dimension". Ender Garbage Bins
 * teleport their contents here; the (admin-only) Ender Garbage Dump retrieves them.
 * GT6 also saves its static pools through GarbageGT server save/load hooks.
 * This port stores the server-wide pools in overworld SavedData.
 */
public class GarbageData extends GTSavedData {

    private static final String NAME = "gregtech_garbage";

    /**
     * Hard cap on the number of distinct garbage piles kept in the dump.
     *
     * <p>Equal item/tag or component combinations merge; distinct combinations use separate entries.
     * Adding a new entry at this cap discards the oldest pile, including one visible in the first
     * 54 GUI slots. This is the port's bounded retention policy, rather than an original GT6 limit.
     * The original pool also persists, but does not impose this entry cap.</p>
     */
    public static final int MAX_ENTRIES = gregtech.content.storage.GarbageStorageRules.MAX_ENTRIES;

    /** One merged garbage pile: an item template (count 1) plus a long count. */
    private static final class Entry {
        final ItemStack template;
        long count;

        Entry(ItemStack template, long count) {
            this.template = template;
            this.count = count;
        }
    }

    private final List<Entry> items = new ArrayList<>();
    private final List<FluidAmount> fluids = new ArrayList<>();
    // Unsettled transfers are not voluntary trash. A full bin must never truncate or evict them.
    private final List<FluidAmount> recoveredInputs = new ArrayList<>();

    public static GarbageData get(Level level) {
        MinecraftServer server = level.getServer();
        if (server == null) throw new IllegalStateException("GarbageData requested on the client");
        return gregtech.bridge.stack.NbtCompat.computeSavedData(
                server.overworld().getDataStorage(), GarbageData::new, GarbageData::load, NAME);
    }

    // ── trashing (Ender Garbage Bin) ─────────────────────────────────────

    public void trash(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        for (Entry entry : items) {
            if (StackCompat.sameItem(entry.template, stack)) {
                entry.count += stack.getCount();
                setDirty();
                return;
            }
        }
        trim(items);
        items.add(new Entry(stack.copyWithCount(1), stack.getCount()));
        setDirty();
    }

    public void trash(FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return;
        for (int i = 0; i < fluids.size(); i++) {
            FluidAmount storedFluid = fluids.get(i);
            if (StackCompat.sameFluid(storedFluid, fluid)) {
                fluids.set(
                        i,
                        storedFluid.withAmount(gregtech.content.storage.GarbageStorageRules.fluidMerge(
                                storedFluid.amountInt(), fluid.amountInt())));
                setDirty();
                return;
            }
        }
        trim(fluids);
        fluids.add(fluid);
        setDirty();
    }

    /** Take ownership of an entire machine receipt, exposed after ordinary piles through the dump. */
    public void recoverInput(FluidAmount fluid) {
        if (fluid.isEmpty()) return;
        for (int i = 0; i < recoveredInputs.size(); i++) {
            var stored = recoveredInputs.get(i);
            if (stored.sameFluid(fluid) && fluid.amount() <= Long.MAX_VALUE - stored.amount()) {
                recoveredInputs.set(i, stored.plus(fluid.amount()));
                setDirty();
                return;
            }
        }
        recoveredInputs.add(fluid);
        setDirty();
    }

    /**
     * Drops the oldest entries until the list has room for one more, so a dump fed with
     * NBT-carrying stacks cannot grow without bound; see {@link #MAX_ENTRIES}.
     */
    private static void trim(List<?> entries) {
        while (entries.size() >= MAX_ENTRIES) {
            entries.remove(0);
        }
    }

    // ── retrieval (Ender Garbage Dump) ───────────────────────────────────

    public int entryCount() {
        return items.size();
    }

    /** Pile {@code slot} clamped to a displayable stack for container slots. */
    public ItemStack viewItem(int slot) {
        if (slot < 0 || slot >= items.size()) return ItemStack.EMPTY;
        Entry entry = items.get(slot);
        return entry.template.copyWithCount(gregtech.content.storage.GarbageStorageRules.take(
                entry.count, Integer.MAX_VALUE, entry.template.getMaxStackSize()));
    }

    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= items.size() || amount <= 0) return ItemStack.EMPTY;
        Entry entry = items.get(slot);
        int take = gregtech.content.storage.GarbageStorageRules.take(
                entry.count, amount, entry.template.getMaxStackSize());
        if (take <= 0) return ItemStack.EMPTY;
        ItemStack out = entry.template.copyWithCount(take);
        if (!simulate) {
            entry.count -= take;
            if (entry.count <= 0) items.remove(slot);
            setDirty();
        }
        return out;
    }

    public int fluidCount() {
        return fluids.size() + recoveredInputs.size();
    }

    /** One garbage fluid pile clamped to an int amount, or empty when the index is unused. */
    public FluidAmount viewFluid(int index) {
        return drainAt(index, Integer.MAX_VALUE, true);
    }

    /** Drains the pile at {@code index}, preserving the insertion order the dump exposes. */
    public FluidAmount drainAt(int index, int maxDrain, boolean simulate) {
        if (index < 0 || index >= fluidCount() || maxDrain <= 0) return FluidAmount.EMPTY;
        var piles = fluids;
        if (index >= fluids.size()) {
            index -= fluids.size();
            piles = recoveredInputs;
        }
        FluidAmount storedFluid = piles.get(index);
        if (storedFluid.isEmpty()) return FluidAmount.EMPTY;
        int take = Math.min(maxDrain, storedFluid.amountInt());
        FluidAmount out = storedFluid.withAmount(take);
        if (!simulate) {
            FluidAmount remaining = storedFluid.minus(take);
            if (remaining.isEmpty()) piles.remove(index);
            else piles.set(index, remaining);
            setDirty();
        }
        return out;
    }

    /** Drains from the first non-empty garbage fluid, up to {@code maxDrain}. */
    public FluidAmount drain(int maxDrain, boolean simulate) {
        for (int fluidIndex = 0; fluidIndex < fluidCount(); fluidIndex++) {
            FluidAmount out = drainAt(fluidIndex, maxDrain, simulate);
            if (!out.isEmpty()) return out;
        }
        return FluidAmount.EMPTY;
    }

    // ── persistence ──────────────────────────────────────────────────────

    public static GarbageData load(
            CompoundTag tag, @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        GarbageData data = new GarbageData();
        for (Tag savedTag : tag.getList("Items", Tag.TAG_COMPOUND)) {
            // A save written before the cap existed can hold far more piles than MAX_ENTRIES; keep the
            // oldest ones, which are exactly the ones the container shows and drains.
            if (data.items.size() >= MAX_ENTRIES) break;
            CompoundTag compound = (CompoundTag) savedTag;
            ItemStack template = gregtech.bridge.stack.NbtCompat.readItem(compound.getCompound("Item"), lookup);
            long count = compound.getLong("Count");
            if (!template.isEmpty() && count > 0) data.items.add(new Entry(template, count));
        }
        for (Tag savedTag : tag.getList("Fluids", Tag.TAG_COMPOUND)) {
            if (data.fluids.size() >= MAX_ENTRIES) break;
            FluidAmount storedFluid = gregtech.bridge.stack.NbtCompat.readFluid((CompoundTag) savedTag, lookup);
            if (!storedFluid.isEmpty()) data.fluids.add(storedFluid);
        }
        for (Tag savedTag : tag.getList("RecoveredInputs", Tag.TAG_COMPOUND)) {
            var pile = (CompoundTag) savedTag;
            var fluid = NbtCompat.readFluid(pile.getCompound("Fluid"), lookup).withAmount(pile.getLong("Amount"));
            if (!fluid.isEmpty()) data.recoveredInputs.add(fluid);
        }
        return data;
    }

    @Override
    protected CompoundTag saveData(
            CompoundTag tag, @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        ListTag itemList = new ListTag();
        for (Entry entry : items) {
            CompoundTag compound = new CompoundTag();
            // Keep the pool count separately; the saved item template represents one item
            compound.put("Item", gregtech.bridge.stack.NbtCompat.saveItem(entry.template, lookup));
            compound.putLong("Count", entry.count);
            itemList.add(compound);
        }
        tag.put("Items", itemList);
        ListTag fluidList = new ListTag();
        for (FluidAmount storedFluid : fluids)
            fluidList.add(gregtech.bridge.stack.NbtCompat.saveFluid(storedFluid, lookup));
        tag.put("Fluids", fluidList);
        ListTag recovered = new ListTag();
        for (var fluid : recoveredInputs) {
            var pile = new CompoundTag();
            pile.put("Fluid", NbtCompat.saveFluid(fluid.withAmount(1), lookup));
            pile.putLong("Amount", fluid.amount());
            recovered.add(pile);
        }
        tag.put("RecoveredInputs", recovered);
        return tag;
    }
}
