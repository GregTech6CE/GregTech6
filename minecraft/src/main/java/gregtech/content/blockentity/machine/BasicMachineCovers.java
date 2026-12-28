package gregtech.content.blockentity.machine;

import gregtech.content.cover.ComponentCoverRuntime;
import gregtech.content.cover.CoverAttachmentBehaviors;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverStore;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.cover.CoverUtilityBehaviors.FilterAction;
import gregtech.content.cover.MachineCoverSpec;
import gregtech.content.cover.PanelCover;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.machine.ControlPanel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Cover lifecycle, controller inputs and redstone outputs of a basic machine. */
final class BasicMachineCovers {
    private final MachineBlockEntity machine;
    private final CoverStore store;
    private final ControlPanel control;

    <T extends MachineBlockEntity & RecipePanels> BasicMachineCovers(T machine, ControlPanel control) {
        this.control = control;
        this.machine = machine;
        this.store = new CoverStore(machine);
    }

    PanelCoverRuntime panels() {
        return store.panels();
    }

    ItemStack get(Direction side) {
        return store.get(side);
    }

    boolean attach(Direction side, ItemStack stack) {
        return store.attach(side, stack);
    }

    ItemStack remove(Direction side) {
        return store.remove(side);
    }

    void drop() {
        store.drop();
    }

    void save(CompoundTag tag, HolderLookup.Provider lookup) {
        store.save(tag, lookup);
    }

    void load(CompoundTag tag, HolderLookup.Provider lookup) {
        store.load(tag, lookup);
    }

    boolean needsWorkProbe() {
        for (ItemStack stack : store.faces()) {
            var spec = MachineCoverSpec.of(stack);
            if (spec == MachineCoverSpec.POSSIBLE
                    || spec == MachineCoverSpec.AUTOMATIC
                    || PanelCover.of(stack) == PanelCover.STATUS) return true;
        }
        return false;
    }

    void beginTick() {
        control.beginTick();
        machine.panels().beforeTick();
    }

    void tick(Level level, BlockPos pos) {
        if (machine.panels().stopped()) return;
        for (Direction side : Direction.values()) {
            String id = coverId(side);
            if (id == null) continue;
            if (!machine.canMutate()) return;
            switch (id) {
                case CoverItems.PUMP, CoverItems.CONVEYOR, CoverItems.ROBOT_ARM ->
                    ComponentCoverRuntime.tick(machine, side, level.getGameTime());
                // The drain and vent use the persisted machine clock in place of the GT6 global clock.
                case CoverAttachmentBehaviors.DRAIN ->
                    CoverAttachmentBehaviors.tickDrain(
                            level, pos, side, machine.componentFluids(side), control.ticks());
                case CoverAttachmentBehaviors.AIR_VENT ->
                    CoverAttachmentBehaviors.tickVent(level, pos, side, machine.componentFluids(side), control.ticks());
                default -> {
                    continue;
                }
            }
            if (!machine.context.revalidate()) return;
        }
    }

    boolean hasRedstoneCover() {
        for (Direction side : Direction.values()) {
            String id = coverId(side);
            var spec = MachineCoverSpec.of(machine.getCover(side));
            if (spec != null && spec.detector()) return true;
            if (CoverItems.REDSTONE_TORCH.equals(id) || CoverItems.REDSTONE_REPEATER.equals(id)) return true;
        }
        return false;
    }

    boolean configureControl(Direction side, boolean cutter, Level level, BlockPos pos) {
        var stack = machine.getCover(side);
        var spec = MachineCoverSpec.of(stack);
        if (spec == null || (cutter ? !spec.detector() : !spec.invertible())) return false;
        if (level != null && level.isClientSide) return true;
        String key = cutter ? "gt.cover.strong" : "gt.cover.inverted";
        var tag = CoverStackData.readOrEmpty(stack);
        tag.putBoolean(key, !tag.getBoolean(key));
        CoverStackData.write(stack, tag);
        syncCover(level, pos);
        if (machine.canMutate()) machine.panels().afterTick();
        return true;
    }

    int tagSelectorCircuit() {
        for (Direction side : Direction.values()) {
            if (!CoverItems.TAG_SELECTOR.equals(coverId(side))) continue;
            ItemStack cover = machine.getCover(side);
            int tag = CoverItems.selectorTag(cover);
            if (tag >= 0) return tag;
            CompoundTag nbt = CoverStackData.read(cover);
            if (nbt != null && nbt.contains("gt.circuit")) return nbt.getInt("gt.circuit");
            return -1; // Selector present but not configured.
        }
        return -2; // No selector circuit cover.
    }

    boolean itemFilterPermits(Direction side, ItemStack candidate, Level level) {
        return CoverUtilityBehaviors.itemFilterPermits(
                machine.getCover(side), machine.panels().stopped(), candidate, level.registryAccess());
    }

    boolean fluidFilterPermits(Direction side, FluidAmount candidate, Level level) {
        return CoverUtilityBehaviors.fluidFilterPermits(
                machine.getCover(side), machine.panels().stopped(), candidate, level.registryAccess());
    }

    ItemStack itemFilter(Direction side, Level level) {
        return CoverUtilityBehaviors.itemFilter(machine.getCover(side), level.registryAccess());
    }

    FluidAmount fluidFilter(Direction side, Level level) {
        return CoverUtilityBehaviors.fluidFilter(machine.getCover(side), level.registryAccess());
    }

    /**
     * The right-click that stores a filter template. The client decides from the same rule
     * without writing the cover, and the server re-syncs the machine only when the stored filter
     * actually changed.
     */
    boolean clickFilter(Direction side, ItemStack held, Level level, BlockPos pos) {
        String id = coverId(side);
        if (level == null || id == null || held == null || held.isEmpty()) return false;
        ItemStack stack = machine.getCover(side);
        if (CoverUtilityBehaviors.FILTER_ITEM.equals(id)) {
            return CoverUtilityBehaviors.clickItemFilter(stack, held, level, () -> syncCover(level, pos));
        }
        if (CoverUtilityBehaviors.FILTER_FLUID.equals(id)) {
            FluidAmount fluid = gregtech.content.cover.UtilityCoverInteraction.sample(held);
            if (level.isClientSide)
                return CoverUtilityBehaviors.canSetFluidFilter(stack, fluid, level.registryAccess());
            if (!CoverUtilityBehaviors.setFluidFilter(stack, fluid, level.registryAccess())) return false;
            syncCover(level, pos);
            return true;
        }
        return false;
    }

    boolean configureFilter(Direction side, FilterAction action, Level level, BlockPos pos) {
        String id = coverId(side);
        if (!CoverUtilityBehaviors.FILTER_ITEM.equals(id) && !CoverUtilityBehaviors.FILTER_FLUID.equals(id))
            return false;
        if (level != null && level.isClientSide) return true;
        action.apply(machine.getCover(side));
        syncCover(level, pos);
        return true;
    }

    void syncCover(Level level, BlockPos pos) {
        machine.setChanged();
        if (level != null) level.sendBlockUpdated(pos, machine.getBlockState(), machine.getBlockState(), 3);
    }

    private String coverId(Direction side) {
        return CoverItems.behavior(machine.getCover(side));
    }
}
