package gregtech.engine.fluid;

import gregtech.engine.stack.NbtCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/** Outstanding fluid deliveries keyed by the route and its owners. */
public final class PendingFluidTransfers extends SavedData {
    public record Port(BlockPos pos, @Nullable Direction side, boolean worldSource) {
        public Port(BlockPos pos, @Nullable Direction side) { this(pos, side, false); }
        public Port { pos = pos.immutable(); }

        private CompoundTag save() {
            var tag = new CompoundTag();
            tag.putLong("Pos", pos.asLong());
            tag.putInt("Side", side == null ? -1 : side.ordinal());
            if (worldSource) tag.putBoolean("WorldSource", true);
            return tag;
        }

        private static Port load(CompoundTag tag) {
            int index = tag.getInt("Side");
            return new Port(BlockPos.of(tag.getLong("Pos")), index < 0 ? null : Direction.from3DDataValue(index), tag.getBoolean("WorldSource"));
        }
    }

    private static final String ID = "gt6ce.fluid_transfer_owner";

    static final class Delivery {
        final Port source, target;
        final UUID sourceId, targetId;
        FluidStack fluid;
        boolean uncertain;

        Delivery(Port source, @Nullable UUID sourceId, Port target, @Nullable UUID targetId, FluidStack fluid, boolean uncertain) {
            this.source = source;
            this.sourceId = sourceId;
            this.target = target;
            this.targetId = targetId;
            this.fluid = fluid.copy();
            this.uncertain = uncertain;
        }

        boolean from(@Nullable BlockEntity owner) {
            return sourceId != null && sourceId.equals(identity(owner, false));
        }

        boolean to(Port port, @Nullable BlockEntity owner) {
            return target.equals(port) && (targetId == null ? owner == null : targetId.equals(identity(owner, false)));
        }
    }

    // Different owners may successively occupy one address. An unresolved old delivery
    // is still recoverable from its original endpoints and does not block the replacement.
    private final Map<Port, List<Delivery>> pending = new HashMap<>();
    private final Set<Port> active = new HashSet<>();

    public static PendingFluidTransfers get(ServerLevel level) {
        return NbtCompat.computeSavedData(level.getDataStorage(), PendingFluidTransfers::new,
                PendingFluidTransfers::load, "gt6ce_pending_fluid_transfers");
    }

    boolean enter(Port source) { return active.add(source); }
    void leave(Port source) { active.remove(source); }
    @Nullable Delivery find(Port origin, @Nullable BlockEntity source, Port destination, @Nullable BlockEntity target) {
        var entries = pending.get(origin);
        if (entries == null) return null;
        for (var entry : entries) {
            if (entry.uncertain) continue;
            // Fluid removed from the world stays at the harvesting face. Reinstalling an
            // operational drain there can recover it after a change of receiver.
            if (origin.worldSource() ? entry.target.equals(destination)
                    : entry.from(source) || entry.to(destination, target)) return entry;
        }
        return null;
    }

    List<Delivery> pendingFor(Port origin, @Nullable BlockEntity source, Port destination, @Nullable BlockEntity target) {
        var entries = pending.get(origin);
        if (entries == null) return List.of();
        return entries.stream()
                .filter(entry -> !entry.uncertain && (entry.from(source) || entry.to(destination, target)))
                .toList();
    }

    private static @Nullable UUID identity(@Nullable BlockEntity owner, boolean assign) {
        if (owner == null) return null;
        var tag = owner.getPersistentData();
        if (tag.hasUUID(ID)) return tag.getUUID(ID);
        if (!assign) return null;
        var id = UUID.randomUUID();
        tag.putUUID(ID, id);
        // Updating route metadata only needs to mark the owning chunk for saving.
        var level = owner.getLevel();
        if (level != null && !owner.isRemoved() && level.getBlockEntity(owner.getBlockPos()) == owner)
            level.blockEntityChanged(owner.getBlockPos());
        return id;
    }

    private void add(Delivery entry) {
        pending.computeIfAbsent(entry.source, unused -> new ArrayList<>()).add(entry);
    }

    void retain(Port origin, @Nullable BlockEntity source, Port destination, @Nullable BlockEntity target,
            FluidStack fluid, boolean uncertain) {
        if (fluid.isEmpty()) return;
        add(new Delivery(origin, identity(source, true), destination, identity(target, true), fluid, uncertain));
        setDirty();
    }

    void debit(Delivery entry, int amount) {
        if (amount <= 0) return;
        entry.fluid.shrink(amount);
        if (entry.fluid.isEmpty()) {
            var entries = pending.get(entry.source);
            entries.remove(entry);
            if (entries.isEmpty()) pending.remove(entry.source);
        }
        setDirty();
    }

    public static PendingFluidTransfers load(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        var data = new PendingFluidTransfers();
        for (Tag entry : tag.getList("Pending", Tag.TAG_COMPOUND)) {
            var saved = (CompoundTag) entry;
            var fluid = NbtCompat.readFluid(saved.getCompound("Fluid"), lookup);
            if (!fluid.isEmpty()) data.add(new Delivery(Port.load(saved.getCompound("Source")),
                    saved.hasUUID("SourceOwner") ? saved.getUUID("SourceOwner") : null, Port.load(saved.getCompound("Target")),
                    saved.hasUUID("TargetOwner") ? saved.getUUID("TargetOwner") : null, fluid, saved.getBoolean("Uncertain")));
        }
        return data;
    }

    @Override
//? if >=1.21.1 {
    /*public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        return write(tag, lookup);
    }
*///?} else {
    public CompoundTag save(CompoundTag tag) { return write(tag, null); }
//?}

    public CompoundTag write(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        var list = new ListTag();
        for (var entries : pending.values()) for (var delivery : entries) {
            var entry = new CompoundTag();
            entry.put("Source", delivery.source.save());
            entry.put("Target", delivery.target.save());
            if (delivery.sourceId != null) entry.putUUID("SourceOwner", delivery.sourceId);
            if (delivery.targetId != null) entry.putUUID("TargetOwner", delivery.targetId);
            if (delivery.uncertain) entry.putBoolean("Uncertain", true);
            entry.put("Fluid", NbtCompat.saveFluid(delivery.fluid, lookup));
            list.add(entry);
        }
        tag.put("Pending", list);
        return tag;
    }
}
