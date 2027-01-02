package gregtech.content.blockentity.machine;

import gregtech.api.machine.BlockFace;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.machine.TankBlock;
import gregtech.content.data.GregTechConstants;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidContainerInteraction;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.PipeIgnition;
import gregtech.engine.machine.FluidDelivery;
import gregtech.engine.machine.TankSpec;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** GT6 fluid container tile entity. Handles wood barrels, plastic canisters, and metal drums. */
public class TankBlockEntity extends MachineBlockEntity
        implements AutoOutputFluidTank, gregtech.api.sensor.ProgressSensorSource {
    private final gregtech.content.cover.ComponentCoverStorage componentCovers =
            new gregtech.content.cover.ComponentCoverStorage(this);

    @Override
    public net.minecraft.world.item.ItemStack getCover(Direction side) {
        return componentCovers.get(side);
    }

    @Override
    public boolean allowCover(Direction side, ItemStack stack) {
        // GT6 MultiTileEntityBarrelWood / MultiTileEntityBarrelPlastic: decorative covers only.
        var type = spec.type();
        if (type == TankSpec.TankType.WOOD_BARREL || type == TankSpec.TankType.PLASTIC_CANISTER)
            return gregtech.content.cover.CoverAdmission.isDecorative(stack);
        return true;
    }

    @Override
    public boolean attachCover(Direction side, net.minecraft.world.item.ItemStack stack) {
        return componentCovers.attach(side, stack);
    }

    @Override
    public net.minecraft.world.item.ItemStack removeCover(Direction side) {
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
    public gregtech.content.cover.PanelCoverRuntime panels() {
        return componentCovers.panels();
    }

    @Override
    public boolean consumesTool(ItemStack tool) {
        return GTToolHelper.isMachineWrench(tool)
                || GTToolHelper.isSoftHammer(tool)
                || GTToolHelper.isMagnifyingGlass(tool);
    }

    public void tickComponentCovers() {
        componentCovers.tick();
    }

    public void dropComponentCovers() {
        componentCovers.drop();
    }

    private final TankSpec spec;
    private final FluidTankGT tank;
    private long temperature = GregTechConstants.DEF_ENV_TEMP;
    private boolean autoOutput;
    private boolean pushing;
    private @Nullable Runnable deferredHarvest;
    /** GT6 {@code mMode & B[1]}: the barrel is sealed, which makes it ferment its contents. */
    private boolean softHammerState;

    private boolean fluidAccessKnown;
    private int blockedFluidMask;

    private static final String NBT_TEMPERATURE = "gt.temperature";
    private static final String NBT_AUTO_OUTPUT = "gt.auto_output";
    private static final String NBT_SOFT_HAMMER = "gt.soft_hammer";

    protected TankBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, StateFormat.FLAT);
        exposeFluids(this::fluidPort);
        this.spec = specFromState(state);
        this.tank = new FluidTankGT(spec.capacity())
                .setOnChanged(this::onContentsChanged)
                .setMaxTemperature(spec.maxTemperature());
    }

    public TankBlockEntity(BlockPos pos, BlockState state) {
        this(GTBlockEntities.TANK.get(), pos, state);
    }

    private static TankSpec specFromState(BlockState state) {
        if (state.getBlock() instanceof TankBlock tb) return tb.spec();
        throw new IllegalStateException("TankBlockEntity on non-tank block");
    }

    public TankSpec spec() {
        return spec;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        tickComponentCovers();
        if (!canMutate()) return;
        // Temperature drift toward environment
        long envTemp = environmentTemperature();
        if (temperature > envTemp) {
            temperature = Math.max(envTemp, temperature - Math.min(5, temperature - envTemp));
        } else if (temperature < envTemp) {
            temperature = Math.min(envTemp, temperature + Math.min(5, envTemp - temperature));
        }

        // Check for fluid incompatibility
        FluidAmount fluid = tank.getFluid();
        if (!fluid.isEmpty()) {
            // GT6 TileEntityBase08Barrel#onTick2 checks the stored fluid's own temperature first.
            if (fluidTemperature(fluid) >= spec.maxTemperature()) {
                meltdown(fluid);
                return;
            }

            // GT6 TileEntityBase08Barrel — the hazard checks sit between the meltdown check
            // and the barrel's own modes, and they eat the contents before anything else runs.
            if (FluidHazards.hasUnprotectedHazard(fluid.fluid(), spec.protections())
                    || FluidHazards.isPowerConducting(fluid.fluid())
                    || (spec.simpleOnly() && !FluidHazards.isSimple(fluid.fluid()))) {
                corrode(fluid);
                return;
            }

            // GT6 TileEntityBase08Barrel only fills adjacent tanks while unsealed.
            if (autoOutput && !softHammerState && tank.getAmount() > 0) {
                pushFluid(fluid, true);
            }
        }

        setChanged();
    }

    // ── Fluid hazards (GT6 TileEntityBase08Barrel) ───────────────────────────

    /**
     * GT6 {@code TileEntityBase08Barrel#meltdown}: vanilla lava with at least 1,000 mB turns the
     * barrel into a lava source; any other overheated fluid (or smaller lava volume) sets the
     * barrel block to fire. Both cases ignite eligible adjacent blocks via {@link PipeIgnition}.
     */
    private void meltdown(FluidAmount fluid) {
        if (level == null) return;
        boolean placeLava =
                (fluid.fluid() == Fluids.LAVA || fluid.fluid() == Fluids.FLOWING_LAVA) && tank.getAmount() >= 1_000L;
        tank.setEmpty();
        level.setBlock(worldPosition, placeLava ? Blocks.LAVA.defaultBlockState() : Blocks.FIRE.defaultBlockState(), 3);
        PipeIgnition.igniteNeighbors(level, worldPosition);
    }

    /**
     * GT6 {@code TileEntityBase08Barrel#onTick2}: a barrel holding an incompatible fluid loses the
     * whole content at once and fizzes; unprotected acid or magic also destroys the barrel itself
     * (GT6 replaces magic spills with Thaumcraft Flux when present, falling back to clearing).
     */
    private void corrode(FluidAmount fluid) {
        tank.setEmpty();
        if (level == null) return;
        level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.0F);
        boolean destructiveMagic = !spec.protections().contains(gregtech.engine.fluid.FluidHazard.MAGIC)
                && FluidHazards.isMagic(fluid.fluid());
        boolean destructiveAcid = !spec.protections().contains(gregtech.engine.fluid.FluidHazard.ACID)
                && FluidHazards.isAcid(fluid.fluid());
        if (destructiveMagic || destructiveAcid) {
            level.removeBlock(worldPosition, false);
            return;
        }
        setChanged();
    }

    @Override
    public long progressValue(BlockFace side) {
        return 0;
    }

    @Override
    public long progressMaximum(BlockFace side) {
        return 0;
    }

    private void pushFluid(FluidAmount fluid, boolean automatic) {
        if (pushing || fluid.isEmpty() || !canMutate()) return;
        // GT6 gases fill both vertical neighbours, lighter fluids rise and everything else falls.
        var sides = automatic ? AutoOutputFluidTank.outputDirections(fluid.fluid()) : Direction.values();
        pushing = true;
        try {
            for (Direction side : sides) {
                if (!canMutate() || tank.isEmpty() || automatic && (!autoOutput || softHammerState)) break;
                BlockPos targetPos = worldPosition.relative(side);
                if (!level.hasChunkAt(targetPos)) continue;
                BlockEntity be = level.getBlockEntity(targetPos);
                if (be == null || be.isRemoved()) continue;
                if (automatic) {
                    if (AutoOutputFluidTank.blocksGasReturn(fluid.fluid(), side, be)) continue;
                    long available = tank.getAmount();
                    if (FluidNetworkSources.offer(
                            this,
                            be,
                            side.getOpposite(),
                            tank,
                            available,
                            available,
                            () -> autoOutput && !softHammerState)) continue;
                }
                var target = gregtech.bridge.capability.BlockCapabilities.fluidHandler(be, side.getOpposite());
                if (!context.revalidate() || automatic && (!autoOutput || softHammerState)) break;
                if (target == null
                        || be.isRemoved()
                        || !level.hasChunkAt(targetPos)
                        || level.getBlockEntity(targetPos) != be) continue;
                // One native transfer, limited by the receiver and the int amount of GTFluidHandler.
                var offer = tank.drain(Integer.MAX_VALUE, FluidAction.SIMULATE);
                if (!offer.isEmpty()) FluidDelivery.send(tank, target, offer, context::revalidate);
            }
        } finally {
            pushing = false;
            var harvest = deferredHarvest;
            deferredHarvest = null;
            if (harvest != null && permanentlyRemoved()) harvest.run();
        }
    }

    public boolean deliveringFluid() {
        return pushing;
    }

    /** Replay the native drop operation, including tool collection and cancellable events, after settlement. */
    public void deferHarvest(Runnable harvest) {
        if (!pushing) throw new IllegalStateException("No fluid delivery in progress");
        if (deferredHarvest == null) deferredHarvest = harvest;
    }

    private long environmentTemperature() {
        return SmelteryBlockEntityHelper.environmentTemperature(level, worldPosition);
    }

    /** Dump fluids to adjacent tanks when block is broken (Factorio-style). */
    public void dumpFluidsToAdjacent() {
        connect();
        if (canMutate() && context.revalidate()) pushFluid(tank.getFluid(), false);
    }

    /** Use the platform transaction so replacement containers, stacks and creative mode stay consistent. */
    public InteractionResult handleUse(Player player, InteractionHand hand) {
        if (level == null
                || FluidContainerInteraction.isEmptyTankBlockItem(player.getItemInHand(hand))
                || !FluidContainerInteraction.canInteract(player, hand)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (FluidContainerInteraction.use(player, hand, this)) setChanged();
        return InteractionResult.CONSUME;
    }

    // === GTFluidHandler ===

    @Override
    public int getTanks() {
        return permitsWorldTransfer(false) ? 1 : 0;
    }

    @NotNull
    @Override
    public FluidAmount getFluidInTank(int t) {
        return t == 0 && permitsWorldTransfer(false) ? tank.getFluid() : FluidAmount.EMPTY;
    }

    @Override
    public int getTankCapacity(int t) {
        return t == 0 && permitsWorldTransfer(false) ? tank.getCapacity() : 0;
    }

    @Override
    public long getTankCapacityLong(int t) {
        return t == 0 && permitsWorldTransfer(false) ? tank.capacity() : 0;
    }

    @Override
    public boolean isFluidValid(int t, @NotNull FluidAmount stack) {
        if (t != 0 || !permitsWorldTransfer(false)) return false;
        return tank.isFluidValid(stack);
    }

    /** GT6 {@code FL.temperature}: use its registered temperature before Forge's fluid fallback. */
    private static long fluidTemperature(FluidAmount stack) {
        return FluidHazards.temperature(stack.fluid(), FluidCompat.temperature(stack));
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        // Sealed vessels reject both directions, matching GT6 TileEntityBase08Barrel.
        // Placed barrels accept incompatible fluids and resolve meltdown/corrosion on tickServer.
        if (pushing || softHammerState) return 0;
        if (resource.isEmpty() || !permitsWorldTransfer(action.execute())) return 0;
        return tank.fill(resource, action);
    }

    @NotNull
    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        return pushing || softHammerState || !permitsWorldTransfer(action.execute())
                ? FluidAmount.EMPTY
                : tank.drain(resource, action);
    }

    @NotNull
    @Override
    public FluidAmount drain(int maxDrain, FluidAction action) {
        return pushing || softHammerState || !permitsWorldTransfer(action.execute())
                ? FluidAmount.EMPTY
                : tank.drain(maxDrain, action);
    }

    // === Capability ===

    /** One-way fluid output keeps the matching face closed to external capability access. */
    private int blockedFluidMask() {
        if (!autoOutput || tank.isEmpty()) return 0;
        Fluid fluid = tank.getFluid().fluid();
        // Gas uses both vertical faces. Keep them available for a neighbour's push.
        return FluidHazards.isGas(fluid)
                ? 0
                : 1 << AutoOutputFluidTank.normalOutputDirection(fluid).ordinal();
    }

    private final GTFluidHandler[] fluidFaces = new GTFluidHandler[6];

    private @Nullable GTFluidHandler fluidPort(@Nullable Direction side) {
        if (side != null && (blockedFluidMask() & (1 << side.ordinal())) != 0) return null;
        if (side == null) return this;
        int face = side.ordinal();
        if (fluidFaces[face] == null)
            fluidFaces[face] = gregtech.content.cover.ComponentCoverAccess.fluids(this, side, this);
        return fluidFaces[face];
    }

    private void onContentsChanged() {
        setChanged();
        int blocked = blockedFluidMask();
        // The handler reads contents and covers live. Only output-side availability needs
        // rediscovery; invalidating it on every amount change discards neighbouring caches.
        boolean accessChanged = !fluidAccessKnown || blockedFluidMask != blocked;
        fluidAccessKnown = true;
        blockedFluidMask = blocked;
        if (accessChanged) refreshPortAccess();
        if (canMutate()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    // === NBT ===

    /**
     * Sparse harvested data, following GT6 Team / Gregorius Techneticies
     * TileEntityBase08Barrel.writeItemNBT2 and FluidTankGT.writeToNBT (LGPL-3.0-or-later).
     * Original persistence: Copyright (c) 2025 GregTech-6 Team.
     * World saves remain complete. Retained fluid filters and nondefault settings
     * still make this a data-bearing item, so recovery cannot discard them.
     */
    public CompoundTag saveItemData(@Nullable HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        savePlatformData(tag, lookup);
        // Empty Forge wrappers must not prevent stacking with a freshly crafted drum.
        for (String key : java.util.List.of("ForgeCaps", "ForgeData")) {
            if (tag.contains(key, net.minecraft.nbt.Tag.TAG_COMPOUND)
                    && tag.getCompound(key).isEmpty()) tag.remove(key);
        }
        if (temperature != GregTechConstants.DEF_ENV_TEMP) tag.putLong(NBT_TEMPERATURE, temperature);
        if (autoOutput) tag.putBoolean(NBT_AUTO_OUTPUT, true);
        if (softHammerState) tag.putBoolean(NBT_SOFT_HAMMER, true);
        if (!tank.getFluidLong().isEmpty() || tank.getAmount() != 0 || tank.baseCapacity() != spec.capacity())
            saveTank(tag, lookup);
        return tag;
    }

    private void saveTank(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        CompoundTag tankTag = new CompoundTag();
        NbtCompat.writeTank(tank, tankTag, lookup);
        tag.put("gt.tank", tankTag);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        componentCovers.load(tag, lookup);
        temperature = tag.contains(NBT_TEMPERATURE) ? tag.getLong(NBT_TEMPERATURE) : GregTechConstants.DEF_ENV_TEMP;
        autoOutput = tag.contains(NBT_AUTO_OUTPUT) && tag.getBoolean(NBT_AUTO_OUTPUT);
        softHammerState = tag.contains(NBT_SOFT_HAMMER) && tag.getBoolean(NBT_SOFT_HAMMER);
        NbtCompat.readTank(tank, tag.getCompound("gt.tank"), lookup);
        tank.setCapacityPreservingContents(spec.capacity());
        fluidAccessKnown = false;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        componentCovers.save(tag, lookup);
        tag.putLong(NBT_TEMPERATURE, temperature);
        tag.putBoolean(NBT_AUTO_OUTPUT, autoOutput);
        tag.putBoolean(NBT_SOFT_HAMMER, softHammerState);
        saveTank(tag, lookup);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putLong(NBT_TEMPERATURE, temperature);
        tag.putBoolean(NBT_AUTO_OUTPUT, autoOutput);
        tag.putBoolean(NBT_SOFT_HAMMER, softHammerState);
        saveTank(tag, lookup);
        componentCovers.save(tag, lookup);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        componentCovers.load(tag, lookup);
        if (tag.contains(NBT_TEMPERATURE)) temperature = tag.getLong(NBT_TEMPERATURE);
        if (tag.contains(NBT_AUTO_OUTPUT)) autoOutput = tag.getBoolean(NBT_AUTO_OUTPUT);
        if (tag.contains(NBT_SOFT_HAMMER)) softHammerState = tag.getBoolean(NBT_SOFT_HAMMER);
        if (tag.contains("gt.tank")) NbtCompat.readTank(tank, tag.getCompound("gt.tank"), lookup);
    }

    public long getTemperature() {
        return temperature;
    }

    /** World generation initializes a newly placed vessel before it can attach to the server thread. */
    public void initializeGeneratedFluid(WorldGenLevel world, FluidAmount fluid) {
        if (world.getBlockEntity(worldPosition) != this || !tank.isEmpty() || pushing || softHammerState) return;
        if (world instanceof WorldGenRegion || permitsWorldTransfer(true)) tank.setFluid(fluid);
    }

    /** Only the tank's own guarded face may skip a probe for an incompatible retained key. */
    public final boolean rejectsFluidIdentity(Direction side, GTFluidHandler face, FluidAmount offered) {
        return face != null
                && face == resolveGTFluidCapability(side)
                && !tank.getFluidKey().isEmpty()
                && !tank.contains(offered);
    }

    final FluidTankGT getFluidTank() {
        return tank;
    }

    public boolean isAutoOutput() {
        return autoOutput;
    }

    public boolean getSoftHammerState() {
        return softHammerState;
    }

    public void toggleAutoOutput() {
        autoOutput = !autoOutput;
        onContentsChanged();
    }

    /** Current soft-hammer action: unseal an empty barrel or toggle a filled one. */
    public void toggleSoftHammerState() {
        if (tank.isEmpty()) {
            softHammerState = false;
        } else {
            softHammerState = !softHammerState;
        }
        setChanged();
    }
}
