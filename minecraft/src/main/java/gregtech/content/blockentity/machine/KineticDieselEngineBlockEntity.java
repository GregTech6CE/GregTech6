package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.content.data.FuelRecipeMaps;
import gregtech.content.data.GregTechTags;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.DieselEngineSpec;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.FluidDelivery;
import gregtech.engine.machine.LiquidFuelCycle;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.tool.PlungerTarget;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Liquid-fuel → RU motor. Preserves complete FM.Engine cycle credit and original one-packet waste semantics. */
public class KineticDieselEngineBlockEntity extends EngineBaseBlockEntity
        implements gregtech.engine.fluid.FluidToolTarget, PlungerTarget {
    protected boolean emitted;
    private final MachineControl control = ControlPanel.switchable(
            context, () -> !isStopped(), value -> setStopped(!value), this::isActive, () -> emitted);

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control;
    }

    private final DieselEngineSpec spec;
    private boolean active;
    private long activityHistory;
    private boolean stopped;
    private final EnergyBuffer credit = new EnergyBuffer(context);
    private final MachineTanks tanks;
    private final FluidTankGT fuelTank, exhaustTank;

    public KineticDieselEngineBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, DieselEngineSpec spec) {
        super(type, pos, state, spec.outputRate(), FACES);
        this.spec = spec;
        long capacity = spec.outputRate() * 10;
        tanks = MachineTanks.pair(context, capacity, capacity, stack -> FuelRecipeMaps.Engine.containsInput(stack));
        fuelTank = tanks.inputs()[0];
        exhaustTank = tanks.outputs()[0];
        exposeAlreadyGuardedFluids(side -> tanks.port());
    }

    public DieselEngineSpec spec() {
        return spec;
    }

    public boolean isActive() {
        return active;
    }

    @Override
    public long getEnergyStored(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.RU ? credit.stored() : 0;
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
        return type == GregTechTags.Energy.RU ? Math.max(credit.stored(), outputRate() * 2) : 0;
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

    private static final FaceConfig FACES = FaceConfig.builder()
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

    public FluidTankGT fuelTank() {
        return fuelTank;
    }

    public FluidTankGT exhaustTank() {
        return exhaustTank;
    }

    @Override
    public InteractionResult usePlunger(Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) PlungerTarget.recover(level, player, hand, purgeExhaustOrFuel());
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public long purgeFluid() {
        return purgeExhaustOrFuel().amount();
    }

    private FluidAmount purgeExhaustOrFuel() {
        if (level == null) return FluidAmount.EMPTY;
        connect();
        return tanks.purgeProcessTank(false);
    }

    public boolean isStopped() {
        return stopped;
    }

    public void setStopped(boolean stopped) {
        this.stopped = stopped;
        setChanged();
    }

    // ── Tick ─────────────────────────────────────────────────────────────────

    @Override
    protected void tickServer(ServerLevel level) {
        long beforeEmission = credit.stored();
        if (beforeEmission >= outputRate() && outputRate() > 0) {
            long sent = gregtech.engine.energy.EnergyTransfer.emitEnergyToNetwork(
                    GregTechTags.Energy.RU, outputRate(), 1, this);
            conversionMeter.output(level.getGameTime(), outputRate(), sent);
            credit.restore(LiquidFuelCycle.afterEmission(credit.stored(), outputRate()));
            setChanged();
        }
        emitted = credit.stored() < beforeEmission;
        if (!canMutate()) return;
        burnFuel();
        dischargeExhaust();

        // Original TE_Behavior_Active_Trinary keeps animation through short refuelling gaps.
        long previousHistory = activityHistory;
        activityHistory = (activityHistory << 1) | (active ? 1L : 0L);
        boolean lit = !stopped && activityHistory != 0;
        if (!canMutate()) return;
        BlockState state = getBlockState();
        if (state.getValue(gregtech.content.block.machine.EngineBlock.LIT) != lit) {
            level.setBlock(worldPosition, state.setValue(gregtech.content.block.machine.EngineBlock.LIT, lit), 3);
        }
        if (previousHistory != activityHistory) setChanged();
    }

    void burnFuel() {
        if (level == null) return;
        if (LiquidFuelCycle.needsFuel(credit.stored(), outputRate(), stopped)) active = false;
        while (LiquidFuelCycle.needsFuel(credit.stored(), outputRate(), stopped) && !fuelTank.isEmpty()) {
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
            long energy = LiquidFuelCycle.recipeEnergy(recipe.energyPerTick, recipe.durationTicks);
            if (amount <= 0 || energy <= 0) return;
            var requested = tankFluid.withAmount(amount);
            if (fuelTank.drain(requested, GTFluidHandler.FluidAction.SIMULATE).amountInt() != amount) return;
            var exhaust = recipe.fluidOutputs != null && recipe.fluidOutputs.length > 0 ? recipe.fluidOutputs[0] : null;
            if (exhaust != null
                    && !exhaust.isEmpty()
                    && exhaustTank.fill(exhaust, GTFluidHandler.FluidAction.SIMULATE) != exhaust.amountInt()) return;
            long credited = LiquidFuelCycle.credit(credit.stored(), energy);
            if (fuelTank.drain(requested, GTFluidHandler.FluidAction.EXECUTE).amountInt() != amount)
                throw new IllegalStateException("Diesel fuel drain changed after simulation");
            if (exhaust != null && !exhaust.isEmpty()) exhaustTank.fill(exhaust, GTFluidHandler.FluidAction.EXECUTE);
            credit.restore(credited);
            active = true;
            setChanged();
        }
    }

    void dischargeExhaust() {
        if (exhaustTank.isEmpty() || level == null) return;
        Direction rear = facing().getOpposite();
        BlockPos targetPos = worldPosition.relative(rear);
        if (!level.hasChunkAt(targetPos)) return;
        var open = FluidDelivery.outlet(this, rear, exhaustTank, () -> facing().getOpposite() == rear);
        long amount = exhaustTank.getAmount();
        if (!open.getAsBoolean()
                || FluidNetworkSources.offer(
                        this, level.getBlockEntity(targetPos), rear.getOpposite(), exhaustTank, amount, amount, open))
            return;
        GTFluidHandler target =
                gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, targetPos, rear.getOpposite());
        if (target != null) {
            tanks.pushOutput(target, open);
            if (!canMutate()) return;
        }
        if (!context.revalidate() || !open.getAsBoolean()) return;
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
        connect();
        return canRead() ? tanks.tool(filling) : null;
    }

    // ── NBT ──────────────────────────────────────────────────────────────────

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putBoolean("stopped", stopped);
        tag.putBoolean("dieselActive", active);
        tag.putLong("dieselActivityHistory", activityHistory);
        credit.save(tag, "kuEnergy");
        tanks.savePair(tag, "fuelTank", "exhaustTank", lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        stopped = tag.getBoolean("stopped");
        active = tag.getBoolean("dieselActive");
        activityHistory = tag.getLong("dieselActivityHistory");
        credit.load(tag, "kuEnergy");
        tanks.loadPair(tag, "fuelTank", "exhaustTank", lookup);
    }
}
