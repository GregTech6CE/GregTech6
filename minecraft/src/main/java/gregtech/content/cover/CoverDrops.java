package gregtech.content.cover;

import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.ProtocolSlot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Detaches covers on removal and includes them in their host's player-break loot. */
public final class CoverDrops {
    /** A machine shell does not carry its working state. Opt in only fields restored on placement. */
    public interface Machine {
        Machine EMPTY_SHELL = new Machine() {};

        default boolean keepsMachineItemField(String key) {
            return false;
        }
    }

    private static final class Harvest {
        final ServerPlayer player;
        final BlockEntity owner;
        final ServerLevel level;
        final BlockPos pos;
        final List<ItemStack> covers = new ArrayList<>();
        boolean settling;

        Harvest(ServerPlayer player, BlockEntity owner, ServerLevel level, BlockPos pos) {
            this.player = player;
            this.owner = owner;
            this.level = level;
            this.pos = pos;
        }

        boolean matches(Level level, @Nullable BlockPos pos, @Nullable BlockEntity owner, Player player) {
            if (this.player != player || this.level != level) return false;
            if (owner != null) {
                return this.owner == owner && (pos == null || this.pos.equals(pos));
            }
            return pos != null && this.pos.equals(pos);
        }
    }

    private static final class ExplosionDropState {
        final ServerLevel level;
        final BlockPos pos;
        final Explosion explosion;
        final boolean canDrop;
        boolean recorded;
        boolean hostDropped;

        ExplosionDropState(ServerLevel level, BlockPos pos, Explosion explosion, boolean canDrop) {
            this.level = level;
            this.pos = pos;
            this.explosion = explosion;
            this.canDrop = canDrop;
        }
    }

    /**
     * Mutable drop list whose trailing elements are detached covers appended after host loot.
     * {@link gregtech.content.tool.EnchantmentHarvest} only smelts the prefix before {@code baseCount}.
     */
    private static final class HarvestDropList extends ArrayList<ItemStack> {
        private final int baseCount;

        HarvestDropList(List<ItemStack> baseDrops, List<ItemStack> covers) {
            super(baseDrops.size() + covers.size());
            addAll(baseDrops);
            this.baseCount = baseDrops.size();
            addAll(covers);
        }

        int baseCount() {
            return baseCount;
        }
    }

    private static final ThreadLocal<Deque<Harvest>> HARVESTS = new ThreadLocal<>();
    private static final ThreadLocal<Deque<BlockEntity>> SUPPRESSED_DROPS = new ThreadLocal<>();
    private static final ThreadLocal<IdentityHashMap<BlockEntity, ExplosionDropState>> EXPLOSION_DROPS =
            new ThreadLocal<>();

    private CoverDrops() {}

    public static void beginPlayerHarvest(ServerPlayer player, BlockEntity owner) {
        if (player == null || owner == null || !(owner.getLevel() instanceof ServerLevel serverLevel)) return;
        var harvests = HARVESTS.get();
        if (harvests == null) {
            harvests = new ArrayDeque<>();
            HARVESTS.set(harvests);
        }
        harvests.push(
                new Harvest(player, owner, serverLevel, owner.getBlockPos().immutable()));
    }

    /**
     * Completes the {@code onDestroyedByPlayer} phase. Failed removals and uncovered hosts clear
     * immediately; hosts that actually detached covers remain staged for {@code getDrops}/{@code playerDestroy}.
     */
    public static void finishOrAbortHarvest(ServerPlayer player, BlockEntity owner, boolean removed) {
        var harvests = HARVESTS.get();
        if (harvests == null || harvests.isEmpty()) return;
        for (Iterator<Harvest> it = harvests.iterator(); it.hasNext(); ) {
            var harvest = it.next();
            if (harvest.owner != owner || harvest.player != player) continue;
            if (removed && !harvest.covers.isEmpty()) return;
            it.remove();
            if (harvests.isEmpty()) HARVESTS.remove();
            popCovers(harvest);
            return;
        }
    }

    /** Marks the matching staged harvest as entering final {@code playerDestroy} settlement. */
    public static void enterPlayerDestroy(Level level, BlockPos pos, @Nullable BlockEntity owner, Player player) {
        var harvests = HARVESTS.get();
        if (harvests == null || harvests.isEmpty()) return;
        for (var harvest : harvests) {
            if (harvest.matches(level, pos, owner, player)) {
                harvest.settling = true;
                return;
            }
        }
    }

    /** Flushes any staged covers that were not consumed during {@code playerDestroy}. */
    public static void finishPlayerHarvest(Level level, BlockPos pos, @Nullable BlockEntity owner, Player player) {
        var harvests = HARVESTS.get();
        if (harvests == null || harvests.isEmpty()) return;
        for (Iterator<Harvest> it = harvests.iterator(); it.hasNext(); ) {
            var harvest = it.next();
            if (!harvest.matches(level, pos, owner, player)) continue;
            it.remove();
            if (harvests.isEmpty()) HARVESTS.remove();
            popCovers(harvest);
            return;
        }
    }

