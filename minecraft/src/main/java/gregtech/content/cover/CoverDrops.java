package gregtech.content.cover;

import gregtech.content.blockentity.energy.ZpmDischargerBlockEntity;
import gregtech.content.tool.PlayerBlockHarvest;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Detaches covers on removal and includes them in their host's player-break loot. */
public final class CoverDrops {
    private CoverDrops() {}

    public static void dropCover(BlockEntity owner, ItemStack cover) {
        if (cover == null || cover.isEmpty() || owner == null) return;
        var level = owner.getLevel();
        if (level == null || level.isClientSide) return;
        if (!PlayerBlockHarvest.deferRemovalDrop(owner, cover)) Block.popResource(level, owner.getBlockPos(), cover);
    }

    /** Reads the items the normal removal path will detach, without changing the host. */
    public static List<ItemStack> preview(@Nullable BlockEntity owner) {
        var drops = new ArrayList<ItemStack>();
        if (owner instanceof PanelCoverHost host)
            for (var side : Direction.values()) addDetached(drops, host.getCover(side));
        if (owner instanceof gregtech.content.logistics.LogisticsCoverHost host)
            for (var side : Direction.values())
                addDetached(drops, host.logisticsCovers().get(side));
        return drops;
    }

    private static void addDetached(List<ItemStack> drops, ItemStack cover) {
        if (!cover.isEmpty()) drops.add(CoverStackData.detached(cover));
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
            for (var side : Direction.values()) {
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
            var tag = gregtech.engine.stack.BlockEntityData.read(stack);
            if (tag == null) continue;
            // Preserve intentional contents of portable tanks, but never duplicate their covers.
            withoutCovers(tag);
            // Retain only the data that the corresponding machine restores on placement.
            if (machine) keepMachineItemData(owner, tag);
            boolean empty = tag.isEmpty() || tag.size() == 1 && tag.contains("id");
            if (empty) gregtech.engine.stack.BlockEntityData.remove(stack);
            else gregtech.engine.stack.BlockEntityData.write(stack, tag);
            // Engraving is part of the mold item; heat, contents and attached covers are not.
            if (owner instanceof gregtech.content.blockentity.machine.MoldBlockEntity mold)
                gregtech.content.block.machine.MoldItemData.withShape(stack, mold.getMoldShape());
        }
        return drops;
    }
}
