package gregtech.content.block.misc;

import gregtech.bridge.stack.NbtCompat;
import gregtech.engine.fluid.FluidAmount;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Extender/bridge state for covers, routed capabilities, machine controls and signals. */
public class ExtenderBlockEntity extends gregtech.content.blockentity.EnergyRelayBlockEntity
        implements gregtech.api.platform.machine.MachineControl.Provider,
                gregtech.engine.sensor.ProgressSources.Provider,
                gregtech.content.cover.PanelCoverHost,
                gregtech.engine.inventory.BlockContents {
    private static final gregtech.engine.logistics.RelayVisitSet<ExtenderBlockEntity> CONTROLS =
            new gregtech.engine.logistics.RelayVisitSet<>();
    private static final gregtech.engine.logistics.RelayVisitSet<ExtenderBlockEntity> SIGNALS =
            new gregtech.engine.logistics.RelayVisitSet<>();
    private final int[] previousSignals = new int[6];
    private int previousComparator;
    private final net.minecraft.world.item.ItemStack[] covers = {
        net.minecraft.world.item.ItemStack.EMPTY, net.minecraft.world.item.ItemStack.EMPTY,
                net.minecraft.world.item.ItemStack.EMPTY,
        net.minecraft.world.item.ItemStack.EMPTY, net.minecraft.world.item.ItemStack.EMPTY,
                net.minecraft.world.item.ItemStack.EMPTY
    };
    private final gregtech.content.cover.PanelCoverRuntime panels = new gregtech.content.cover.PanelCoverRuntime(this);

    @Override
    public gregtech.content.cover.PanelCoverRuntime panels() {
        return panels;
    }

    @Override
    public net.minecraft.world.item.ItemStack getCover(Direction side) {
        return covers[side.ordinal()];
    }

    @Override
    public boolean attachCover(Direction side, net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty()
                || !getCover(side).isEmpty()
                || !gregtech.content.cover.CoverItems.isCover(stack)
                || !panels.canAttach(side, stack)
                || !gregtech.content.cover.CoverAdmission.allowCover(this, side, stack)) return false;
        covers[side.ordinal()] = stack.copyWithCount(1);
        panels.attached(side);
        panels.afterTick();
        return true;
    }

    @Override
    public net.minecraft.world.item.ItemStack removeCover(Direction side) {
        var stack = getCover(side);
        covers[side.ordinal()] = net.minecraft.world.item.ItemStack.EMPTY;
        return panels.removed(side, stack);
    }

    @Override
    public void dropContents() {
        for (var side : Direction.values()) {
            gregtech.engine.inventory.BlockContents.drop(this, getCover(side));
            covers[side.ordinal()] = net.minecraft.world.item.ItemStack.EMPTY;
        }
    }

    private void saveCovers(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        for (var side : Direction.values())
            if (!getCover(side).isEmpty())
                tag.put("gt_cover_" + side.ordinal(), NbtCompat.saveItem(getCover(side), lookup));
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        saveCovers(tag, lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        for (var side : Direction.values())
            covers[side.ordinal()] = NbtCompat.readItem(tag.getCompound("gt_cover_" + side.ordinal()), lookup);
        panels.loaded();
    }

    /** Covers alone travel to the client; the rest of the state stays server-side. */
    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        saveCovers(tag, lookup);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        readMachine(tag, lookup);
    }

    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected boolean permitsItem(Direction side, net.minecraft.world.item.ItemStack stack) {
        return !panels.shuttered(side);
    }

    @Override
    protected boolean permitsFluid(Direction side, FluidAmount stack) {
        return !panels.shuttered(side);
    }

    public int coverStrongSignal(Direction query) {
        return panels.strongSignal(query.getOpposite());
    }

    public ExtenderBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.EXTENDER.get(), pos, state);
    }

    @Override
    protected Target target(Direction side) {
        if (getBlockState().getBlock() instanceof SourceExtenderBlock source) {
            var state = getBlockState();
            var front = state.getValue(SourceExtenderBlock.FACING);
            if (source.spec().bridge && side == null) return null;
            var exit = Direction.values()[
                    gregtech.engine.logistics.RelayRoutingRules.exit(
                            source.spec().bridge,
                            side == null ? -1 : side.ordinal(),
                            front.ordinal(),
                            state.getValue(SourceExtenderBlock.SECONDARY).ordinal())];
            return new Target(worldPosition.relative(exit), exit.getOpposite());
        }
        var front = getBlockState().getValue(ExtenderBlock.FACING);
        var second = getBlockState().getValue(ExtenderBlock.SECONDARY);
        var exit = Direction.values()[
                gregtech.engine.logistics.RelayRoutingRules.exit(
                        false, side == null ? -1 : side.ordinal(), front.ordinal(), second.ordinal())];
        return new Target(worldPosition.relative(exit), exit.getOpposite());
    }

    @Override
    protected boolean supportsItems() {
        return !(getBlockState().getBlock() instanceof SourceExtenderBlock source) || source.spec().items;
    }

    @Override
    protected boolean supportsFluids() {
        return !(getBlockState().getBlock() instanceof SourceExtenderBlock source) || source.spec().fluids;
    }

    public boolean universal() {
        return getBlockState().getBlock() instanceof SourceExtenderBlock source
                && source.spec().universal();
    }

    @Override
    protected boolean supportsEnergy() {
        return universal();
    }

    private <T> T controlOperation(
            Direction side,
            T absent,
            java.util.function.Function<gregtech.api.platform.machine.MachineControl, T> operation) {
        if (!universal() || level == null || isRemoved()) return absent;
        var visited = CONTROLS.get();
        if (!visited.add(this)) return absent;
        try {
            var destination = target(side);
            if (destination == null || !level.hasChunkAt(destination.position())) return absent;
            var control = gregtech.api.platform.machine.MachineControl.find(
                    level.getBlockEntity(destination.position()), destination.side());
            return control == null ? absent : operation.apply(control);
        } finally {
            visited.remove(this);
            if (visited.isEmpty()) CONTROLS.remove();
        }
    }

    private long progressOperation(Direction side, boolean maximum) {
        if (!universal() || level == null || isRemoved()) return 0;
        var visited = CONTROLS.get();
        if (!visited.add(this)) return 0;
        try {
            var destination = target(side);
            if (destination == null || !level.hasChunkAt(destination.position())) return 0;
            var progress = gregtech.engine.sensor.ProgressSources.find(
                    level.getBlockEntity(destination.position()), destination.side());
            return progress == null ? 0 : maximum ? progress.maximum() : progress.value();
        } finally {
            visited.remove(this);
            if (visited.isEmpty()) CONTROLS.remove();
        }
    }

    @Override
    public gregtech.engine.sensor.ProgressSources.Access progressSource(Direction side) {
        if (!universal() || (((SourceExtenderBlock) getBlockState().getBlock()).spec().bridge && side == null))
            return null;
        // Advertise the read-only face, not a cached endpoint or live machine-control feature.
        // Each observation retains progressOperation's cycle, removal and unloaded guards.
        return new gregtech.engine.sensor.ProgressSources.Access() {
            @Override
            public long value() {
                return progressOperation(side, false);
            }

            @Override
            public long maximum() {
                return progressOperation(side, true);
            }
        };
    }

    @Override
    public gregtech.api.platform.machine.MachineControl machineControl(Direction side) {
        if (!universal() || (((SourceExtenderBlock) getBlockState().getBlock()).spec().bridge && side == null))
            return null;
        return new gregtech.api.platform.machine.MachineControl() {

            // Resolve feature queries just like commands: targets can disappear, change or form a cycle.
            public boolean available() {
                return controlOperation(side, false, control -> control.available());
            }

            public boolean supportsSwitch() {
                return controlOperation(side, false, control -> control.supportsSwitch());
            }

            public boolean supportsProgress() {
                return controlOperation(side, false, control -> control.supportsProgress());
            }

            public boolean supportsMode() {
                return controlOperation(side, false, control -> control.supportsMode());
            }

            public int mode() {
                return controlOperation(side, 0, control -> control.mode());
            }

            public int setMode(int value) {
                return controlOperation(side, 0, control -> control.setMode(value));
            }

            public boolean enabled() {
                return controlOperation(side, false, control -> control.enabled());
            }

            public boolean setEnabled(boolean value) {
                return controlOperation(side, false, control -> control.setEnabled(value));
            }

            public boolean running() {
                return controlOperation(side, false, control -> control.running());
            }

            public boolean active() {
                return controlOperation(side, false, control -> control.active());
            }

            public long progress() {
                return progressOperation(side, false);
            }

            public long progressMax() {
                return progressOperation(side, true);
            }
        };
    }

    private int incoming(Direction direction, boolean comparator) {
        var pos = worldPosition.relative(direction);
        if (!level.hasChunkAt(pos)) return 0;
        var state = level.getBlockState(pos);
        if (comparator) {
            if (level.getBlockEntity(pos) instanceof ExtenderBlockEntity relay && relay.universal())
                return relay.comparator(direction.getOpposite());
            if (level.getBlockEntity(pos) instanceof DungeonPortalBlockEntity portal)
                return portal.comparator(direction.getOpposite());
            if (state.hasAnalogOutputSignal()) return state.getAnalogOutputSignal(level, pos);
        }
        return level.getSignal(pos, direction);
    }

    private int guardedSignal(java.util.function.IntSupplier read) {
        if (!universal() || level == null || isRemoved()) return 0;
        var visited = SIGNALS.get();
        if (!visited.add(this)) return 0;
        try {
            return net.minecraft.util.Mth.clamp(read.getAsInt(), 0, 15);
        } finally {
            visited.remove(this);
            if (visited.isEmpty()) SIGNALS.remove();
        }
    }

    /** Vanilla passes the opposite of the actual output face, just as GT6 did. */
    public int signal(Direction query) {
        if (gregtech.content.cover.PanelCover.of(getCover(query.getOpposite())) != null)
            return panels.signal(query.getOpposite());
        return guardedSignal(() -> {
            var source = (SourceExtenderBlock) getBlockState().getBlock();
            if (source.spec().bridge) return incoming(query.getOpposite(), false);
            var front = getBlockState().getValue(SourceExtenderBlock.FACING);
            if (query.getOpposite() != front) return incoming(front, false);
            int maximum = 0;
            for (var side : Direction.values()) if (side != front) maximum = Math.max(maximum, incoming(side, false));
            return maximum;
        });
    }

    /** Sided bridge comparator reads are available to other relays. Vanilla's block API is unsided. */
    public int comparator(Direction output) {
        return guardedSignal(() -> {
            var source = (SourceExtenderBlock) getBlockState().getBlock();
            if (!source.spec().bridge) return incoming(getBlockState().getValue(SourceExtenderBlock.FACING), true);
            if (output != null) return incoming(output.getOpposite(), true);
            int maximum = 0;
            for (var side : Direction.values()) maximum = Math.max(maximum, incoming(side, true));
            return maximum;
        });
    }

    @Override
    protected void tickServer(ServerLevel level) {
        panels.beforeTick();
        panels.afterTick();
        boolean changed = false;
        for (var side : Direction.values()) {
            int value = signal(side);
            if (previousSignals[side.ordinal()] != value) {
                previousSignals[side.ordinal()] = value;
                changed = true;
            }
        }
        int comparator = comparator(null);
        if (previousComparator != comparator) {
            previousComparator = comparator;
            changed = true;
        }
        if (changed) {
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }
}
