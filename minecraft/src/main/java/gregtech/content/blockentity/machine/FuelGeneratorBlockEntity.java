package gregtech.content.blockentity.machine;

import gregtech.api.addon.machine.FuelGenerator;
import gregtech.api.addon.machine.FuelOutput;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.IEnergyBlock;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.FluidTransferReceiver;
import gregtech.engine.fluid.FluidTransferSource;
import gregtech.engine.recipe.FluidFuelBatch;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.stack.NbtCompat;
import gregtech.content.block.machine.FuelGeneratorBlock;
import gregtech.content.blockentity.GTBlockEntity;
import gregtech.content.data.GregTechTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/**
 * Fluid fuel to one energy packet per tick. The buffer spends the packet only after a receiver accepts it.
 * Built-in engines and turbines do not use this class.
 */
public class FuelGeneratorBlockEntity extends GTBlockEntity implements IEnergyBlock, FluidTransferSource, FluidTransferReceiver,
        gregtech.engine.fluid.FluidToolTarget, gregtech.api.platform.machine.MachineControl.Provider {
    private final FluidTankGT fuel;
    private final List<FluidTankGT> exhaust;
    private final RecipeMap recipes;
    private long stored;
    private boolean stopped;
    protected boolean formed = true;
    private boolean emitted;
    private GregTechTags.Tag energy;
    private final gregtech.engine.energy.EnergyConversionMeter conversionMeter = new gregtech.engine.energy.EnergyConversionMeter();

    public gregtech.engine.energy.EnergyConversionMeter conversionMeter() { return conversionMeter; }
//? if >=1.21.1 {
/**///?} else {
    @Nullable private LazyOptional<IFluidHandler> fluids;
//?}
    private final gregtech.api.platform.machine.MachineControl control = gregtech.engine.machine.MachineControls.switchable(this,
            () -> !stopped, value -> { stopped = !value; setChanged(); }, () -> stored > 0, () -> emitted);

    public FuelGeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        FuelGenerator declaration = declaration();
        recipes = RecipeMap.RECIPE_MAPS.get(declaration.fuelMap());
        int outputs = recipes == null ? 0 : recipes.fluidOutputTanks;
        fuel = new FluidTankGT(declaration.tankCapacity()) {
            @Override public boolean isFluidValid(FluidStack stack) { return recipes != null && recipes.containsInput(stack); }
        }.setOnChanged(this::setChanged);
        var tanks = new ArrayList<FluidTankGT>();
        for (int i = 0; i < outputs; i++) {
            tanks.add(new FluidTankGT(declaration.tankCapacity()).setOnChanged(this::setChanged));
        }
        exhaust = List.copyOf(tanks);
    }

    public FuelGenerator declaration() {
        return ((FuelGeneratorBlock) getBlockState().getBlock()).declaration();
    }

    public long storedEnergy() { return stored; }
    public boolean isStopped() { return stopped; }
    public boolean isFormed() { return formed; }
    public int fuelAmount() { return FluidTankGT.bindInt(fuel.getAmount()); }
    public int exhaustAmount() {
        int amount = 0;
        for (FluidTankGT tank : exhaust) amount += FluidTankGT.bindInt(tank.getAmount());
        return amount;
    }

    @Override public gregtech.api.platform.machine.MachineControl machineControl(Direction side) { return control; }

    public static void serverTick(Level level, BlockPos pos, BlockState state, FuelGeneratorBlockEntity be) { be.tick(); }

    public void tick() {
        emitted = false;
        if (level == null || level.isClientSide) return;
        boolean running = refreshStructure() && !stopped;
        if (running) {
            pullCompressedGas();
            burn();
            emit();
        }
        updateAppearance();
    }

    /** Multiblock controllers replace this with the structure check. */
    protected boolean refreshStructure() { return true; }

    /** Takes up to 1000 mB from adjacent compressed gas drums when the fuel map accepts that gas. */
    private void pullCompressedGas() {
        int budget = Math.min(1000, fuel.getCapacity() - fuelAmount());
        if (budget <= 0 || level == null) return;
        for (Direction side : Direction.values()) {
            if (budget <= 0) return;
            BlockPos neighbor = worldPosition.relative(side);
            if (!level.hasChunkAt(neighbor)) continue;
            var entity = level.getBlockEntity(neighbor);
            if (!(entity instanceof gregtech.engine.fluid.CompressedGasReceiver receiver))
                continue;
            Direction face = side.getOpposite();
            FluidStack preview = receiver.extractCompressedGas(face, budget, false);
            if (preview.isEmpty() || isRemoved() || !level.hasChunkAt(neighbor)
                    || level.getBlockEntity(neighbor) != entity || entity.isRemoved()) continue;
            budget -= receiveTransfer(preview, room -> receiver.extractCompressedGas(face, room, true));
        }
    }

    private void burn() {
        if (recipes == null || fuel.isEmpty() || hasPendingFluidTransfer()) return;
        long room = Math.multiplyExact(declaration().output().perTick(), 2) - stored;
        if (room <= 0) return;
        var outputs = new ArrayList<FluidStack>();
        int[] capacities = new int[exhaust.size()];
        for (int i = 0; i < exhaust.size(); i++) {
            outputs.add(exhaust.get(i).getFluid().copy());
            capacities[i] = exhaust.get(i).getCapacity();
        }
        boolean matched = false;
        FluidStack input = fuel.getFluid().copy();
        var candidates = recipes.fluidInputCandidates(input);
        Iterable<Recipe> rows = candidates != null ? candidates : recipes.recipeRows;
        int efficiency = declaration().efficiency();
        for (Recipe recipe : rows) {
            var plan = FluidFuelBatch.plan(recipe, input, outputs, capacities, room, efficiency);
            if (plan == null || plan.energy() <= 0 || plan.energy() > Long.MAX_VALUE - stored) continue;
            fuel.setFluid(plan.input());
            for (int i = 0; i < exhaust.size(); i++) exhaust.get(i).setFluid(plan.outputs().get(i));
            stored += plan.energy();
            matched = true;
            setChanged();
            break;
        }
        if (!matched && !recipes.containsInput(fuel.getFluid())) {
            fuel.setFluid(FluidStack.EMPTY);
            setChanged();
        }
    }

    private void emit() {
        long packet = declaration().output().perTick();
        if (packet < 1 || stored < packet || energyType() == null) return;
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
        Direction side = output.front() ? front() : front().getOpposite();
        return EnergyTransfer.emitEnergyTo(energyType(), side, Math.max(1, output.behind()), packet, packets, this);
    }

    private void updateAppearance() {
        BlockState state = getBlockState();
        boolean running = stored > 0;
        if (state.getValue(FuelGeneratorBlock.RUNNING) == running && state.getValue(FuelGeneratorBlock.LIT) == emitted) return;
        level.setBlock(worldPosition, state.setValue(FuelGeneratorBlock.RUNNING, running).setValue(FuelGeneratorBlock.LIT, emitted), 3);
    }

    protected Direction front() { return getBlockState().getValue(FuelGeneratorBlock.FACING); }

    protected boolean acceptsFluid(@Nullable Direction side) { return true; }