    /** Safety net for callers that invoke {@code onDestroyedByPlayer(..., true, ...)} without {@code playerDestroy}. */
    public static void flushStaleHarvests(ServerLevel level) {
        var explosionDrops = EXPLOSION_DROPS.get();
        if (explosionDrops != null) {
            explosionDrops.values().removeIf(state -> state.level == level);
            if (explosionDrops.isEmpty()) EXPLOSION_DROPS.remove();
        }
        var harvests = HARVESTS.get();
        if (harvests == null || harvests.isEmpty()) return;
        for (Iterator<Harvest> it = harvests.iterator(); it.hasNext(); ) {
            var harvest = it.next();
            if (harvest.level != level) continue;
            it.remove();
            popCovers(harvest);
        }
        if (harvests.isEmpty()) HARVESTS.remove();
    }

    public static void clearStaleHarvests() {
        HARVESTS.remove();
        SUPPRESSED_DROPS.remove();
        EXPLOSION_DROPS.remove();
    }

    /**
     * Appends staged covers during formal {@code playerDestroy} settlement only.
     * Queries outside {@code playerDestroy} (previews or direct {@code Block.dropResources} calls)
     * leave staged covers untouched so every removal has a single delivery exit without duplication.
     */
    public static List<ItemStack> appendHarvestDrops(
            ServerLevel level,
            @Nullable BlockPos pos,
            @Nullable BlockEntity owner,
            @Nullable Entity breaker,
            List<ItemStack> drops) {
        var harvests = HARVESTS.get();
        if (harvests == null || harvests.isEmpty() || owner == null || !(breaker instanceof ServerPlayer player))
            return drops;
        for (Iterator<Harvest> it = harvests.iterator(); it.hasNext(); ) {
            var harvest = it.next();
            if (!harvest.matches(level, pos, owner, player)) continue;
            if (!harvest.settling) return drops;
            it.remove();
            if (harvests.isEmpty()) HARVESTS.remove();
            if (harvest.covers.isEmpty()) return drops;
            var combined = new HarvestDropList(drops, harvest.covers);
            harvest.covers.clear();
            return combined;
        }
        return drops;
    }

    static boolean hasPlayerHarvest(@Nullable BlockEntity owner) {
        if (owner == null) return false;
        var harvests = HARVESTS.get();
        if (harvests == null || harvests.isEmpty()) return false;
        for (var harvest : harvests) if (harvest.owner == owner) return true;
        return false;
    }

    /**
     * Registers an active explosion's {@code canDropFromExplosion} check for {@code owner}.
     * Repeated checks for the same host and explosion instance remain idempotent so an extra
     * probe inside a drop callback cannot reset an already-recorded drop result.
     */
    static void beginExplosionDropCheck(
            ServerLevel level, BlockPos pos, BlockEntity owner, Explosion explosion, boolean canDrop) {
        var map = EXPLOSION_DROPS.get();
        if (map == null) {
            map = new IdentityHashMap<>();
            EXPLOSION_DROPS.set(map);
        }
        var existing = map.get(owner);
        if (existing != null
                && existing.explosion == explosion
                && existing.level == level
                && existing.pos.equals(pos)) {
            return;
        }
        map.put(owner, new ExplosionDropState(level, pos.immutable(), explosion, canDrop));
    }

    /**
     * Records the explosion's own first {@code getDrops} result for {@code owner}.
     * Subsequent extra queries on the same entity (e.g., from a drop callback) are ignored.
     */
    static void recordExplosionDropQuery(
            ServerLevel level, @Nullable BlockPos pos, BlockEntity owner, boolean hostDropped) {
        var map = EXPLOSION_DROPS.get();
        if (map == null) return;
        var state = map.get(owner);
        if (state == null
                || !state.canDrop
                || state.recorded
                || state.level != level
                || (pos != null && !state.pos.equals(pos))) return;
        state.recorded = true;
        state.hostDropped = hostDropped;
    }

    static boolean consumeExplosionHostDropped(
            ServerLevel level, BlockPos pos, BlockEntity owner, Explosion explosion) {
        var map = EXPLOSION_DROPS.get();
        if (map == null) return false;
        var state = map.remove(owner);
        if (map.isEmpty()) EXPLOSION_DROPS.remove();
        return state != null
                && state.explosion == explosion
                && state.level == level
                && state.pos.equals(pos)
                && state.canDrop
                && state.hostDropped;
    }

    /** Runs a host-destroying action whose attached covers must vanish with the host rather than pop out. */
    public static void withoutDrops(@Nullable BlockEntity owner, Runnable removal) {
        if (owner == null) {
            removal.run();
            return;
        }
        var stack = SUPPRESSED_DROPS.get();
        if (stack == null) {
            stack = new ArrayDeque<>();
            SUPPRESSED_DROPS.set(stack);
        }
        stack.push(owner);
        try {
            removal.run();
        } finally {
            stack.removeFirstOccurrence(owner);
            if (stack.isEmpty()) SUPPRESSED_DROPS.remove();
        }
    }

