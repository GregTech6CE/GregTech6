package gregtech.content.cover;

import gregtech.content.blockentity.energy.ZpmDischargerBlockEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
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

    private record Removal(ServerPlayer player, BlockEntity owner, List<ItemStack> covers) {
        private static final Removal NONE = new Removal(null, null, List.of());
    }

    private static final ThreadLocal<Deque<Removal>> REMOVALS = new ThreadLocal<>();

    private CoverDrops() {}

    public static void beginRemoval(ServerPlayer player, BlockEntity owner) {
        var removals = REMOVALS.get();
        if (removals == null) {
            removals = new ArrayDeque<>();
            REMOVALS.set(removals);
        }
        removals.push(owner == null ? Removal.NONE : new Removal(player, owner, new ArrayList<>()));
    }

    public static void endRemoval() {
        var removals = REMOVALS.get();
        if (removals == null) return;
        var removal = removals.pop();
        if (removals.isEmpty()) REMOVALS.remove();
        // If the break did not harvest its host, detached covers still use ordinary world drops.
        if (removal.covers().isEmpty()) return;
        var owner = removal.owner();
        for (var cover : removal.covers()) Block.popResource(owner.getLevel(), owner.getBlockPos(), cover);
    }

    public static List<ItemStack> appendRemovalDrops(
            ServerLevel level, BlockPos pos, BlockEntity owner, Entity breaker, List<ItemStack> drops) {
        var removals = REMOVALS.get();
        if (removals == null || owner == null) return drops;
        var removal = removals.peek();
        if (removal.owner() != owner
                || removal.player() != breaker
                || owner.getLevel() != level
                || !owner.getBlockPos().equals(pos)
                || removal.covers().isEmpty()) return drops;
        var combined = new ArrayList<>(drops);
        combined.addAll(removal.covers());
        removal.covers().clear();
        return combined;
    }

    public static void dropCover(BlockEntity owner, ItemStack cover) {
        if (cover == null || cover.isEmpty() || owner == null) return;
        var level = owner.getLevel();
        if (level == null || level.isClientSide) return;
        var removals = REMOVALS.get();
        var removal = removals == null ? null : removals.peek();
        if (removal != null && removal.owner() == owner) {
            removal.covers().add(cover);
            return;
        }
        Block.popResource(level, owner.getBlockPos(), cover);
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

    private static void keepMachineItemData(BlockEntity owner, CompoundTag tag) {
        for (String key : new ArrayList<>(tag.getAllKeys())) {
            if (key.equals("id") || key.equals("gt.mold.shape")) continue;
            if (owner instanceof ZpmDischargerBlockEntity && key.equals(ZpmDischargerBlockEntity.INVENTORY_KEY))
                continue;
            tag.remove(key);
        }
    }

    /** Called on block replacement, not chunk unload; clearing slots makes native drop paths idempotent. */
    public static void dropAll(BlockEntity owner) {
        if (owner.getLevel() == null || owner.getLevel().isClientSide) return;
        if (owner instanceof PanelCoverHost host)
            for (var side : net.minecraft.core.Direction.values()) {
                var cover = host.removeCover(side);
                if (!cover.isEmpty()) dropCover(owner, cover);
            }
        if (owner instanceof gregtech.content.logistics.LogisticsCoverHost host)
            host.logisticsCovers().dropAll();
    }

    public static List<ItemStack> capture(
            BlockState state, ServerLevel level, BlockEntity owner, List<ItemStack> drops) {
        if (owner == null
                || !net.minecraft.core.registries.BuiltInRegistries.BLOCK
                        .getKey(state.getBlock())
                        .getNamespace()
                        .equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) return drops;
        boolean machine = owner instanceof gregtech.content.blockentity.machine.HopperBlockEntity
                || owner instanceof gregtech.content.blockentity.tool.ProcessingToolBlockEntity
                || owner instanceof gregtech.content.blockentity.GTEnergyBlockEntity
                        && !(owner instanceof gregtech.content.blockentity.machine.TankBlockEntity)
                        && !(owner instanceof gregtech.content.blockentity.machine.LogisticsTankBlockEntity)
                        && !(owner instanceof gregtech.content.blockentity.machine.MultiblockTankControllerBlockEntity);
        for (var stack : drops) {
            if (!stack.is(state.getBlock().asItem())) continue;
            var tag = gregtech.bridge.stack.BlockEntityData.read(stack);
            if (tag == null) continue;
            // Preserve intentional contents of portable tanks, but never duplicate their covers.
            withoutCovers(tag);
            // Retain only the data that the corresponding machine restores on placement.
            if (machine) keepMachineItemData(owner, tag);
            boolean empty = tag.isEmpty() || tag.size() == 1 && tag.contains("id");
            if (empty) gregtech.bridge.stack.BlockEntityData.remove(stack);
            else gregtech.bridge.stack.BlockEntityData.write(stack, tag);
            // Engraving is part of the mold item; heat, contents and attached covers are not.
            if (owner instanceof gregtech.content.blockentity.machine.MoldBlockEntity mold)
                gregtech.content.block.machine.MoldItemData.withShape(stack, mold.getMoldShape());
        }
        return drops;
    }
}
