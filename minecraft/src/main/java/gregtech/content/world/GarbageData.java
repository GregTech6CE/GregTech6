package gregtech.content.world;

import gregtech.bridge.stack.GTSavedData;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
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
        long reserved;

        Entry(ItemStack template, long count) {
            this.template = template;
            this.count = count;
        }

        ItemStack available(int limit) {
            int take = gregtech.content.storage.GarbageStorageRules.take(
                    count - reserved, limit, template.getMaxStackSize());
            return take <= 0 ? ItemStack.EMPTY : template.copyWithCount(take);
        }
    }

    private static final class FluidPile {
        FluidAmount stored;
        long reserved;

        FluidPile(FluidAmount stored) {
            this.stored = stored;
        }

        FluidAmount available(int limit) {
            return stored.withAmount(Math.min(limit, stored.amount() - reserved));
        }
    }

    private final List<Entry> items = new ArrayList<>();
    private final List<FluidPile> fluids = new ArrayList<>();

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
        for (var pile : fluids) {
            if (pile.stored.sameFluid(fluid)) {
                pile.stored = pile.stored.withAmount(gregtech.content.storage.GarbageStorageRules.fluidMerge(
                        pile.stored.amountInt(), fluid.amountInt()));
                setDirty();
                return;
            }
        }
        trim(fluids);
        fluids.add(new FluidPile(fluid));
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
        return extractItem(slot, Integer.MAX_VALUE, true);
    }

    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= items.size() || amount <= 0) return ItemStack.EMPTY;
        var entry = items.get(slot);
        var out = entry.available(amount);
        if (!simulate && !out.isEmpty()) debit(entry, out.getCount());
        return out;
    }

    private void debit(Entry entry, int count) {
        entry.count -= count;
        if (entry.count == 0) items.remove(entry);
        setDirty();
    }

    /** Other dumps may claim the unreserved remainder or evict this entry during delivery. */
    public void pushItem(int limit, ToIntFunction<ItemStack> send) {
        if (items.isEmpty()) return;
        var entry = items.get(0);
        var offered = entry.available(limit);
        if (offered.isEmpty()) return;
        int count = offered.getCount();
        int moved;
        entry.reserved += count;
        try {
            moved = send.applyAsInt(offered);
        } finally {
            entry.reserved -= count;
        }
        if (moved < 0 || moved > count) throw new IllegalStateException("Invalid item receipt: " + moved);
        if (moved > 0) debit(entry, moved);
    }

    public int fluidCount() {
        return fluids.size();
    }

    /** One garbage fluid pile clamped to an int amount, or empty when the index is unused. */
    public FluidAmount viewFluid(int index) {
        return drainAt(index, Integer.MAX_VALUE, true);
    }

    /** Drains the pile at {@code index}, preserving the insertion order the dump exposes. */
    public FluidAmount drainAt(int index, int maxDrain, boolean simulate) {
        if (index < 0 || index >= fluidCount() || maxDrain <= 0) return FluidAmount.EMPTY;
        var pile = fluids.get(index);
        var out = pile.available(maxDrain);
        if (!simulate && !out.isEmpty()) debit(pile, out.amount());
        return out;
    }

    private void debit(FluidPile pile, long amount) {
        pile.stored = pile.stored.minus(amount);
        if (pile.stored.isEmpty()) fluids.remove(pile);
        setDirty();
    }

    /** Drains from the first non-empty garbage fluid, up to {@code maxDrain}. */
    public FluidAmount drain(int maxDrain, boolean simulate) {
        for (int fluidIndex = 0; fluidIndex < fluidCount(); fluidIndex++) {
            FluidAmount out = drainAt(fluidIndex, maxDrain, simulate);
            if (!out.isEmpty()) return out;
        }
        return FluidAmount.EMPTY;
    }

    /** Offer only the first available pile, even if the receiver refuses it. */
    public void pushFluid(GTFluidHandler target, int limit) {
        for (var pile : fluids) {
            var offered = pile.available(limit);
            if (offered.isEmpty()) continue;
            // A fill callback can change the queue head or drain this pile through another dump.
            int filled;
            pile.reserved += offered.amount();
            try {
                filled = target.fill(offered, GTFluidHandler.FluidAction.EXECUTE);
            } finally {
                pile.reserved -= offered.amount();
            }
            if (filled < 0 || filled > offered.amount())
                throw new IllegalStateException("Invalid fluid receiver amount: " + filled);
            if (filled > 0) debit(pile, filled);
            return;
        }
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
            if (!storedFluid.isEmpty()) data.fluids.add(new FluidPile(storedFluid));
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
        for (var pile : fluids) fluidList.add(NbtCompat.saveFluid(pile.stored, lookup));
        tag.put("Fluids", fluidList);
        return tag;
    }
}
