package gregtech.content.block.misc;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.platform.machine.PartKey;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.cover.CoverAdmission;
import gregtech.content.cover.CoverDrops;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.machine.MachineControls;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Packet input, standard machine cover hosting, control switch, and persistence shared by automatic tools. */
public abstract class AutoToolBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy, CoverDrops.Machine, PanelCoverHost, MachineControl.Provider, BlockContents {
    protected long energy;
    protected boolean stopped;
    private final ItemStack[] covers = {
        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
    };
    private static final PartKey<PanelCoverRuntime> PANELS = new PartKey<>("gt6ce:panels", PanelCoverRuntime.class);
    private static final PartKey<MachineControl> CONTROL = new PartKey<>("gt6ce:control", MachineControl.class);
    private final PanelCoverRuntime panels = parts.add(PANELS, c -> new PanelCoverRuntime(this));
    private final MachineControl control = parts.add(
            CONTROL,
            c -> MachineControls.switchable(
                    c, () -> !stopped, value -> setStopped(!value), this::isControlRunning, this::isActive));

    protected AutoToolBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, StateFormat.FLAT);
    }

    protected abstract EnergyType energyType();

    protected abstract void operateTool();

    @Override
    protected final void tickServer(ServerLevel level) {
        panels.beforeTick();
        if (canMutate()) operateTool();
        if (canMutate()) panels.afterTick();
    }

    public Direction facing() {
        return getBlockState().getValue(AutoToolBlock.FACING);
    }

    public long input() {
        return ((AutoToolBlock) getBlockState().getBlock()).input();
    }

    public int quality() {
        return ((AutoToolBlock) getBlockState().getBlock()).quality();
    }

    public boolean stopped() {
        return stopped;
    }

    public void setStopped(boolean value) {
        if (stopped == value) return;
        stopped = value;
        syncMachineToClient();
    }

    public long storedEnergy() {
        return energy;
    }

    /** Short name of the accepted energy type, e.g. {@code EU} or {@code KU}. */
    public String energyUnit() {
        return energyType().name();
    }

    /** True while the tool is visibly working; drives the shared three-state row. */
    public abstract boolean isActive();

    protected boolean isControlRunning() {
        return !stopped && (energy > 0 || isActive());
    }

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control;
    }

    @Override
    public PanelCoverRuntime panels() {
        return panels;
    }

    @Override
    public ItemStack getCover(Direction side) {
        return side == null ? ItemStack.EMPTY : covers[side.ordinal()];
    }

    @Override
    public boolean attachCover(Direction side, ItemStack stack) {
        if (side == null
                || stack.isEmpty()
                || !getCover(side).isEmpty()
                || !CoverItems.isCover(stack)
                || !panels.canAttach(side, stack)
                || !CoverAdmission.allowCover(this, side, stack)) {
            return false;
        }
        covers[side.ordinal()] = stack.copyWithCount(1);
        panels.attached(side);
        panels.afterTick();
        return true;
    }

    @Override
    public ItemStack removeCover(Direction side) {
        if (side == null) return ItemStack.EMPTY;
        ItemStack stack = getCover(side);
        if (stack.isEmpty()) return ItemStack.EMPTY;
        covers[side.ordinal()] = ItemStack.EMPTY;
        return panels.removed(side, stack);
    }

    @Override
    public void dropContents() {
        for (Direction side : Direction.values()) {
            ItemStack cover = getCover(side);
            if (!cover.isEmpty()) {
                covers[side.ordinal()] = ItemStack.EMPTY;
                BlockContents.drop(this, panels.removed(side, cover));
            }
        }
    }

    /** Same state and stored readout as Jade, reused by the magnifying glass. */
    public Component statusDescription() {
        return Component.translatable("jade.gt6ce.omni.state", stateLabel())
                .append("  ")
                .append(Component.translatable("jade.gt6ce.omni.stored", storedEnergy(), energyUnit()));
    }

    private Component stateLabel() {
        return Component.translatable("jade.gt6ce.omni." + (stopped ? "disabled" : isActive() ? "working" : "waiting"));
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return !emitting && type == energyType();
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return List.of(energyType());
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, Direction side, boolean theoretical) {
        return isEnergyType(type, side, false)
                && (theoretical || (!stopped && (side == null || !panels.shuttered(side))))
                && acceptsSide(side);
    }

    protected abstract boolean acceptsSide(Direction side);

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        return isEnergyAcceptingFrom(type, side, false) ? 1 : 0;
    }

    @Override
    public long getEnergyOffered(EnergyType type, Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return input();
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return 0;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putLong("gt.energy", energy);
        tag.putBoolean("gt.stopped", stopped);
        for (Direction side : Direction.values()) {
            ItemStack cover = getCover(side);
            if (!cover.isEmpty()) {
                tag.put("gt_cover_" + side.ordinal(), NbtCompat.saveItem(cover, lookup));
            }
        }
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        energy = Math.max(0, tag.getLong("gt.energy"));
        stopped = tag.getBoolean("gt.stopped");
        for (Direction side : Direction.values()) {
            String key = "gt_cover_" + side.ordinal();
            covers[side.ordinal()] =
                    tag.contains(key) ? NbtCompat.readItem(tag.getCompound(key), lookup) : ItemStack.EMPTY;
        }
        panels.loaded();
    }
}
