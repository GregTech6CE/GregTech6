package gregtech.content.blockentity.machine;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.multiblock.TankValveParameters;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidHazard;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition.ClaimPolicy;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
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
public class MultiblockTankControllerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                CoverDrops.Machine,
                gregtech.engine.multiblock.MultiblockPortOwner,
                TrackedMultiblock {
    private final StructureLink structure = installStructure(this);
    private final TankValveParameters valveSpec;
    private final FluidTankGT tank;
    private boolean pushing;

    public MultiblockTankControllerBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.MULTIBLOCK_TANK.get(), pos, state, StateFormat.FLAT);
        var block = (gregtech.content.block.machine.TankControllerBlock) state.getBlock();
        valveSpec = block.valveSpec();
        if (valveSpec.size() != 3 && valveSpec.size() != 5)
            throw new IllegalArgumentException("Tank size: " + valveSpec.size());
        tank = new FluidTankGT(valveSpec.capacity())
                .setMaxTemperature(valveSpec.meltingPoint())
                .setOnChanged(this::setChanged);
        exposeFluids(side -> tankHandler);
    }

    /** Like a portable tank, the valve carries its vessel data but not separately dropped covers. */
    @Override
    public boolean keepsMachineItemField(String key) {
        return true;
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

    public int trackedSize() {
        return valveSpec.size();
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return gregtech.content.multiblock.SpecialStructures.tank(this);
    }

    @Override
    public boolean applyStructure(PatternMatch match) {
        return structure.bindIncludingPlain(match, ClaimPolicy.ATOMIC);
    }

    @Override
    public void applyIncompleteStructure(PatternMatch match) {
        structure.bindForToolsIncludingPlain(match);
    }

    @Override
    public void releaseStructureClaims() {
        structure.releaseClaims();
    }

    @Override
    public boolean isStructureOk() {
        return structure.formed();
    }

    @Override
    public GTFluidHandler portFluids(gregtech.engine.multiblock.MultiblockLayout.Role role) {
        return role == gregtech.engine.multiblock.MultiblockLayout.Role.FLUID_IO ? tankHandler : null;
    }

    // ── Tick ─────────────────────────────────────────────────────────────────

    @Override
    protected void tickServer(ServerLevel level) {
        if (!isStructureOk() || tank.isEmpty()) return;
        if (processHazard(tank.getFluid())) return;
        pushFluid();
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
        int radius = trackedSize() / 2;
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
        int radius = trackedSize() / 2;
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
        if (trackedSize() == 3 && vanillaLava && enoughLava) world.setBlock(centre, Blocks.LAVA.defaultBlockState(), 3);
        tank.setEmpty();
        world.setBlock(worldPosition, Blocks.FIRE.defaultBlockState(), 3);
    }

    private void pushFluid() {
        if (pushing || tank.isEmpty() || !canMutate()) return;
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
        pushing = true;
        try {
            gregtech.engine.multiblock.StructureOutputs.fluid(this, output, 0, tank, Integer.MAX_VALUE);
        } finally {
            pushing = false;
        }
    }

    // ── Fluid I/O ────────────────────────────────────────────────────────────

    private final GTFluidHandler tankHandler = new GTFluidHandler() {
        private boolean allowed(FluidAction action) {
            return !pushing && permitsTransfer(action.execute()) && isStructureOk();
        }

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
        public long getTankCapacityLong(int tankIdx) {
            return tankIdx == 0 ? tank.capacity() : 0;
        }

        @Override
        public boolean isFluidValid(int tankIdx, FluidAmount stack) {
            return tankIdx == 0 && !stack.isEmpty();
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            return allowed(action) ? tank.fill(resource, action) : 0;
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return allowed(action) ? tank.drain(resource, action) : FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return allowed(action) ? tank.drain(maxDrain, action) : FluidAmount.EMPTY;
        }
    };

    // ── NBT ──────────────────────────────────────────────────────────────────

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        CompoundTag storedFluidTag = new CompoundTag();
        tank.writeToNBT(storedFluidTag, lookup);
        tag.put("gt.tank", storedFluidTag);
        tag.putInt("gt.size", trackedSize());
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        // The placed valve owns size/capacity/proof flags; contents keep their source long amount.
        if (!tag.contains("gt.tank", CompoundTag.TAG_COMPOUND)) tank.setEmpty();
        gregtech.engine.fluid.MultiblockTankData.readContents(tank, tag, valveSpec.capacity(), lookup);
    }
}
