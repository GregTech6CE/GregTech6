package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.data.FuelRecipeMaps;
import gregtech.content.data.GregTechTags;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.DieselEngineSpec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Liquid-fuel → RU motor. Preserves complete FM.Engine cycle credit and original one-packet waste semantics. */
public class KineticDieselEngineBlockEntity extends EngineBaseBlockEntity
        implements gregtech.api.platform.machine.MachineControl.Provider,
                gregtech.engine.fluid.FluidToolTarget,
                gregtech.engine.machine.AdjacentEnergyControl.Provider {
    protected boolean emitted;
    private final gregtech.api.platform.machine.MachineControl control =
            gregtech.engine.machine.MachineControls.switchable(
                    this, () -> !isStopped(), value -> setStopped(!value), this::isActive, () -> emitted);

    @Override
    public gregtech.api.platform.machine.MachineControl machineControl(Direction side) {
        return control;
    }

    @Override
    public gregtech.engine.machine.AdjacentEnergyControl adjacentEnergyControl() {
        return enabled -> {
            if (!isRemoved() && (level == null || !level.isClientSide) && isStopped() == enabled) setStopped(!enabled);
            return !isStopped();
        };
    }

    DieselEngineSpec spec;
    boolean active;
    private long activityHistory;
    boolean stopped;
    FluidTankGT fuelTank = new FluidTankGT().setOnChanged(this::setChanged);
    FluidTankGT exhaustTank = new FluidTankGT().setOnChanged(this::setChanged);

    private final GTFluidHandler dieselFluidHandler = new DieselFluidHandler(this);

    public KineticDieselEngineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public void setSpec(DieselEngineSpec spec) {
        this.spec = spec;
        this.faceConfig = defaultFaceConfig();
        long cap = spec.outputRate() * 10;
        fuelTank.setCapacity(cap);
        exhaustTank.setCapacity(cap);
    }

    public DieselEngineSpec spec() {
        return spec;
    }

    public boolean isActive() {
        return active;
    }

    @Override
    protected long outputRate() {
        return spec != null ? spec.outputRate() : 0;
    }

    @Override
    protected long inputRate() {
        return spec != null ? spec.inputRate() : 0;
    }

    @Override
    protected EnergyType outputEnergyType() {
        return GregTechTags.Energy.RU;
    }

    @Override
    public boolean isEnergyType(EnergyType type, @Nullable Direction side, boolean emitting) {
        return emitting && type == GregTechTags.Energy.RU;
    }

    @Override
    public java.util.Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return java.util.List.of(GregTechTags.Energy.RU);
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, @Nullable Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long doInject(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        return 0;
    }
    // The original motor only pushes one packet; pull must not produce a second packet in the same tick.
    @Override
    public long getEnergyOffered(EnergyType type, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long doExtract(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        return 0;
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.RU ? outputRate() : 0;
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.RU ? outputRate() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.RU ? Math.max(kuEnergy, outputRate() * 2) : 0;
    }

    // GT6 fixes RU output to the front; legacy saved face masks must not redirect it.
    @Override
    public boolean isEnergyEmittingTo(EnergyType type, @Nullable Direction side, boolean theoretical) {
        return type == GregTechTags.Energy.RU && (side == null || side == facing());
    }

    public boolean isEmitting() {
        return emitted;
    }

    @Override
    protected EnergyType inputEnergyType() {
        return GregTechTags.Energy.KU;
    } // doesn't accept external energy

    @Override
    public FaceConfig defaultFaceConfig() {
        return FaceConfig.builder()
                .fluidIn(
                        FaceConfig.BOTTOM,
                        FaceConfig.TOP,
                        FaceConfig.FRONT,
                        FaceConfig.BACK,
                        FaceConfig.LEFT,
                        FaceConfig.RIGHT)
                .fluidOut(
                        FaceConfig.BOTTOM,
                        FaceConfig.TOP,
                        FaceConfig.FRONT,
                        FaceConfig.BACK,
                        FaceConfig.LEFT,
                        FaceConfig.RIGHT)
                .energyOut(FaceConfig.FRONT)
                .build();
    }

    public FluidTankGT fuelTank() {
        return fuelTank;
    }

    public FluidTankGT exhaustTank() {
        return exhaustTank;
    }

    public boolean isStopped() {
        return stopped;
    }

    public void setStopped(boolean stopped) {
        this.stopped = stopped;
        setChanged();
    }

    // ── Tick ─────────────────────────────────────────────────────────────────

    public static void serverTick(Level level, BlockPos pos, BlockState state, KineticDieselEngineBlockEntity be) {
        if (be.spec == null) return;
        long beforeEmission = be.kuEnergy;
        if (be.kuEnergy >= be.outputRate() && be.outputRate() > 0) {
            long sent = gregtech.engine.energy.EnergyTransfer.emitEnergyToNetwork(
                    GregTechTags.Energy.RU, be.outputRate(), 1, be);
            be.conversionMeter.output(level.getGameTime(), be.outputRate(), sent);
            be.kuEnergy = gregtech.engine.machine.LiquidFuelCycle.afterEmission(be.kuEnergy, be.outputRate());
            be.setChanged();
        }
        be.emitted = be.kuEnergy < beforeEmission;
        be.burnFuel();
        be.dischargeExhaust();

        // Original TE_Behavior_Active_Trinary keeps animation through short refuelling gaps.
        long previousHistory = be.activityHistory;
        be.activityHistory = (be.activityHistory << 1) | (be.active ? 1L : 0L);
        boolean lit = !be.stopped && be.activityHistory != 0;
        if (state.getValue(gregtech.content.block.machine.EngineBlock.LIT) != lit) {
            level.setBlock(pos, state.setValue(gregtech.content.block.machine.EngineBlock.LIT, lit), 3);
        }
        if (previousHistory != be.activityHistory) be.setChanged();
    }

    void burnFuel() {
        if (level == null) return;
        if (gregtech.engine.machine.LiquidFuelCycle.needsFuel(kuEnergy, outputRate(), stopped)) active = false;
        while (gregtech.engine.machine.LiquidFuelCycle.needsFuel(kuEnergy, outputRate(), stopped)
                && !fuelTank.isEmpty()) {
            var tankFluid = fuelTank.getFluid();
            var recipe = FuelRecipeMaps.Engine.findRecipe(
                    java.util.Collections.emptyList(), java.util.List.of(tankFluid), false, 0, 0);
            if (recipe == null) {
                // A valid but incomplete batch may wait 64 inactive ticks before changing fuel.
                if (!FuelRecipeMaps.Engine.containsInput(tankFluid) || activityHistory == 0) fuelTank.setEmpty();
                return;
            }
            if (recipe.fluidInputs == null || recipe.fluidInputs.length != 1 || recipe.fluidInputs[0] == null) return;
            int amount = recipe.fluidInputs[0].amountInt();
            long energy =
                    gregtech.engine.machine.LiquidFuelCycle.recipeEnergy(recipe.energyPerTick, recipe.durationTicks);
            if (amount <= 0 || energy <= 0) return;
            var requested = tankFluid.withAmount(amount);
            if (fuelTank.drain(requested, GTFluidHandler.FluidAction.SIMULATE).amountInt() != amount) return;
            var exhaust = recipe.fluidOutputs != null && recipe.fluidOutputs.length > 0 ? recipe.fluidOutputs[0] : null;
            if (exhaust != null
                    && !exhaust.isEmpty()
                    && exhaustTank.fill(exhaust, GTFluidHandler.FluidAction.SIMULATE) != exhaust.amountInt()) return;
            long credited = gregtech.engine.machine.LiquidFuelCycle.credit(kuEnergy, energy);
            if (fuelTank.drain(requested, GTFluidHandler.FluidAction.EXECUTE).amountInt() != amount)
                throw new IllegalStateException("Diesel fuel drain changed after simulation");
            if (exhaust != null && !exhaust.isEmpty()) exhaustTank.fill(exhaust, GTFluidHandler.FluidAction.EXECUTE);
            kuEnergy = credited;
            active = true;
            setChanged();
        }
    }

    void dischargeExhaust() {
        if (exhaustTank.isEmpty() || level == null) return;
        Direction rear = facing().getOpposite();
        BlockPos targetPos = worldPosition.relative(rear);
        if (!level.hasChunkAt(targetPos)) return;
        if (FluidNetworkSources.offer(
                this, level.getBlockEntity(targetPos), rear.getOpposite(), exhaustTank, exhaustTank.getAmount()))
            return;
        GTFluidHandler target =
                gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, targetPos, rear.getOpposite());
        if (target != null) {
            FluidAmount offered = exhaustTank.getFluid();
            // Only remove the amount actually accepted, not a prior simulation result.
            int accepted = target.fill(offered, GTFluidHandler.FluidAction.EXECUTE);
            exhaustTank.drain(accepted, GTFluidHandler.FluidAction.EXECUTE);
        }
        FluidAmount exhaust = exhaustTank.getFluid();
        if (!exhaust.isEmpty()
                && gregtech.engine.fluid.FluidHazards.isGas(exhaust.fluid())
                && !level.getBlockState(targetPos).isSolidRender(level, targetPos)
                && level.getBlockState(targetPos)
                        .getCollisionShape(level, targetPos)
                        .isEmpty()) {
            exhaustTank.setEmpty();
        }
    }

    /** Original tap access can recover input fuel only after the output tank is empty. */
    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        if (isRemoved()) return null;
        return filling ? new gregtech.engine.fluid.FluidPort(new DieselFluidHandler(this), true, false) : tap;
    }

    private final GTFluidHandler tap = new GTFluidHandler() {
        private FluidTankGT tank() {
            return exhaustTank.isEmpty() ? fuelTank : exhaustTank;
        }

        public int getTanks() {
            return 1;
        }

        public FluidAmount getFluidInTank(int slot) {
            return slot == 0 ? tank().getFluid() : FluidAmount.EMPTY;
        }

        public int getTankCapacity(int slot) {
            return slot == 0 ? tank().getCapacity() : 0;
        }

        public boolean isFluidValid(int slot, FluidAmount fluid) {
            return false;
        }

        public int fill(FluidAmount fluid, FluidAction action) {
            return 0;
        }

        public FluidAmount drain(FluidAmount fluid, FluidAction action) {
            return tank().drain(fluid, action);
        }

        public FluidAmount drain(int amount, FluidAction action) {
            return tank().drain(amount, action);
        }
    };

    // ── NBT ──────────────────────────────────────────────────────────────────

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putBoolean("stopped", stopped);
        tag.putBoolean("dieselActive", active);
        tag.putLong("dieselActivityHistory", activityHistory);
        CompoundTag fuelTag = new CompoundTag();
        NbtCompat.writeTank(fuelTank, fuelTag, lookup);
        tag.put("fuelTank", fuelTag);
        CompoundTag exhaustTag = new CompoundTag();
        NbtCompat.writeTank(exhaustTank, exhaustTag, lookup);
        tag.put("exhaustTank", exhaustTag);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        stopped = tag.getBoolean("stopped");
        active = tag.getBoolean("dieselActive");
        activityHistory = tag.getLong("dieselActivityHistory");
        if (tag.contains("fuelTank")) NbtCompat.readTank(fuelTank, tag.getCompound("fuelTank"), lookup);
        if (tag.contains("exhaustTank")) NbtCompat.readTank(exhaustTank, tag.getCompound("exhaustTank"), lookup);
        // Original MultiTileEntityMotorLiquid re-applies mRate * 10 after reading the tanks.
        long capacity = outputRate() * 10;
        fuelTank.setCapacityPreservingContents(capacity);
        exhaustTank.setCapacityPreservingContents(capacity);
    }

    // ── Capabilities ─────────────────────────────────────────────────────────

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return dieselFluidHandler;
    }

    private record DieselFluidHandler(KineticDieselEngineBlockEntity be) implements GTFluidHandler {
        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return tank == 0 ? be.fuelTank.getFluid() : tank == 1 ? be.exhaustTank.getFluid() : FluidAmount.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? be.fuelTank.getCapacity() : tank == 1 ? be.exhaustTank.getCapacity() : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            if (tank != 0) return false;
            return FuelRecipeMaps.Engine.containsInput(stack);
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            if (!isFluidValid(0, resource)) return 0;
            return be.fuelTank.fill(resource, action);
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return be.exhaustTank.drain(resource, action);
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return be.exhaustTank.drain(maxDrain, action);
        }
    }
}
