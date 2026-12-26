package gregtech.content.blockentity.machine;

import gregtech.api.addon.machine.FuelGenerator;
import gregtech.api.addon.machine.FuelOutput;
import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.content.block.machine.FuelGeneratorBlock;
import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.IEnergyBlock;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidTank;
import gregtech.engine.recipe.FluidFuelBatch;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fluid fuel to one energy packet per tick. The buffer spends the packet only after a receiver accepts it.
 * Built-in engines and turbines do not use this class.
 */
public class FuelGeneratorBlockEntity extends CoveredBlockEntity
        implements IEnergyBlock,
                GTFluidHandler,
                gregtech.engine.fluid.FluidToolTarget,
                gregtech.api.platform.machine.MachineControl.Provider {
    private final GTFluidTank fuel;
    private final List<GTFluidTank> exhaust;
    private final RecipeMap recipes;
    private long stored;
    private boolean stopped;
    protected boolean formed = true;
    private boolean emitted;
    private final gregtech.engine.energy.EnergyConversionMeter conversionMeter =
            new gregtech.engine.energy.EnergyConversionMeter();

    public gregtech.engine.energy.EnergyConversionMeter conversionMeter() {
        return conversionMeter;
    }

    private final gregtech.api.platform.machine.MachineControl control =
            gregtech.engine.machine.MachineControls.switchable(
                    this,
                    () -> !stopped,
                    value -> {
                        stopped = !value;
                        setChanged();
                    },
                    () -> stored > 0,
                    () -> emitted);

    public FuelGeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        FuelGenerator declaration = declaration();
        recipes = RecipeMap.RECIPE_MAPS.get(declaration.fuelMap());
        int outputs = recipes == null ? 0 : recipes.fluidOutputTanks;
        fuel = new GTFluidTank(declaration.tankCapacity(), stack -> recipes != null && recipes.containsInput(stack)) {
            @Override
            protected void onContentsChanged() {
                setChanged();
            }
        };
        var tanks = new ArrayList<GTFluidTank>();
        for (int i = 0; i < outputs; i++) {
            tanks.add(new GTFluidTank(declaration.tankCapacity()) {
                @Override
                protected void onContentsChanged() {
                    setChanged();
                }
            });
        }
        exhaust = List.copyOf(tanks);
    }

    public FuelGenerator declaration() {
        return ((FuelGeneratorBlock) getBlockState().getBlock()).declaration();
    }

    public long storedEnergy() {
        return stored;
    }

    public boolean isStopped() {
        return stopped;
    }

    public boolean isFormed() {
        return formed;
    }

    public int fuelAmount() {
        return fuel.getFluidAmount();
    }

    public int exhaustAmount() {
        int amount = 0;
        for (GTFluidTank tank : exhaust) amount += tank.getFluidAmount();
        return amount;
    }

    @Override
    public gregtech.api.platform.machine.MachineControl machineControl(Direction side) {
        return control;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, FuelGeneratorBlockEntity be) {
        be.tick();
    }

    public void tick() {
        emitted = false;
        if (level == null || level.isClientSide) return;
        if (refreshStructure() && !stopped) {
            burn();
            emit();
        }
        updateAppearance();
    }

    /** Multiblock controllers replace this with the structure check. */
    protected boolean refreshStructure() {
        return true;
    }

    private void burn() {
        if (recipes == null || fuel.isEmpty()) return;
        long room = Math.multiplyExact(declaration().output().perTick(), 2) - stored;
        if (room <= 0) return;
        var outputs = new ArrayList<FluidAmount>();
        int[] capacities = new int[exhaust.size()];
        for (int i = 0; i < exhaust.size(); i++) {
            outputs.add(exhaust.get(i).getFluid());
            capacities[i] = exhaust.get(i).getCapacity();
        }
        boolean matched = false;
        FluidAmount input = fuel.getFluid();
        var candidates = recipes.fluidInputCandidates(input);
        Iterable<Recipe> rows = candidates != null ? candidates : recipes.recipeRows;
        int efficiency = declaration().efficiency();
        for (Recipe recipe : rows) {
            var plan = FluidFuelBatch.plan(recipe, input, outputs, capacities, room, efficiency);
            if (plan == null || plan.energy() <= 0 || plan.energy() > Long.MAX_VALUE - stored) continue;
            fuel.setFluid(plan.input());
            for (int i = 0; i < exhaust.size(); i++)
                exhaust.get(i).setFluid(plan.outputs().get(i));
            stored += plan.energy();
            matched = true;
            setChanged();
            break;
        }
        if (!matched && !recipes.containsInput(fuel.getFluid())) {
            fuel.setFluid(FluidAmount.EMPTY);
            setChanged();
        }
    }

    private void emit() {
        long packet = declaration().output().perTick();
        if (packet < 1 || stored < packet) return;
        long packets = Math.min(declaration().amperes(), stored / packet);
        long sent = emitGeneratedEnergy(packet, packets);
        conversionMeter.output(level.getGameTime(), packet, sent);
        if (sent > 0) {
            stored -= packet * sent;
            emitted = true;
            setChanged();
        }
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

    private void updateAppearance() {
        BlockState state = getBlockState();
        boolean running = stored > 0;
        if (state.getValue(FuelGeneratorBlock.RUNNING) == running && state.getValue(FuelGeneratorBlock.LIT) == emitted)
            return;
        level.setBlock(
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
        if (oldFacing != newFacing) {
            invalidateBlockCapabilities();
        }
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
        return outputs(type, side)
                && (theoretical
                        || !stopped
                                && formed
                                && stored >= declaration().output().perTick());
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
        return type == energyType() ? stored : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, @Nullable Direction side) {
        return type == energyType() ? Math.max(stored, declaration().output().perTick() * 2) : 0;
    }

    @Override
    public int getTanks() {
        return 1 + exhaust.size();
    }

    protected GTFluidHandler portFuelTank(int tank, boolean input, boolean output) {
        if (tank < 0 || tank >= getTanks()) return null;
        return new gregtech.engine.fluid.FluidPort(
                tank == 0 ? fuel : exhaust.get(tank - 1), tank == 0 && input, tank > 0 && output);
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        if (tank == 0) return fuel.getFluid();
        return tank > 0 && tank <= exhaust.size() ? exhaust.get(tank - 1).getFluid() : FluidAmount.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        if (tank == 0) return fuel.getCapacity();
        return tank > 0 && tank <= exhaust.size() ? exhaust.get(tank - 1).getCapacity() : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return tank == 0 && fuel.isFluidValid(stack);
    }

    @Override
    public int fill(FluidAmount stack, FluidAction action) {
        return fuel.fill(stack, action);
    }

    @Override
    public FluidAmount drain(FluidAmount stack, FluidAction action) {
        for (GTFluidTank tank : exhaust) {
            FluidAmount drained = tank.drain(stack, action);
            if (!drained.isEmpty()) return drained;
        }
        return FluidAmount.EMPTY;
    }

    @Override
    public FluidAmount drain(int amount, FluidAction action) {
        for (GTFluidTank tank : exhaust) {
            FluidAmount drained = tank.drain(amount, action);
            if (!drained.isEmpty()) return drained;
        }
        return FluidAmount.EMPTY;
    }

    /**
     * Attachments bypass the facing capability: funnels only reach the fuel tank, taps and
     * nozzles drain exhaust first and then fall back to fuel, as the original generators did.
     */
    private final GTFluidHandler toolFill = new GTFluidHandler() {
        public int getTanks() {
            return 1;
        }

        public FluidAmount getFluidInTank(int tank) {
            return tank == 0 ? fuel.getFluid() : FluidAmount.EMPTY;
        }

        public int getTankCapacity(int tank) {
            return tank == 0 ? fuel.getCapacity() : 0;
        }

        public boolean isFluidValid(int tank, FluidAmount stack) {
            return tank == 0 && fuel.isFluidValid(stack);
        }

        public int fill(FluidAmount stack, FluidAction action) {
            return fuel.fill(stack, action);
        }

        public FluidAmount drain(FluidAmount stack, FluidAction action) {
            return FluidAmount.EMPTY;
        }

        public FluidAmount drain(int amount, FluidAction action) {
            return FluidAmount.EMPTY;
        }
    };

    private final GTFluidHandler toolDrain = new GTFluidHandler() {
        public int getTanks() {
            return 1 + exhaust.size();
        }

        public FluidAmount getFluidInTank(int tank) {
            if (tank < 0) return FluidAmount.EMPTY;
            if (tank < exhaust.size()) return exhaust.get(tank).getFluid();
            return tank == exhaust.size() ? fuel.getFluid() : FluidAmount.EMPTY;
        }

        public int getTankCapacity(int tank) {
            if (tank < 0) return 0;
            if (tank < exhaust.size()) return exhaust.get(tank).getCapacity();
            return tank == exhaust.size() ? fuel.getCapacity() : 0;
        }

        public boolean isFluidValid(int tank, FluidAmount stack) {
            return false;
        }

        public int fill(FluidAmount stack, FluidAction action) {
            return 0;
        }

        public FluidAmount drain(FluidAmount stack, FluidAction action) {
            for (GTFluidTank tank : exhaust) {
                FluidAmount drained = tank.drain(stack, action);
                if (!drained.isEmpty()) return drained;
            }
            return fuel.drain(stack, action);
        }

        public FluidAmount drain(int amount, FluidAction action) {
            for (GTFluidTank tank : exhaust) {
                FluidAmount drained = tank.drain(amount, action);
                if (!drained.isEmpty()) return drained;
            }
            return fuel.drain(amount, action);
        }
    };

    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        return isRemoved() ? null : filling ? toolFill : toolDrain;
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return acceptsFluid(side) ? this : null;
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
        tag.putLong("gt.energy", stored);
        tag.putBoolean("gt.stopped", stopped);
        tag.putBoolean("gt.formed", formed);
        tag.put("gt.fuel", gregtech.bridge.stack.NbtCompat.writeTank(fuel, new CompoundTag(), lookup));
        for (int i = 0; i < exhaust.size(); i++)
            tag.put(
                    "gt.exhaust" + i,
                    gregtech.bridge.stack.NbtCompat.writeTank(exhaust.get(i), new CompoundTag(), lookup));
    }

    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        stored = Math.max(0, tag.getLong("gt.energy"));
        stopped = tag.getBoolean("gt.stopped");
        formed = !tag.contains("gt.formed") || tag.getBoolean("gt.formed");
        if (tag.contains("gt.fuel")) gregtech.bridge.stack.NbtCompat.readTank(fuel, tag.getCompound("gt.fuel"), lookup);
        for (int i = 0; i < exhaust.size(); i++) {
            if (tag.contains("gt.exhaust" + i))
                gregtech.bridge.stack.NbtCompat.readTank(exhaust.get(i), tag.getCompound("gt.exhaust" + i), lookup);
        }
    }
}
