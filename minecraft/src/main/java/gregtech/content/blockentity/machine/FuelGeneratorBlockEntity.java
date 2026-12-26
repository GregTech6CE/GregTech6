package gregtech.content.blockentity.machine;

import gregtech.api.addon.machine.FuelGenerator;
import gregtech.api.addon.machine.FuelOutput;
import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.MachineRuntime;
import gregtech.api.platform.machine.Machines;
import gregtech.api.platform.machine.PartKey;
import gregtech.api.platform.machine.PortKey;
import gregtech.api.platform.machine.ServerStep;
import gregtech.bridge.blockentity.GTBlockEntity;
import gregtech.content.block.machine.FuelGeneratorBlock;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.IEnergyBlock;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidTank;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.FuelCycle;
import gregtech.engine.machine.GeneratedEnergy;
import gregtech.engine.recipe.RecipeMap;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fluid fuel to fixed-size GT packets. The host chooses when to burn fuel and where to route output.
 * Built-in engines and turbines do not use this class.
 */
public class FuelGeneratorBlockEntity extends GTBlockEntity
        implements IEnergyBlock, GTFluidHandler, gregtech.engine.fluid.FluidToolTarget, MachineControl.Provider {
    private static final PartKey<FuelTanks> TANKS = new PartKey<>("gt6ce:fuel_tanks", FuelTanks.class);
    private static final PartKey<GeneratedEnergy> OUTPUT =
            new PartKey<>("gt6ce:generated_energy", GeneratedEnergy.class);
    private static final PartKey<FuelCycle> CYCLE = new PartKey<>("gt6ce:fuel_cycle", FuelCycle.class);
    private static final PartKey<ControlPanel> CONTROL = new PartKey<>("gt6ce:control", ControlPanel.class);
    private static final PortKey<GTFluidHandler> FLUIDS = new PortKey<>("gt6ce:fluids", GTFluidHandler.class);

    private final MachineRuntime runtime = Machines.open(this, new MachineEffects() {
        @Override
        public void flushChanges(Set<Change> changes) {
            if (changes.contains(Change.INVENTORY)) setChanged();
            else if (changes.contains(Change.SAVE)) level.blockEntityChanged(worldPosition);
        }

        @Override
        public void invalidatePorts() {
            invalidateBlockCapabilities();
        }
    });
    private final ServerStep step = this::tickServer;
    private boolean suspended;
    private final FuelTanks tanks;
    private final GeneratedEnergy output;
    private final FuelCycle cycle;
    private final ControlPanel control;
    protected boolean formed = true;
    private boolean emitted;

    public EnergyConversionMeter conversionMeter() {
        return output.meter();
    }

    public static FuelGeneratorBlockEntity create(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        var declaration = ((FuelGeneratorBlock) state.getBlock()).declaration();
        var generator = declaration.multi()
                ? new FuelTurbineBlockEntity(type, pos, state)
                : new FuelGeneratorBlockEntity(type, pos, state);
        generator.runtime.seal();
        return generator;
    }

    FuelGeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        var declaration = ((FuelGeneratorBlock) state.getBlock()).declaration();
        var recipes = RecipeMap.RECIPE_MAPS.get(declaration.fuelMap());
        tanks = runtime.parts()
                .add(TANKS, c -> new FuelTanks(c, declaration.tankCapacity(), recipes, this::acceptsFluid));
        output = runtime.parts()
                .add(
                        OUTPUT,
                        c -> new GeneratedEnergy(
                                c,
                                declaration.output().perTick(),
                                declaration.amperes(),
                                2,
                                this::emitGeneratedEnergy));
        cycle = runtime.parts()
                .add(
                        CYCLE,
                        c -> new FuelCycle(c, recipes, declaration.efficiency(), tanks.fuel, tanks.exhaust, output));
        control = runtime.parts().add(CONTROL, c -> new ControlPanel(c, () -> output.stored() > 0, () -> emitted));
        runtime.parts().expose(FLUIDS, tanks::face);
    }

    // Neighbours can query a newly placed generator before onLoad. Only onLoad may reverse an unload.
    private void connect() {
        if (!suspended) runtime.attach();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        suspended = false;
        connect();
    }

    @Override
    public void onChunkUnloaded() {
        suspended = true;
        runtime.detach(DetachReason.UNLOAD);
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        suspended = true;
        runtime.detach(DetachReason.UNLOAD);
        super.setRemoved();
    }

    public final void replaced() {
        suspended = true;
        runtime.detach(DetachReason.REMOVE);
    }

    public FuelGenerator declaration() {
        return ((FuelGeneratorBlock) getBlockState().getBlock()).declaration();
    }

    public long storedEnergy() {
        return output.stored();
    }

    public boolean isStopped() {
        return control.stopped();
    }

    public boolean isFormed() {
        return formed;
    }

    public int fuelAmount() {
        return tanks.fuel.getFluidAmount();
    }

    public int exhaustAmount() {
        int amount = 0;
        for (GTFluidTank tank : tanks.exhaust) amount += tank.getFluidAmount();
        return amount;
    }

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control.view();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, FuelGeneratorBlockEntity be) {
        if (level instanceof ServerLevel server) be.dispatch(server);
    }

    public final void tick() {
        if (level instanceof ServerLevel server) dispatch(server);
    }

    private void dispatch(ServerLevel server) {
        connect();
        runtime.serverTick(server, step);
    }

    private void tickServer(ServerLevel server) {
        emitted = false;
        if (control.allows(refreshStructure())) {
            cycle.burn();
            emitted = output.emit(server.getGameTime()) > 0;
        }
        // A receiver can synchronously remove us during emission. Never replace its new block.
        if (runtime.context().canMutate()) updateAppearance(server);
    }

    /** Multiblock controllers replace this with the structure check. */
    protected boolean refreshStructure() {
        return true;
    }

    protected long emitGeneratedEnergy(long packet, long packets) {
        FuelOutput output = declaration().output();
        // A distance of one is the adjacent back face; share the normal transfer path with back().
        if (output.back() || output.behind() == 1)
            return EnergyTransfer.emitEnergyToSide(energyType(), front().getOpposite(), packet, packets, this);
        if (output.behind() > 1) return injectBehind(packet, packets);
        return EnergyTransfer.emitEnergyToSide(energyType(), front(), packet, packets, this);
    }

    private long injectBehind(long packet, long packets) {
        Direction back = front().getOpposite();
        BlockPos target = worldPosition.relative(back, declaration().output().behind());
        if (level == null || !level.hasChunkAt(target)) return 0;
        if (!(level.getBlockEntity(target) instanceof EnergyBlock receiver)) return 0;
        return receiver.doEnergyInjection(energyType(), back.getOpposite(), packet, packets, true);
    }

    private void updateAppearance(ServerLevel server) {
        BlockState state = getBlockState();
        boolean running = output.stored() > 0;
        if (state.getValue(FuelGeneratorBlock.RUNNING) == running && state.getValue(FuelGeneratorBlock.LIT) == emitted)
            return;
        server.setBlock(
                worldPosition,
                state.setValue(FuelGeneratorBlock.RUNNING, running).setValue(FuelGeneratorBlock.LIT, emitted),
                3);
    }

    protected Direction front() {
        return getBlockState().getValue(FuelGeneratorBlock.FACING);
    }

    @Override
    public void setBlockState(BlockState state) {
        Direction oldFacing = getBlockState().hasProperty(FuelGeneratorBlock.FACING)
                ? getBlockState().getValue(FuelGeneratorBlock.FACING)
                : null;
        super.setBlockState(state);
        Direction newFacing =
                state.hasProperty(FuelGeneratorBlock.FACING) ? state.getValue(FuelGeneratorBlock.FACING) : null;
        if (oldFacing != newFacing) invalidateBlockCapabilities();
    }

    protected boolean acceptsFluid(@Nullable Direction side) {
        return true;
    }

    protected EnergyType energyType() {
        return declaration().output().type();
    }

    private boolean outputs(EnergyType type, @Nullable Direction side) {
        if (type != energyType() || declaration().output().behind() > 0) return false;
        if (side == null) return true;
        return declaration().output().front() ? side == front() : side == front().getOpposite();
    }

    @Override
    public boolean isEnergyType(EnergyType type, @Nullable Direction side, boolean emitting) {
        return emitting && outputs(type, side);
    }

    @Override
    public java.util.Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return List.of(energyType());
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, @Nullable Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, @Nullable Direction side, boolean theoretical) {
        return outputs(type, side) && (theoretical || control.allows(isFormed()) && output.hasPacket());
    }

    @Override
    public long doEnergyInjection(EnergyType type, @Nullable Direction side, long size, long amount, boolean doInject) {
        return 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long doEnergyExtraction(
            EnergyType type, @Nullable Direction side, long size, long amount, boolean doExtract) {
        return 0;
    }

    @Override
    public long getEnergyOffered(EnergyType type, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergySizeInputMax(EnergyType type, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType type, @Nullable Direction side) {
        return outputs(type, side) ? declaration().output().perTick() : 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, @Nullable Direction side) {
        return getEnergySizeOutputMin(type, side);
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType type, @Nullable Direction side) {
        return getEnergySizeOutputMin(type, side);
    }

    @Override
    public long getEnergyStored(EnergyType type, @Nullable Direction side) {
        return type == energyType() ? output.stored() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, @Nullable Direction side) {
        return type == energyType() ? output.capacity() : 0;
    }

    private GTFluidHandler fluids() {
        connect();
        return tanks.unsided;
    }

    @Override
    public int getTanks() {
        return fluids().getTanks();
    }

    protected GTFluidHandler portFuelTank(int tank, boolean input, boolean output) {
        connect();
        return tanks.structureTank(tank, input, output, this::isFormed);
    }

    protected GTFluidHandler portFuelTanks(boolean input, boolean output) {
        connect();
        return tanks.structure(input, output, this::isFormed);
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return fluids().getFluidInTank(tank);
    }

    @Override
    public int getTankCapacity(int tank) {
        return fluids().getTankCapacity(tank);
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return fluids().isFluidValid(tank, stack);
    }

    @Override
    public int fill(FluidAmount stack, FluidAction action) {
        return fluids().fill(stack, action);
    }

    @Override
    public FluidAmount drain(FluidAmount stack, FluidAction action) {
        return fluids().drain(stack, action);
    }

    @Override
    public FluidAmount drain(int amount, FluidAction action) {
        return fluids().drain(amount, action);
    }

    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        connect();
        return isRemoved() || suspended ? null : filling ? tanks.funnel : tanks.tap;
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        connect();
        return runtime.port(FLUIDS, side);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        writeMachine(tag, lookup);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        readMachine(tag, lookup);
    }

    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putLong("gt.energy", output.stored());
        tag.putBoolean("gt.stopped", control.stopped());
        tag.putBoolean("gt.formed", formed);
        tanks.write(tag, lookup);
    }

    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        output.restore(tag.getLong("gt.energy"));
        control.restoreStopped(tag.getBoolean("gt.stopped"));
        formed = !tag.contains("gt.formed") || tag.getBoolean("gt.formed");
        tanks.read(tag, lookup);
    }
}
