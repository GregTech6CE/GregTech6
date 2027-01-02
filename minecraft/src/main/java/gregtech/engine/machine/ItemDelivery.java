package gregtech.engine.machine;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.transport.ItemPipeTransferAdapter;
import gregtech.content.transport.ItemTransferAmounts;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlers;
import gregtech.engine.machine.runtime.PartContext;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.phys.AABB;

/** Direct machine transfers. A neighbour may synchronously pull, rotate or break either block. */
public final class ItemDelivery {
    private final PartContext context;
    private boolean sending;
    private @Nullable BlockContents pendingDrop;

    public ItemDelivery(PartContext context) {
        this.context = context;
    }

    public boolean sending() {
        return sending;
    }

    /** Defer only actual removal, never chunk suspension. */
    public boolean deferDrop(BlockContents contents) {
        if (!sending) return false;
        pendingDrop = contents;
        return true;
    }

    private boolean begin(ItemStack stock) {
        if (sending || stock.isEmpty() || !context.revalidate()) return false;
        sending = true;
        return true;
    }

    private void finish() {
        sending = false;
        var drop = pendingDrop;
        pendingDrop = null;
        if (drop != null) drop.dropContents();
    }

    /** The caller owns this physical stack and blocks extraction through all views while sending. */
    public int settle(ItemStack stock, IntSupplier send) {
        if (!begin(stock)) return 0;
        try {
            int accepted = send.getAsInt();
            if (accepted < 0 || accepted > stock.getCount()) throw new IllegalStateException("Invalid item receipt");
            if (accepted > 0) stock.shrink(accepted);
            return accepted;
        } finally {
            finish();
        }
    }

    /** Cancelled entity spawns are not deliveries. */
    public int eject(ItemStack stock, BlockPos pos, int limit) {
        int count = Math.min(stock.getCount(), limit);
        if (count <= 0) return 0;
        return settle(stock, () -> spawn(context.owner().getLevel(), pos, stock.copyWithCount(count), null));
    }

    /** The offer is detached. An entity listener may consume its stack before the call returns. */
    public static int spawn(Level level, BlockPos pos, ItemStack offer, @Nullable Direction outward) {
        int count = offer.getCount();
        if (count <= 0) return 0;
        var dropped = new ItemEntity(level, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, offer);
        if (outward == null) dropped.setDeltaMovement(0, 0, 0);
        else dropped.setDeltaMovement(outward.getStepX() * .15, .1, outward.getStepZ() * .15);
        dropped.setDefaultPickUpDelay();
        return level.addFreshEntity(dropped) ? count : 0;
    }

    /** Pin the physical endpoint but resolve a fresh sided capability before committing or refunding. */
    public static final class Peer {
        private final BooleanSupplier present;
        private final Supplier<GTItemHandler> lookup;

        private Peer(BooleanSupplier present, Supplier<GTItemHandler> lookup) {
            this.present = present;
            this.lookup = lookup;
        }

        public static @Nullable Peer bind(BooleanSupplier present, Supplier<GTItemHandler> lookup) {
            if (!present.getAsBoolean()) return null;
            var bound = TransferSource.bind(lookup.get(), present, lookup);
            return bound == null ? null : new Peer(present, bound);
        }

        public int insertStacked(ItemStack offered, BooleanSupplier open) {
            return ItemPipeTransferAdapter.transfer(
                            offered, lookup, () -> present.getAsBoolean() && open.getAsBoolean())
                    .accepted();
        }
    }

    public @Nullable Peer neighbor(Direction side, boolean minecarts) {
        var owner = context.owner();
        var level = owner.getLevel();
        var pos = owner.getBlockPos().relative(side);
        var face = side.getOpposite();
        if (level == null || !level.hasChunkAt(pos)) return null;
        var state = level.getBlockState(pos);
        if (minecarts && state.getBlock() instanceof BaseRailBlock) {
            var area = new AABB(pos);
            for (var cart : level.getEntitiesOfClass(AbstractMinecart.class, area)) {
                var peer = Peer.bind(
                        () -> cart.isAlive()
                                && cart.level() == level
                                && cart.getBoundingBox().intersects(area)
                                && level.hasChunkAt(pos)
                                && level.getBlockState(pos).getBlock() instanceof BaseRailBlock,
                        () -> BlockCapabilities.entityItemHandler(cart, face));
                if (peer != null) return peer;
            }
            return null;
        }
        var block = level.getBlockEntity(pos);
        if (block == owner || block != null && block.isRemoved()) return null;
        return Peer.bind(
                () -> level.hasChunkAt(pos)
                        && level.getBlockEntity(pos) == block
                        && (block == null ? level.getBlockState(pos) == state : !block.isRemoved()),
                () -> BlockCapabilities.itemHandler(level, pos, face));
    }

