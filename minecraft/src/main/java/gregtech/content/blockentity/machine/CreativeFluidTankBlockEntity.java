package gregtech.content.blockentity.machine;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.ModelValues;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.ComponentCoverStorage;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.menu.CreativeFluidTankMenu;
import gregtech.engine.tool.GTToolHelper;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Creative infinite fluid tank block entity.
 *
 * <p>Supplies an inexhaustible stream of its locked fluid via standard {@link GTFluidHandler}
 * capabilities without ever melting down or corroding. Once locked, matching fluid insertions are
 * accepted and voided while empty tanks and mismatched fluids are rejected. The locked fluid is
 * configured exclusively through its GUI (Creative mode only).</p>
 */
public final class CreativeFluidTankBlockEntity extends MachineBlockEntity
        implements AutoOutputFluidTank, MenuProvider {
    private static final String NBT_AUTO_OUTPUT = "gt.auto_output";
    public static final ModelValues.Key<FluidAmount> MODEL_FLUID = ModelValues.key();

    private final ComponentCoverStorage componentCovers = new ComponentCoverStorage(this);
    private FluidAmount lockedFluid = FluidAmount.EMPTY;
    private boolean autoOutput;
    private boolean fluidAccessKnown;
    private int blockedFluidMask;

    public CreativeFluidTankBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.CREATIVE_FLUID_TANK.get(), pos, state, StateFormat.FLAT);
        exposeFluids(this::fluidPort);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        componentCovers.tick();
        if (canMutate() && autoOutput && !lockedFluid.isEmpty()) {
            autoOutputFluid(lockedFluid);
        }
    }

    private void autoOutputFluid(FluidAmount fluid) {
        if (level == null) return;
        FluidAmount offered = fluid.withAmount(Integer.MAX_VALUE);
        for (Direction side : AutoOutputFluidTank.outputDirections(fluid.fluid())) {
            BlockPos targetPos = worldPosition.relative(side);
            if (!level.hasChunkAt(targetPos)) continue;
            BlockEntity be = level.getBlockEntity(targetPos);
            if (be == null || be.isRemoved() || be instanceof CreativeFluidTankBlockEntity) continue;
            if (AutoOutputFluidTank.blocksGasReturn(fluid.fluid(), side, be)) continue;
            BooleanSupplier open = () ->
                    autoOutput && lockedFluid == fluid && ComponentCoverAccess.allowsFluid(this, side, offered, false);
            if (!open.getAsBoolean()) continue;
            if (be instanceof FluidPipeBlockEntity) {
                BlockState pipeState = level.getBlockState(targetPos);
                if (!pipeState.getValue(FluidPipeBlock.propFor(side.getOpposite()))) continue;
                if (FluidNetworkSources.offerFrom(this, be, side.getOpposite(), offered, null, open)) continue;
            }
            GTFluidHandler target = BlockCapabilities.fluidHandler(be, side.getOpposite());
            if (!context.revalidate() || !autoOutput || lockedFluid != fluid) break;
            if (target == null
                    || be.isRemoved()
                    || !level.hasChunkAt(targetPos)
                    || level.getBlockEntity(targetPos) != be) continue;
            target.fill(offered, FluidAction.EXECUTE, () -> context.revalidate() && open.getAsBoolean());
            if (!context.revalidate() || !autoOutput || lockedFluid != fluid) break;
        }
    }

    public FluidAmount lockedFluid() {
        return lockedFluid;
    }

    public void setLockedFluid(@Nullable FluidAmount fluid) {
        if (!permitsWorldTransfer(true)) return;
        FluidAmount next = CreativeFluidTankData.normalize(fluid);
        if (lockedFluid.sameFluid(next) && lockedFluid.isEmpty() == next.isEmpty()) return;
        lockedFluid = next;
        onContentsChanged();
    }

    public boolean isAutoOutput() {
        return autoOutput;
    }

    public void toggleAutoOutput() {
        if (!permitsWorldTransfer(true)) return;
        autoOutput = !autoOutput;
        onContentsChanged();
    }

    // ── PanelCoverHost ───────────────────────────────────────────────────────

    @Override
    public ItemStack getCover(Direction side) {
        return componentCovers.get(side);
    }

    @Override
    public boolean attachCover(Direction side, ItemStack stack) {
        return componentCovers.attach(side, stack);
    }

    @Override
    public ItemStack removeCover(Direction side) {
        return componentCovers.remove(side);
    }

    @Override
    public void clearCoversOnRemoval(boolean emitDrops) {
        componentCovers.clear(emitDrops);
    }

    @Override
    public boolean isCoverShuttered(Direction side) {
        return !componentCovers.get(side).isEmpty() && componentCovers.panels().shuttered(side);
    }

    @Override
    public boolean isCoverStopped() {
        return componentCovers.hasCovers() && componentCovers.panels().stopped();
    }

    @Override
    public PanelCoverRuntime panels() {
        return componentCovers.panels();
    }

    @Override
    public boolean consumesTool(ItemStack tool) {
        return GTToolHelper.isMachineWrench(tool) || GTToolHelper.isMagnifyingGlass(tool);
    }

    public void dropComponentCovers() {
        componentCovers.drop();
    }

    // ── GTFluidHandler (infinite source + matching-fluid sink, immune to hazards) ───

    @Override
    public int getTanks() {
        return permitsWorldTransfer(false) ? 1 : 0;
    }

    @NotNull
    @Override
    public FluidAmount getFluidInTank(int tank) {
        return tank == 0 && permitsWorldTransfer(false) && !lockedFluid.isEmpty()
                ? lockedFluid.withAmount(Integer.MAX_VALUE)
                : FluidAmount.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank == 0 && permitsWorldTransfer(false) ? Integer.MAX_VALUE : 0;
    }

    @Override
    public long getFluidAmountLong(int tank) {
        return tank == 0 && permitsWorldTransfer(false) && !lockedFluid.isEmpty() ? Long.MAX_VALUE : 0;
    }

    @Override
    public long getTankCapacityLong(int tank) {
        return tank == 0 && permitsWorldTransfer(false) ? Long.MAX_VALUE : 0;
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidAmount stack) {
        return tank == 0 && permitsWorldTransfer(false) && matches(stack);
    }

    private boolean matches(@Nullable FluidAmount stack) {
        return !lockedFluid.isEmpty() && stack != null && !stack.isEmpty() && lockedFluid.sameFluid(stack);
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        return permitsWorldTransfer(action.execute()) && matches(resource) ? resource.amountInt() : 0;
    }

    @NotNull
    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        return matches(resource) ? drain(resource.amountInt(), action) : FluidAmount.EMPTY;
    }

    @NotNull
    @Override
    public FluidAmount drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0 || !permitsWorldTransfer(action.execute()) || lockedFluid.isEmpty()) return FluidAmount.EMPTY;
        return lockedFluid.withAmount(maxDrain);
    }

    // ── Capability & sync ────────────────────────────────────────────────────

    private int blockedFluidMask() {
        if (!autoOutput || lockedFluid.isEmpty()) return 0;
        Fluid fluid = lockedFluid.fluid();
        return FluidHazards.isGas(fluid)
                ? 0
                : 1 << AutoOutputFluidTank.normalOutputDirection(fluid).ordinal();
    }

    private final GTFluidHandler[] fluidFaces = new GTFluidHandler[6];

    private @Nullable GTFluidHandler fluidPort(@Nullable Direction side) {
        if (side != null && (blockedFluidMask() & (1 << side.ordinal())) != 0) return null;
        if (side == null) return this;
        int face = side.ordinal();
        if (fluidFaces[face] == null) fluidFaces[face] = ComponentCoverAccess.fluids(this, side, this);
        return fluidFaces[face];
    }

    private void onContentsChanged() {
        setChanged();
        int blocked = blockedFluidMask();
        boolean accessChanged = !fluidAccessKnown || blockedFluidMask != blocked;
        fluidAccessKnown = true;
        blockedFluidMask = blocked;
        if (accessChanged) refreshPortAccess();
        if (canMutate()) {
            syncMachineToClient();
        }
    }

    // ── MenuProvider ─────────────────────────────────────────────────────────

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new CreativeFluidTankMenu(id, inventory, this);
    }

    // ── Persistence ──────────────────────────────────────────────────────────

    /** Sparse item payload retaining only the locked fluid for canonical stacking. */
    public CompoundTag saveItemData(@Nullable HolderLookup.Provider lookup) {
        CompoundTag tag = new CompoundTag();
        CreativeFluidTankData.writeToTag(tag, lockedFluid, lookup);
        return tag;
    }

    /** Applies the item's locked fluid on the client placement frame before server sync arrives. */
    public void previewClientFluid(ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        if (level == null || !level.isClientSide) return;
        FluidAmount preview = CreativeFluidTankData.read(stack, lookup);
        if (lockedFluid.sameFluid(preview) && lockedFluid.isEmpty() == preview.isEmpty()) return;
        lockedFluid = preview;
        refreshClientTint();
    }

    @Override
    protected ModelValues buildModelData() {
        return ModelValues.builder().with(MODEL_FLUID, lockedFluid).build();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            if (!lockedFluid.isEmpty()) {
                BlockState state = getBlockState();
                level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL_IMMEDIATE);
            }
        }
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        componentCovers.load(tag, lookup);
        autoOutput = tag.contains(NBT_AUTO_OUTPUT) && tag.getBoolean(NBT_AUTO_OUTPUT);
        FluidAmount previous = lockedFluid;
        lockedFluid = CreativeFluidTankData.readFromTag(tag, lookup);
        fluidAccessKnown = false;
        if (level != null
                && level.isClientSide
                && (!previous.sameFluid(lockedFluid) || previous.isEmpty() != lockedFluid.isEmpty())) {
            refreshClientTint();
        }
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        componentCovers.save(tag, lookup);
        if (autoOutput) tag.putBoolean(NBT_AUTO_OUTPUT, true);
        CreativeFluidTankData.writeToTag(tag, lockedFluid, lookup);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putBoolean(NBT_AUTO_OUTPUT, autoOutput);
        CreativeFluidTankData.writeToTag(tag, lockedFluid, lookup);
        componentCovers.save(tag, lookup);
    }

    private void refreshClientTint() {
        requestModelDataUpdate();
        if (level != null && level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL_IMMEDIATE);
        }
    }

    /** Formats server/client update tag using shared compat helpers. */
    public CompoundTag updateTagSnapshot(@Nullable HolderLookup.Provider lookup) {
        return NbtCompat.getUpdateTag(this, lookup);
    }
}
