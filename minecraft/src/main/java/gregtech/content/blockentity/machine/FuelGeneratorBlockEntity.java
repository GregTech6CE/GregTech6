package gregtech.content.blockentity.machine;

import gregtech.api.addon.machine.FuelGenerator;
import gregtech.api.addon.machine.FuelOutput;
import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.content.block.machine.FuelGeneratorBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.engine.addon.AddonMachines;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.EnergyView;
import gregtech.engine.machine.FuelCycle;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.recipe.RecipeMap;
import java.util.function.LongConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fluid fuel to fixed-size GT packets. The host chooses when to burn fuel and where to route output.
 * Built-in engines and turbines do not use this class.
 */
public class FuelGeneratorBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy.Output,
                GTFluidHandler.Delegating,
                gregtech.engine.fluid.FluidToolTarget,
                MachineControl.Provider {
    private final FuelGenerator declaration;
    private final MachineTanks tanks;
    private final EnergyBuffer output;
    private final FuelCycle cycle;
    private final ControlPanel control;
    protected boolean formed = true;
    private boolean emitted;

    public EnergyConversionMeter conversionMeter() {
        return output.meter();
    }

    public FuelGeneratorBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, AddonMachines.AcceptedFuel accepted) {
        super(type, pos, state, StateFormat.FLAT_LOCAL);
        declaration = accepted.declaration();
        var recipes = RecipeMap.RECIPE_MAPS.get(declaration.fuelMap());
        int capacity = declaration.tankCapacity();
        tanks = MachineTanks.singleInput(
                context,
                capacity,
                recipes == null ? 0 : recipes.fluidOutputTanks,
                capacity,
                stack -> recipes != null && recipes.containsInput(stack));
        output = EnergyBuffer.generator(
                context, declaration.output().perTick(), declaration.amperes(), 2, this::emitGeneratedEnergy);
        cycle = new FuelCycle(context, recipes, declaration.efficiency(), tanks, output);
        control = new ControlPanel(context, () -> output.stored() > 0, () -> emitted);
        exposeFluids(side -> acceptsFluid(side) ? tanks.port() : null);
    }

    public FuelGenerator declaration() {
        return declaration;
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
        return tanks.inputs()[0].getFluid().amountInt();
    }

    public int exhaustAmount() {
        int amount = 0;
        for (var tank : tanks.outputs()) amount += tank.getFluid().amountInt();
        return amount;
    }

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control.view();
    }

    @Override
    protected void tickServer(ServerLevel server) {
        emitted = false;
        if (control.allows(refreshStructure())) {
            cycle.burn();
            emitted = output.emit(server.getGameTime()) > 0;
        }
        // A receiver can synchronously remove us during emission. Never replace its new block.
        if (canMutate()) updateAppearance(server);
    }

    /** Multiblock controllers replace this with the structure check. */
    protected boolean refreshStructure() {
        return true;
    }

    protected void emitGeneratedEnergy(long packet, long packets, LongConsumer receipt) {
        FuelOutput output = declaration().output();
        // A distance of one is the adjacent back face; share the normal transfer path with back().
        if (output.back() || output.behind() == 1)
            EnergyTransfer.emitEnergyToSide(energyType(), front().getOpposite(), packet, packets, this, receipt);
        else if (output.behind() > 1) receipt.accept(injectBehind(packet, packets));
        else EnergyTransfer.emitEnergyToSide(energyType(), front(), packet, packets, this, receipt);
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
        if (oldFacing != newFacing) refreshPortAccess();
    }

    protected boolean acceptsFluid(@Nullable Direction side) {
        return true;
    }

    @Override
    public EnergyType energyType() {
        return declaration().output().type();
    }

    @Override
    public EnergyView.Output energyStore() {
        return output;
    }

    @Override
    public boolean outputSide(@Nullable Direction side) {
        if (declaration().output().behind() > 0) return false;
        if (side == null) return true;
        return declaration().output().front() ? side == front() : side == front().getOpposite();
    }

    @Override
    public boolean outputEnabled() {
        return control.allows(isFormed()) && output.hasPacket();
    }

    @Override
    public GTFluidHandler delegate() {
        connect();
        return tanks.port();
    }

    protected GTFluidHandler portFuelTank(int tank, boolean input, boolean output) {
        connect();
        return tank < 0 ? null : tanks.port(tank, input, output, this::isFormed);
    }

    protected GTFluidHandler portFuelTanks(boolean input, boolean output) {
        connect();
        return tanks.port(-1, input, output, this::isFormed);
    }

    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        connect();
        return isRemoved() || level != null && !canRead() ? null : tanks.tool(filling);
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        output.save(tag, "gt.energy");
        tag.putBoolean("gt.stopped", control.stopped());
        tag.putBoolean("gt.formed", formed);
        tanks.saveNative(tag, "gt.fuel", i -> "gt.exhaust" + i, lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        emitted = false;
        output.load(tag, "gt.energy");
        control.restoreStopped(tag.getBoolean("gt.stopped"));
        formed = !tag.contains("gt.formed") || tag.getBoolean("gt.formed");
        tanks.loadNative(tag, "gt.fuel", i -> "gt.exhaust" + i, true, lookup);
    }
}
