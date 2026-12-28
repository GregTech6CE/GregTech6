package gregtech.content.blockentity.machine;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.ComponentCoverStorage;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.FluidPort;
import gregtech.engine.fluid.FluidToolTarget;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.menu.CreativeFluidTankMenu;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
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
public final class CreativeFluidTankBlockEntity extends CoveredBlockEntity
        implements GTFluidHandler, FluidToolTarget, PanelCoverHost, MenuProvider {
    private static final String NBT_AUTO_OUTPUT = "gt.auto_output";

    private final ComponentCoverStorage componentCovers = new ComponentCoverStorage(this);
    private FluidAmount lockedFluid = FluidAmount.EMPTY;
    private boolean autoOutput;
    private boolean fluidAccessKnown;
    private int blockedFluidMask;

    public CreativeFluidTankBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.CREATIVE_FLUID_TANK.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CreativeFluidTankBlockEntity be) {
        if (!level.isClientSide) be.tickServer();
    }

    private void tickServer() {
        componentCovers.tick();
        if (autoOutput && !lockedFluid.isEmpty()) {
            autoOutputFluid(lockedFluid);
        }
    }

    private void autoOutputFluid(FluidAmount fluid) {
        if (level == null) return;
        boolean gas = FluidHazards.isGas(fluid.fluid());
        Direction normalDirection = normalOutputDirection(fluid.fluid());
        Direction[] outputs = gas ? new Direction[] {Direction.UP, Direction.DOWN} : new Direction[] {normalDirection};
        FluidAmount offered = fluid.withAmount(Integer.MAX_VALUE);
        for (Direction side : outputs) {
            BlockPos targetPos = worldPosition.relative(side);
            BlockEntity be = level.getBlockEntity(targetPos);
            if (be == null || be instanceof CreativeFluidTankBlockEntity) continue;
            if (gas
                    && side != normalDirection
                    && be instanceof TankBlockEntity targetBarrel
                    && targetBarrel.isAutoOutput()) continue;
            if (be instanceof FluidPipeBlockEntity) {
                BlockState pipeState = level.getBlockState(targetPos);
                if (!pipeState.getValue(FluidPipeBlock.propFor(side.getOpposite()))) continue;
            }
            GTFluidHandler target = BlockCapabilities.fluidHandler(be, side.getOpposite());
            if (target == null) continue;
            target.fill(offered, FluidAction.EXECUTE);
        }
    }

    public FluidAmount lockedFluid() {
        return lockedFluid;
    }

    public void setLockedFluid(@Nullable FluidAmount fluid) {
        FluidAmount next = CreativeFluidTankData.normalize(fluid);
        if (lockedFluid.sameFluid(next) && lockedFluid.isEmpty() == next.isEmpty()) return;
        lockedFluid = next;
        onContentsChanged();
    }

    public boolean isAutoOutput() {
        return autoOutput;
    }

    public void toggleAutoOutput() {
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
        return 1;
    }

    @NotNull
    @Override
    public FluidAmount getFluidInTank(int tank) {
        return lockedFluid.isEmpty() ? FluidAmount.EMPTY : lockedFluid.withAmount(Integer.MAX_VALUE);
    }

    @Override
    public int getTankCapacity(int tank) {
        return Integer.MAX_VALUE;
    }

    @Override
    public long getFluidAmountLong(int tank) {
        return lockedFluid.isEmpty() ? 0L : Long.MAX_VALUE;
    }

    @Override
    public long getTankCapacityLong(int tank) {
        return Long.MAX_VALUE;
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidAmount stack) {
        return !lockedFluid.isEmpty() && stack != null && !stack.isEmpty() && lockedFluid.sameFluid(stack);
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        if (lockedFluid.isEmpty() || resource == null || resource.isEmpty() || !lockedFluid.sameFluid(resource)) {
            return 0;
        }
        return resource.amountInt();
    }

    @NotNull
    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        if (lockedFluid.isEmpty() || resource == null || resource.isEmpty() || !lockedFluid.sameFluid(resource)) {
            return FluidAmount.EMPTY;
        }
        return drain(resource.amountInt(), action);
    }

    @NotNull
    @Override
    public FluidAmount drain(int maxDrain, FluidAction action) {
        if (lockedFluid.isEmpty() || maxDrain <= 0) return FluidAmount.EMPTY;
        return lockedFluid.withAmount(maxDrain);
    }

    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        if (isRemoved()) return null;
        return filling ? new FluidPort(this, true, false) : new FluidPort(this, false, true);
    }

    // ── Capability & sync ────────────────────────────────────────────────────

    private static Direction normalOutputDirection(Fluid fluid) {
        return FluidHazards.isLighterThanAir(fluid) ? Direction.UP : Direction.DOWN;
    }

    private int blockedFluidMask() {
        if (!autoOutput || lockedFluid.isEmpty()) return 0;
        Fluid fluid = lockedFluid.fluid();
        return FluidHazards.isGas(fluid) ? 0 : 1 << normalOutputDirection(fluid).ordinal();
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        if (side != null && (blockedFluidMask() & (1 << side.ordinal())) != 0) return null;
        return side == null ? this : ComponentCoverAccess.fluids(this, side, this);
    }

    private void onContentsChanged() {
        setChanged();
        int blocked = blockedFluidMask();
        boolean accessChanged = !fluidAccessKnown || blockedFluidMask != blocked;
        fluidAccessKnown = true;
        blockedFluidMask = blocked;
        if (accessChanged) invalidateBlockCapabilities();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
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

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide && !lockedFluid.isEmpty()) {
            refreshClientTint();
        }
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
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
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        componentCovers.save(tag, lookup);
        if (autoOutput) tag.putBoolean(NBT_AUTO_OUTPUT, true);
        CreativeFluidTankData.writeToTag(tag, lockedFluid, lookup);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeUpdateTag(tag, lookup);
        tag.putBoolean(NBT_AUTO_OUTPUT, autoOutput);
        CreativeFluidTankData.writeToTag(tag, lockedFluid, lookup);
        componentCovers.save(tag, lookup);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        FluidAmount previous = lockedFluid;
        super.readUpdateTag(tag, lookup);
        componentCovers.load(tag, lookup);
        if (tag.contains(NBT_AUTO_OUTPUT)) autoOutput = tag.getBoolean(NBT_AUTO_OUTPUT);
        lockedFluid = CreativeFluidTankData.readFromTag(tag, lookup);
        if (level != null
                && level.isClientSide
                && (!previous.sameFluid(lockedFluid) || previous.isEmpty() != lockedFluid.isEmpty())) {
            refreshClientTint();
        }
    }

    private void refreshClientTint() {
        requestModelDataUpdate();
        if (level != null && level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
        }
    }

    /** Formats server/client update tag using shared compat helpers. */
    public CompoundTag updateTagSnapshot(@Nullable HolderLookup.Provider lookup) {
        return NbtCompat.getUpdateTag(this, lookup);
    }
}
