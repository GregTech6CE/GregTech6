package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.content.blockentity.GTEnergyBlockEntity;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.multiblock.TankValveParameters;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidHazard;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * Shared 3x3x3 and 5x5x5 vessel state. The placed valve selects its specification;
 * valid shell parts delegate fluid I/O to this controller.
 */
public class MultiblockTankControllerBlockEntity extends GTEnergyBlockEntity
        implements gregtech.engine.multiblock.MultiblockPortOwner,
                gregtech.engine.multiblock.tracking.TrackedMultiblock {
    private final gregtech.engine.multiblock.PartBindings<BlockPos, gregtech.engine.multiblock.MultiblockLayout.Role>
            bindings = new gregtech.engine.multiblock.PartBindings<>();

    int size = 3;
    // Selected from the placed valve block during construction.
    private final TankValveParameters valveSpec;
    FluidTankGT tank = new FluidTankGT().setOnChanged(this::setChanged);

    public MultiblockTankControllerBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.MULTIBLOCK_TANK.get(), pos, state);
        var block = (gregtech.content.block.machine.TankControllerBlock) state.getBlock();
        valveSpec = block.valveSpec();
        setSize(block.size());
    }

    /** Like a portable tank, the valve carries its vessel data but not separately dropped covers. */
    @Override
    public boolean keepsMachineItemField(String key) {
        return true;
    }

    public void setSize(int size) {
        if (size != 3 && size != 5) throw new IllegalArgumentException("Tank size: " + size);
        if (valveSpec.size() != size) throw new IllegalArgumentException("Tank valve size: " + size);
        this.size = size;
        gregtech.engine.fluid.MultiblockTankData.setCapacity(tank, valveSpec.capacity());
        tank.setMaxTemperature(valveSpec.meltingPoint());
    }

    public TankValveParameters valveSpec() {
        return valveSpec;
    }

    public GTFluidHandler fluidHandler() {
        return tankHandler;
    }

    public long fluidAmountForInspection() {
        return tank.getAmount();
    }

    public long fluidCapacityForInspection() {
        return tank.capacity();
    }

    private Direction facing() {
        return getBlockState().getValue(DirectionalBlock.FACING);
    }

    private void release(BlockPos pos) {
        if (level != null
                && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) instanceof MultiblockPortBlockEntity port) port.release(worldPosition);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) gregtech.engine.multiblock.tracking.StructureTracking.attach(this);
    }

    @Override
    public void onChunkUnloaded() {
        gregtech.engine.multiblock.tracking.StructureTracking.onChunkUnloaded(this);
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        if (!gregtech.engine.multiblock.tracking.StructureTracking.unloading(this)) bindings.clear(this::release);
        gregtech.engine.multiblock.tracking.StructureTracking.onRemoved(this);
        super.setRemoved();
    }

    public int trackedSize() {
        return size;
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return gregtech.content.multiblock.SpecialStructures.tank(this);
    }

    @Override
    public boolean applyStructure(gregtech.engine.multiblock.tracking.PatternMatch match) {
        var candidates = new java.util.LinkedHashMap<BlockPos, gregtech.engine.multiblock.MultiblockLayout.Role>();
        for (var cell : match.fixedCells())
            if (cell.cell().role() != gregtech.engine.multiblock.MultiblockLayout.Role.AIR)
                candidates.put(cell.pos(), cell.cell().role());
        return gregtech.engine.multiblock.tracking.StructureClaims.update(
                        this,
                        bindings,
                        candidates,
                        pos -> level.getBlockEntity(pos) instanceof MultiblockPortBlockEntity port
                                && port.canBind(worldPosition),
                        (pos, role) ->
                                ((MultiblockPortBlockEntity) level.getBlockEntity(pos)).bind(worldPosition, role),
                        this::release)
                != gregtech.engine.multiblock.tracking.StructureClaims.Result.FAILED;
    }
    /** Wall cells stay bound while the vessel is incomplete so a wand click on a wall keeps building. */
    @Override
    public void applyIncompleteStructure(gregtech.engine.multiblock.tracking.PatternMatch match) {
        if (level == null || isRemoved()) return;
        gregtech.engine.multiblock.tracking.StructureClaims.bindMatched(this, bindings, match, true, this::release);
    }

    @Override
    public void releaseStructureClaims() {
        bindings.clear(this::release);
        gregtech.engine.multiblock.tracking.StructureClaims.cleared(this);
    }

    @Override
    public boolean isStructureOk() {
        return gregtech.engine.multiblock.tracking.StructureTracking.query(this);
    }

    private boolean structureFormed;

    @Override
    public void structureFormedChanged(boolean formed) {
        structureFormed = formed;
    }

    private boolean structureOk() {
        return structureFormed;
    }

    @Override
    public GTFluidHandler portFluids(gregtech.engine.multiblock.MultiblockLayout.Role role) {
        return role == gregtech.engine.multiblock.MultiblockLayout.Role.FLUID_IO ? tankHandler : null;
    }

    // ── Tick ─────────────────────────────────────────────────────────────────

    public static void serverTick(
            Level level, BlockPos pos, BlockState state, MultiblockTankControllerBlockEntity controller) {
        if (!controller.structureOk() || controller.tank.isEmpty()) return;
        if (controller.processHazard(controller.tank.getFluid())) return;
        controller.pushFluid();
    }

    /** Checks existing contents once per formed server tick before automatic output. */
    private boolean processHazard(FluidAmount fluid) {
        var entry = gregtech.content.registry.GTFluids.entryForFluid(fluid.fluid());
        if (temperature(fluid, entry) >= valveSpec.meltingPoint()) {
            meltDown(fluid);
            return true;
        }
        var protections = valveSpec.protections();
        if (!protections.contains(FluidHazard.MAGIC) && FluidHazards.isMagic(fluid.fluid())) {
            // GT6 replaces these cells with Thaumcraft Flux Goo/Gas. No Flux block exists in this port;
            // clearing those same cells preserves the vessel loss until that integration is available.
            damageShell(Blocks.AIR.defaultBlockState());
            return true;
        }
        if (!protections.contains(FluidHazard.ACID) && FluidHazards.isAcid(fluid.fluid())) {
            damageShell(Blocks.AIR.defaultBlockState());
            return true;
        }
        if ((!protections.contains(FluidHazard.PLASMA) && FluidHazards.isPlasma(fluid.fluid()))
                || (!protections.contains(FluidHazard.GAS) && FluidHazards.isGas(fluid.fluid()))
                || (entry != null && entry.hasFlag(RegisteredFluids.FluidFlags.POWER_CONDUCTING))
                || (valveSpec.simpleOnly() && !FluidHazards.isSimple(fluid.fluid()))) {
            tank.setEmpty();
            fizz();
            return true;
        }
        return false;
    }

    private static int temperature(FluidAmount fluid, @Nullable RegisteredFluids.FluidEntry entry) {
        return entry == null ? FluidCompat.temperature(fluid) : entry.temperature();
    }

    private void fizz() {
        if (level != null)
            level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.0F);
    }

    /** Replace random cube cells and the valve with the selected hazard replacement. */
    private void damageShell(BlockState replacement) {
        if (level == null) return;
        Level world = level;
        int radius = size / 2;
        BlockPos centre = worldPosition.relative(facing().getOpposite(), radius);
        tank.setEmpty();
        fizz();
        for (int x = -radius; x <= radius; x++)
            for (int y = -radius; y <= radius; y++)
                for (int z = -radius; z <= radius; z++) {
                    if (world.random.nextInt(3) == 0) world.setBlock(centre.offset(x, y, z), replacement, 3);
                }
        // The original always removes/replaces the valve even when its random roll misses.
        world.setBlock(worldPosition, replacement, 3);
    }

    /** GT6 Tank3x3x3/Tank5x5x5 meltdown traverses the entire hollow cube and its neighbours. */
    private void meltDown(FluidAmount fluid) {
        if (level == null) return;
        Level world = level;
        int radius = size / 2;
        BlockPos centre = worldPosition.relative(facing().getOpposite(), radius);
        boolean vanillaLava = fluid.fluid() == Fluids.LAVA || fluid.fluid() == Fluids.FLOWING_LAVA;
        boolean enoughLava = tank.getAmount() >= 1_000;
        for (int x = -radius; x <= radius; x++)
            for (int y = -radius; y <= radius; y++)
                for (int z = -radius; z <= radius; z++) {
                    BlockPos cell = centre.offset(x, y, z);
                    for (Direction side : Direction.values()) {
                        BlockPos neighbour = cell.relative(side);
                        if (!world.hasChunkAt(neighbour)) continue;
                        BlockState neighbourState = world.getBlockState(neighbour);
                        if (!neighbourState.is(Blocks.FIRE)
                                && neighbourState.getFluidState().isEmpty()
                                && neighbourState
                                        .getCollisionShape(world, neighbour)
                                        .isEmpty()) world.setBlock(neighbour, Blocks.FIRE.defaultBlockState(), 3);
                    }
                    if (world.random.nextInt(4) == 0) world.setBlock(cell, Blocks.FIRE.defaultBlockState(), 3);
                }
        // GT6's lava-pool special case exists only on the 3x3x3 tank.
        if (size == 3 && vanillaLava && enoughLava) world.setBlock(centre, Blocks.LAVA.defaultBlockState(), 3);
        tank.setEmpty();
        world.setBlock(worldPosition, Blocks.FIRE.defaultBlockState(), 3);
    }

    private void pushFluid() {
        if (tank.isEmpty() || level == null) return;
        var fluid = tank.getFluid();
        var face = facing();
        if (!gregtech.content.multiblock.TankFlowRules.canAutoOutput(
                face, gregtech.content.registry.GTFluids.isGas(fluid), FluidCompat.density(fluid))) return;
        var output = gregtech.engine.multiblock.StructureOutputs.at(
                this,
                gregtech.api.multiblock.PortChannel.FLUID_OUTPUT,
                worldPosition.relative(face),
                face.getOpposite(),
                false);
        gregtech.engine.multiblock.StructureOutputs.fluid(this, output, 0, tank, Integer.MAX_VALUE);
    }

    // ── Energy (tank uses none) ──────────────────────────────────────────────

    @Override
    public boolean isEnergyType(EnergyType e, @Nullable Direction side, boolean emitting) {
        return false;
    }

    @Override
    public java.util.Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return List.of();
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType e, @Nullable Direction side, boolean th) {
        return false;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType e, @Nullable Direction side, boolean th) {
        return false;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType e, @Nullable Direction s) {
        return 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType e, @Nullable Direction s) {
        return 0;
    }

    @Override
    public long getEnergyOffered(EnergyType e, @Nullable Direction s, long size) {
        return 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType e, @Nullable Direction s, long size) {
        return 0;
    }

    @Override
    public long doInject(EnergyType e, @Nullable Direction s, long size, long amount, boolean doInject) {
        return 0;
    }

    @Override
    public long getEnergyStored(EnergyType e, @Nullable Direction s) {
        return 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType e, @Nullable Direction s) {
        return 0;
    }

    // ── Fluid I/O ────────────────────────────────────────────────────────────

    private final GTFluidHandler tankHandler = new GTFluidHandler() {

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidAmount getFluidInTank(int tankIdx) {
            return tankIdx == 0 ? tank.getFluid() : FluidAmount.EMPTY;
        }

        @Override
        public int getTankCapacity(int tankIdx) {
            return tankIdx == 0 ? tank.getCapacity() : 0;
        }

        @Override
        public boolean isFluidValid(int tankIdx, FluidAmount stack) {
            return tankIdx == 0 && !stack.isEmpty();
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            return isStructureOk() ? tank.fill(resource, action) : 0;
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return isStructureOk() ? tank.drain(resource, action) : FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return isStructureOk() ? tank.drain(maxDrain, action) : FluidAmount.EMPTY;
        }
    };

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return tankHandler;
    }

    // ── NBT ──────────────────────────────────────────────────────────────────

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        CompoundTag storedFluidTag = new CompoundTag();
        tank.writeToNBT(storedFluidTag, lookup);
        tag.put("gt.tank", storedFluidTag);
        tag.putInt("gt.size", size);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        setSize(size);
        // The placed valve owns size/capacity/proof flags; contents keep their source long amount.
        gregtech.engine.fluid.MultiblockTankData.readContents(tank, tag, tank.baseCapacity(), lookup);
        tank.setOnChanged(this::setChanged);
    }
}
