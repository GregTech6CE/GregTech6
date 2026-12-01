package gregtech.content.world;

import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.FluidTransferSource;
import gregtech.engine.fluid.LongFluidStorage;
import gregtech.engine.stack.StackCompat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * GT6 {@code GarbageGT}: the server-wide "Garbage Dimension". Ender Garbage Bins
 * teleport their contents here; the (admin-only) Ender Garbage Dump retrieves them.
 * GT6 also saves its static pools through GarbageGT server save/load hooks.
 * This port stores the server-wide pools in overworld SavedData.
 */
public class GarbageData extends SavedData {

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
    private final List<LongFluidStorage<FluidStack>> fluids = new ArrayList<>();

    public static GarbageData get(Level level) {
        MinecraftServer server = level.getServer();
        if (server == null) throw new IllegalStateException("GarbageData requested on the client");
        return gregtech.engine.stack.NbtCompat.computeSavedData(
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

    public void trash(FluidStack fluid) {
        if (fluid == null || fluid.isEmpty()) return;
        for (var pile : fluids) {
            if (pile.matches(fluid)) {
                if (pile.add(fluid.getAmount()) > 0) setDirty();
                return;
            }
        }
        trim(fluids);
        fluids.add(fluidPile(fluid));
        setDirty();
    }

    private static LongFluidStorage<FluidStack> fluidPile(FluidStack fluid) {
        var pile = new LongFluidStorage<FluidStack>(Integer.MAX_VALUE, StackCompat::sameFluid, ignored -> null);
        pile.fill(FluidCompat.copyWithAmount(fluid, 1), fluid.getAmount());
        return pile;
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
        return entry.template.copyWithCount(gregtech.content.storage.GarbageStorageRules.take(entry.count, Integer.MAX_VALUE,
                entry.template.getMaxStackSize()));
    }

    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= items.size() || amount <= 0) return ItemStack.EMPTY;
        Entry entry = items.get(slot);
        int take = gregtech.content.storage.GarbageStorageRules.take(entry.count, amount, entry.template.getMaxStackSize());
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
        return fluids.size();
    }

    /** One garbage fluid pile clamped to an int amount, or empty when the index is unused. */
    public FluidStack viewFluid(int index) {
        if (index < 0 || index >= fluids.size()) return FluidStack.EMPTY;
        var pile = fluids.get(index);
        return FluidCompat.copyWithAmount(pile.fluid(), (int) pile.amount());
    }

    /** Drains the pile at {@code index}, preserving the insertion order the dump exposes. */
    public FluidStack drainAt(int index, int maxDrain, boolean simulate) {
        if (index < 0 || index >= fluids.size() || maxDrain <= 0) return FluidStack.EMPTY;
        var pile = fluids.get(index);
        var identity = pile.fluid();
        int take = (int) (simulate ? pile.drainable(maxDrain) : pile.remove(maxDrain));
        if (take == 0) return FluidStack.EMPTY;
        if (!simulate) {
            if (pile.amount() == 0) fluids.remove(index);
            setDirty();
        }
        return FluidCompat.copyWithAmount(identity, take);
    }

    /** The receiver may drain another pile or change its index during the transfer. */
    public int transferFirst(int maximum, ToIntFunction<FluidStack> receive) {
        return transfer(null, maximum, receive);
    }

    public int transfer(@org.jetbrains.annotations.Nullable FluidStack requested, int maximum,
            ToIntFunction<FluidStack> receive) {
        for (var pile : fluids) {
            var offer = pile.reserveOutput(requested == null ? pile.fluid() : requested, maximum);
            if (offer == null) continue;
            return FluidTransferSource.settleOutput(pile, offer,
                    FluidCompat.copyWithAmount(offer.fluid(), (int) offer.amount()), receive, () -> {
                if (pile.amount() == 0) fluids.remove(pile);
                setDirty();
            });
        }
        return 0;
    }

    /** Drains from the first non-empty garbage fluid, up to {@code maxDrain}. */
    public FluidStack drain(int maxDrain, boolean simulate) {
        for (int fluidIndex = 0; fluidIndex < fluids.size(); fluidIndex++) {
            FluidStack out = drainAt(fluidIndex, maxDrain, simulate);
            if (!out.isEmpty()) return out;
        }
        return FluidStack.EMPTY;
    }

    // ── persistence ──────────────────────────────────────────────────────

    public static GarbageData load(CompoundTag tag,
            @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        GarbageData data = new GarbageData();
        for (Tag savedTag : tag.getList("Items", Tag.TAG_COMPOUND)) {
            // A save written before the cap existed can hold far more piles than MAX_ENTRIES; keep the
            // oldest ones, which are exactly the ones the container shows and drains.
            if (data.items.size() >= MAX_ENTRIES) break;
            CompoundTag compound = (CompoundTag) savedTag;
            ItemStack template = gregtech.engine.stack.NbtCompat.readItem(compound.getCompound("Item"), lookup);
            long count = compound.getLong("Count");
            if (!template.isEmpty() && count > 0) data.items.add(new Entry(template, count));
        }
        for (Tag savedTag : tag.getList("Fluids", Tag.TAG_COMPOUND)) {
            if (data.fluids.size() >= MAX_ENTRIES) break;
            FluidStack storedFluid = gregtech.engine.stack.NbtCompat.readFluid((CompoundTag) savedTag, lookup);
            if (!storedFluid.isEmpty()) data.fluids.add(fluidPile(storedFluid));
        }
        return data;
    }

    @Override
//? if >=1.21.1 {
    /*public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
        return saveData(tag, lookup);
    }
*///?} else {
    public CompoundTag save(CompoundTag tag) {
        return saveData(tag, null);
    }
//?}

    private CompoundTag saveData(
            CompoundTag tag, @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        ListTag itemList = new ListTag();
        for (Entry entry : items) {
            CompoundTag compound = new CompoundTag();
            // Keep the pool count separately; the saved item template represents one item
            compound.put("Item", gregtech.engine.stack.NbtCompat.saveItem(entry.template, lookup));
            compound.putLong("Count", entry.count);
            itemList.add(compound);
        }
        tag.put("Items", itemList);
        ListTag fluidList = new ListTag();
        for (int i = 0; i < fluids.size(); i++)
            fluidList.add(gregtech.engine.stack.NbtCompat.saveFluid(viewFluid(i), lookup));
        tag.put("Fluids", fluidList);
        return tag;
    }
}