//? if >=1.21.1 {
/*    public IFluidHandler fluidCapability(@Nullable Direction side) {
        return !isRemoved() && acceptsFluid(side) ? this : null;
    }

*///?} else {
//?}
    protected GregTechTags.Tag energyType() {
        if (energy != null) return energy;
        String name = declaration().output().type().name();
        energy = GregTechTags.Energy.ALL.stream().filter(tag -> tag.getShortName().equalsIgnoreCase(name)).findFirst().orElse(null);
        return energy;
    }

    private boolean outputs(GregTechTags.Tag type, @Nullable Direction side) {
        if (type != energyType() || declaration().output().behind() > 0) return false;
        if (side == null) return true;
        return declaration().output().front() ? side == front() : side == front().getOpposite();
    }

    @Override public boolean isEnergyType(GregTechTags.Tag type, @Nullable Direction side, boolean emitting) {
        return emitting && outputs(type, side);
    }
    @Override public java.util.Collection<GregTechTags.Tag> getEnergyTypes(@Nullable Direction side) {
        return energyType() == null ? List.of() : List.of(energyType());
    }
    @Override public boolean isEnergyAcceptingFrom(GregTechTags.Tag type, @Nullable Direction side, boolean theoretical) { return false; }
    @Override public boolean isEnergyEmittingTo(GregTechTags.Tag type, @Nullable Direction side, boolean theoretical) {
        return outputs(type, side) && (theoretical || !stopped && formed && stored >= declaration().output().perTick());
    }
    @Override public long doEnergyInjection(GregTechTags.Tag type, @Nullable Direction side, long size, long amount, boolean doInject) { return 0; }
    @Override public long getEnergyDemanded(GregTechTags.Tag type, @Nullable Direction side, long size) { return 0; }
    @Override public long doEnergyExtraction(GregTechTags.Tag type, @Nullable Direction side, long size, long amount, boolean doExtract) { return 0; }
    @Override public long getEnergyOffered(GregTechTags.Tag type, @Nullable Direction side, long size) { return 0; }
    @Override public long getEnergySizeInputMin(GregTechTags.Tag type, @Nullable Direction side) { return 0; }
    @Override public long getEnergySizeInputRecommended(GregTechTags.Tag type, @Nullable Direction side) { return 0; }
    @Override public long getEnergySizeInputMax(GregTechTags.Tag type, @Nullable Direction side) { return 0; }
    @Override public long getEnergySizeOutputMin(GregTechTags.Tag type, @Nullable Direction side) {
        return outputs(type, side) ? declaration().output().perTick() : 0;
    }
    @Override public long getEnergySizeOutputRecommended(GregTechTags.Tag type, @Nullable Direction side) {
        return getEnergySizeOutputMin(type, side);
    }
    @Override public long getEnergySizeOutputMax(GregTechTags.Tag type, @Nullable Direction side) {
        return getEnergySizeOutputMin(type, side);
    }
    @Override public long getEnergyStored(GregTechTags.Tag type, @Nullable Direction side) {
        return type == energyType() ? stored : 0;
    }
    @Override public long getEnergyCapacity(GregTechTags.Tag type, @Nullable Direction side) {
        return type == energyType() ? Math.max(stored, declaration().output().perTick() * 2) : 0;
    }

    @Override public int getTanks() { return 1 + exhaust.size(); }
    protected IFluidHandler portFuelTank(int tank, boolean input, boolean output) {
        if (tank < 0 || tank >= getTanks()) return null;
        return new gregtech.engine.fluid.FluidPort(tank == 0 ? toolFill : exhaust.get(tank - 1),
                tank == 0 && input, tank > 0 && output);
    }
    @Override public FluidStack getFluidInTank(int tank) {
        if (tank == 0) return fuel.getFluid().copy();
        return tank > 0 && tank <= exhaust.size() ? exhaust.get(tank - 1).getFluid().copy() : FluidStack.EMPTY;
    }
    @Override public int getTankCapacity(int tank) {
        if (tank == 0) return fuel.getCapacity();
        return tank > 0 && tank <= exhaust.size() ? exhaust.get(tank - 1).getCapacity() : 0;
    }
    @Override public boolean isFluidValid(int tank, FluidStack stack) { return tank == 0 && fuel.isFluidValid(stack); }
    @Override public int fill(FluidStack stack, FluidAction action) {
        return isRemoved() || !fuel.isFluidValid(stack) ? 0 : fuel.fill(stack, action);
    }
    @Override public int receiveTransfer(FluidStack stack, IntFunction<FluidStack> supply) {
        return isRemoved() || !fuel.isFluidValid(stack) ? 0 : fuel.receiveTransfer(stack, supply);
    }
    @Override public int transferOut(FluidStack stack, ToIntFunction<FluidStack> receive) {
        if (isRemoved()) return 0;
        var tank = drainableExhaust(stack);
        return tank == null ? 0 : tank.transferOut(stack, receive);
    }

    private @Nullable FluidTankGT drainableExhaust(FluidStack stack) {
        for (var tank : exhaust) {
            if (!tank.drain(stack, FluidAction.SIMULATE).isEmpty()) return tank;
        }
        return null;
    }
    @Override public FluidStack drain(FluidStack stack, FluidAction action) {
        for (FluidTankGT tank : exhaust) {
            FluidStack drained = tank.drain(stack, action);
            if (!drained.isEmpty()) return drained;
        }
        return FluidStack.EMPTY;
    }
    @Override public FluidStack drain(int amount, FluidAction action) {
        for (FluidTankGT tank : exhaust) {
            FluidStack drained = tank.drain(amount, action);
            if (!drained.isEmpty()) return drained;
        }
        return FluidStack.EMPTY;
    }

    /**
     * Attachments bypass the facing capability: funnels only reach the fuel tank, taps and
     * nozzles drain exhaust first and then fall back to fuel, as the original generators did.
     */
    private final FluidTransferReceiver toolFill = new FluidTransferReceiver() {
        public int getTanks() { return 1; }
        public FluidStack getFluidInTank(int tank) { return tank == 0 ? fuel.getFluid().copy() : FluidStack.EMPTY; }
        public int getTankCapacity(int tank) { return tank == 0 ? fuel.getCapacity() : 0; }
        public boolean isFluidValid(int tank, FluidStack stack) { return tank == 0 && fuel.isFluidValid(stack); }
        public int fill(FluidStack stack, FluidAction action) { return FuelGeneratorBlockEntity.this.fill(stack, action); }
        public int receiveTransfer(FluidStack stack, IntFunction<FluidStack> supply) {
            return FuelGeneratorBlockEntity.this.receiveTransfer(stack, supply);
        }
        public FluidStack drain(FluidStack stack, FluidAction action) { return FluidStack.EMPTY; }
        public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
    };

    private final FluidTransferSource toolDrain = new FluidTransferSource() {
        public int getTanks() { return 1 + exhaust.size(); }
        public FluidStack getFluidInTank(int tank) {
            if (tank < 0) return FluidStack.EMPTY;
            if (tank < exhaust.size()) return exhaust.get(tank).getFluid().copy();
            return tank == exhaust.size() ? fuel.getFluid().copy() : FluidStack.EMPTY;
        }
        public int getTankCapacity(int tank) {
            if (tank < 0) return 0;
            if (tank < exhaust.size()) return exhaust.get(tank).getCapacity();
            return tank == exhaust.size() ? fuel.getCapacity() : 0;
        }
        public boolean isFluidValid(int tank, FluidStack stack) { return false; }
        public int fill(FluidStack stack, FluidAction action) { return 0; }
        public int transferOut(FluidStack stack, ToIntFunction<FluidStack> receive) {
            if (isRemoved()) return 0;
            var tank = drainableExhaust(stack);
            return (tank == null ? fuel : tank).transferOut(stack, receive);
        }
        public FluidStack drain(FluidStack stack, FluidAction action) {
            for (FluidTankGT tank : exhaust) {
                FluidStack drained = tank.drain(stack, action);
                if (!drained.isEmpty()) return drained;
            }
            return fuel.drain(stack, action);
        }
        public FluidStack drain(int amount, FluidAction action) {
            for (FluidTankGT tank : exhaust) {
                FluidStack drained = tank.drain(amount, action);
                if (!drained.isEmpty()) return drained;
            }
            return fuel.drain(amount, action);
        }
    };

    @Override
    public IFluidHandler fluidToolHandler(Direction side, boolean filling) {
        return isRemoved() ? null : filling ? toolFill : toolDrain;
    }