    /** Boolean variant of {@link #withoutDrops(BlockEntity, Runnable)}. */
    public static boolean withoutDrops(@Nullable BlockEntity owner, BooleanSupplier removal) {
        if (owner == null) return removal.getAsBoolean();
        var stack = SUPPRESSED_DROPS.get();
        if (stack == null) {
            stack = new ArrayDeque<>();
            SUPPRESSED_DROPS.set(stack);
        }
        stack.push(owner);
        try {
            return removal.getAsBoolean();
        } finally {
            stack.removeFirstOccurrence(owner);
            if (stack.isEmpty()) SUPPRESSED_DROPS.remove();
        }
    }

    public static boolean isDropSuppressed(@Nullable BlockEntity owner) {
        if (owner == null) return false;
        var stack = SUPPRESSED_DROPS.get();
        if (stack == null || stack.isEmpty()) return false;
        for (var suppressed : stack) if (suppressed == owner) return true;
        return false;
    }

    /** Number of leading drops eligible for Fire Aspect III harvest smelting (excludes appended covers). */
    public static int smeltablePrefix(List<ItemStack> drops) {
        return drops instanceof HarvestDropList list ? Math.min(list.baseCount(), list.size()) : drops.size();
    }

    public static void dropCover(BlockEntity owner, ItemStack cover) {
        if (cover == null || cover.isEmpty() || owner == null) return;
        var level = owner.getLevel();
        if (level == null || level.isClientSide) return;
        var harvests = HARVESTS.get();
        if (harvests != null) {
            for (var harvest : harvests) {
                if (harvest.owner == owner) {
                    harvest.covers.add(cover);
                    return;
                }
            }
        }
        Block.popResource(level, owner.getBlockPos(), cover);
    }

    private static void popCovers(Harvest harvest) {
        if (harvest.covers.isEmpty()) return;
        for (var cover : harvest.covers) Block.popResource(harvest.level, harvest.pos, cover);
        harvest.covers.clear();
    }

    public static void saveRuntime(BlockEntity owner, CompoundTag tag) {
        if (!ComponentCoverFallback.ownClass(owner) || !(owner instanceof PanelCoverHost host)) return;
        if (host.hasAttachedCovers())
            tag.putBoolean("gt.cover.stopped", host.panels().stopped());
    }

    public static void loadRuntime(BlockEntity owner, CompoundTag tag) {
        if (ComponentCoverFallback.ownClass(owner)
                && owner instanceof PanelCoverHost host
                && tag.contains("gt.cover.stopped")) host.panels().restoreStopped(tag.getBoolean("gt.cover.stopped"));
    }

    private static boolean coverKey(String key) {
        return key.startsWith("gt_cover_")
                || key.startsWith("gt.battery_cover_")
                || key.startsWith("gt.logistics.cover.")
                || key.equals("gt.component_covers")
                || key.equals("gt.cover.stopped");
    }

    public static CompoundTag withoutCovers(CompoundTag tag) {
        for (String key : new ArrayList<>(tag.getAllKeys())) if (coverKey(key)) tag.remove(key);
        return tag;
    }

    private static void keepMachineItemData(Machine machine, CompoundTag tag) {
        for (String key : new ArrayList<>(tag.getAllKeys())) {
            if (key.equals("id") || machine.keepsMachineItemField(key)) continue;
            tag.remove(key);
        }
    }

    /** Called on block replacement, not chunk unload; clears every attached cover without live-host side effects. */
    public static void dropAll(BlockEntity owner) {
        clearAll(owner, true);
    }

    /** Clears every attached cover on whole-host removal, optionally emitting detached drops. */
    public static void clearAll(BlockEntity owner, boolean emitDrops) {
        if (owner.getLevel() == null || owner.getLevel().isClientSide) return;
        if (owner instanceof PanelCoverHost host) host.clearCoversOnRemoval(emitDrops);
        if (owner instanceof gregtech.content.logistics.LogisticsCoverHost host)
            host.logisticsCovers().clear(emitDrops);
        ComponentCoverFallback.removing(owner);
    }

    public static List<ItemStack> capture(
            BlockState state, ServerLevel level, BlockEntity owner, List<ItemStack> drops) {
        if (owner == null
                || !net.minecraft.core.registries.BuiltInRegistries.BLOCK
                        .getKey(state.getBlock())
                        .getNamespace()
                        .equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) return drops;
        for (var stack : drops) {
            if (!stack.is(state.getBlock().asItem())) continue;
            var tag = gregtech.bridge.stack.BlockEntityData.read(stack);
            if (tag == null) continue;
            // Preserve intentional contents of portable tanks, but never duplicate their covers.
            withoutCovers(tag);
            // Retain only the data that the corresponding machine restores on placement.
            var machine = ProtocolSlot.DROPS.find(owner, null);
            if (machine == null && owner instanceof MachineBlockEntity) machine = Machine.EMPTY_SHELL;
            if (machine != null) keepMachineItemData(machine, tag);
            boolean empty = tag.isEmpty() || tag.size() == 1 && tag.contains("id");
            if (empty) gregtech.bridge.stack.BlockEntityData.remove(stack);
            else gregtech.bridge.stack.BlockEntityData.write(stack, tag);
        }
        return drops;
    }
}