    /** Stacked destinations prefer an existing matching stack over a free slot. */
    public int pushStacked(Peer target, ItemStack stock) {
        return settle(stock, () -> target.insertStacked(stock, context::revalidate));
    }

    /** A positive minimum is one indivisible slot pair; FIFO outputs fill slots in order. */
    public int push(Peer target, ItemStack stock, int maximum, int minimumBatch, BooleanSupplier open) {
        if (maximum <= 0 || stock.getCount() < minimumBatch || !begin(stock)) return 0;
        try {
            var handler = target.lookup.get();
            if (handler == null) return 0;
            int moved = 0;
            for (int slot = 0, slots = handler.getSlots();
                    slot < slots && moved < maximum && !stock.isEmpty();
                    slot++) {
                if (!context.revalidate() || !open.getAsBoolean() || !target.present.getAsBoolean()) break;
                int probe = Math.min(stock.getCount(), stock.getMaxStackSize());
                if (minimumBatch == 0) probe = Math.min(probe, maximum - moved);
                var remainder = handler.insertItem(slot, stock.copyWithCount(probe), true);
                int amount = Math.min(maximum - moved, accepted(stock, probe, remainder));
                if (amount <= 0 || amount < minimumBatch) continue;
                var current = target.lookup.get();
                if (current == null
                        || slot >= current.getSlots()
                        || !target.present.getAsBoolean()
                        || !context.revalidate()
                        || !open.getAsBoolean()) break;
                int delivered = accepted(
                        stock,
                        amount,
                        current.insertItem(
                                slot,
                                stock.copyWithCount(amount),
                                false,
                                () -> target.present.getAsBoolean() && open.getAsBoolean() && context.revalidate()));
                if (delivered <= 0) continue;
                stock.shrink(delivered);
                moved += delivered;
                if (minimumBatch > 0) break;
            }
            return moved;
        } finally {
            finish();
        }
    }

    private static int accepted(ItemStack offer, int count, ItemStack remainder) {
        if (!remainder.isEmpty() && !StackCompat.sameItem(offer, remainder))
            throw new IllegalStateException("Item receiver returned a different stack");
        return ItemTransferAmounts.accepted(count, remainder.getCount());
    }

    public int pullFirst(Peer source, GTItemHandler destination) {
        return pull(source, destination, 64, true);
    }

    public int pull(Peer source, GTItemHandler destination, int maximum) {
        return pull(source, destination, maximum, false);
    }

    /** A simulation authorizes only the offered item, not whatever is in that slot on return. */
    private int pull(Peer source, GTItemHandler destination, int maximum, boolean firstOnly) {
        var handler = source.lookup.get();
        if (handler == null || !context.revalidate()) return 0;
        int moved = 0;
        for (int slot = 0, slots = handler.getSlots(); slot < slots && moved < maximum; slot++) {
            if (!context.revalidate() || !source.present.getAsBoolean()) break;
            int limit = Math.min(64, maximum - moved);
            var offer = handler.extractItem(slot, limit, true);
            if (offer.isEmpty() || offer.getCount() > limit) continue;
            // A foreign port may back even a simulated extraction with its current slot.
            var expected = offer.copy();
            var current = source.lookup.get();
            if (current == null
                    || slot >= current.getSlots()
                    || !source.present.getAsBoolean()
                    || !context.revalidate()) break;
            // Even resolving the source may close the inlet. Probe the live local view last,
            // then use it again after extraction, when any unaccepted items need a refund.
            var rest = GTItemHandlers.insertItem(destination, expected, true);
            int amount = accepted(expected, expected.getCount(), rest);
            if (amount <= 0) continue;
            var receipt = current.extractItem(slot, amount, false);
            if (receipt.isEmpty()) continue;
            int count = receipt.getCount();
            var remaining = context.revalidate() && count <= amount && StackCompat.sameItem(expected, receipt)
                    ? GTItemHandlers.insertItem(destination, receipt, false)
                    : receipt;
            moved += count - remaining.getCount();
            if (!remaining.isEmpty()) {
                int returned = source.insertStacked(remaining, () -> true);
                if (returned < remaining.getCount())
                    BlockContents.drop(context.owner(), remaining.copyWithCount(remaining.getCount() - returned));
                break;
            }
            if (firstOnly) break;
        }
        return moved;
    }
}