//? if <1.21.1 {
    @Override public void invalidateCaps() {
        super.invalidateCaps();
        if (fluids != null) fluids.invalidate();
        fluids = null;
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.FLUID_HANDLER && acceptsFluid(side)) {
            if (fluids == null || !fluids.isPresent()) fluids = LazyOptional.of(() -> this);
            return fluids.cast();
        }
        return super.getCapability(cap, side);
    }
//?}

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
        tag.put("gt.fuel", writeFluidTank(fuel, lookup));
        for (int i = 0; i < exhaust.size(); i++)
            tag.put("gt.exhaust" + i, writeFluidTank(exhaust.get(i), lookup));
    }

    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        stored = Math.max(0, tag.getLong("gt.energy"));
        stopped = tag.getBoolean("gt.stopped");
        formed = !tag.contains("gt.formed") || tag.getBoolean("gt.formed");
        if (tag.contains("gt.fuel"))
            readFluidTank(fuel, tag.getCompound("gt.fuel"), lookup);
        for (int i = 0; i < exhaust.size(); i++) {
            if (tag.contains("gt.exhaust" + i))
                readFluidTank(exhaust.get(i), tag.getCompound("gt.exhaust" + i), lookup);
        }
    }

    @Override public boolean hasPendingFluidTransfer() {
        return fuel.hasPendingTransfer() || exhaust.stream().anyMatch(FluidTankGT::hasPendingTransfer);
    }

    private static CompoundTag writeFluidTank(FluidTankGT tank, @Nullable HolderLookup.Provider lookup) {
        // Keep the loader tank format used by existing generators.
//? if >=1.21.1 {
        /*var tag = new CompoundTag();
        if (!tank.isEmpty()) tag.put("Fluid", NbtCompat.saveFluid(tank.getFluid(), lookup));
        return tag;
*///?} else {
        return (CompoundTag) NbtCompat.saveFluid(tank.getFluid(), lookup);
//?}
    }

    private static void readFluidTank(FluidTankGT tank, CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        boolean nested = tag.contains("Fluid");
        var fluid = NbtCompat.readFluid(nested ? tag.getCompound("Fluid") : tag, lookup);
        long amount = nested && tag.contains("Amount") ? tag.getLong("Amount") : fluid.getAmount();
        tank.setFluid(fluid, amount);
    }
}
