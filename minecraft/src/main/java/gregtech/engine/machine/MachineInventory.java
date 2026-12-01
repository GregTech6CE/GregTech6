package gregtech.engine.machine;

import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.FluidTransferReceiver;
import gregtech.engine.fluid.FluidTransferSource;
import gregtech.engine.recipe.RecipeInputs;
import gregtech.engine.recipe.RecipeMap;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/** Items, input tanks and output tanks of a basic machine, including the block-facing fluid contract. */
public final class MachineInventory implements FluidTransferSource, FluidTransferReceiver {
    private final RecipeMap recipeMap;
    private final MachineItemHandler items;
    private final MachineItemHandler potionInput;
    private final FluidTankGT[] tanksInput;
    private final FluidTankGT[] tanksOutput;
    private final int inputCount;
    private final int potionCount;
    private final Runnable onChanged;

    public MachineInventory(RecipeMap recipeMap, int parallelLimit, Runnable onChanged) {
        this.recipeMap = recipeMap;
        this.onChanged = onChanged;
        this.inputCount = recipeMap.itemInputSlots;
        this.potionCount = recipeMap.potionInputSlots;
        this.items = new MachineItemHandler(inputCount + recipeMap.itemOutputSlots, inputCount, onChanged);
        this.potionInput = potionCount > 0 ? new PotionInput(onChanged) : null;
        if (potionCount > 0)
            this.items.setInputFilter(stack -> !(stack.getItem() instanceof net.minecraft.world.item.PotionItem));
        this.tanksInput = new FluidTankGT[recipeMap.fluidInputTanks];
        this.tanksOutput = new FluidTankGT[recipeMap.fluidOutputTanks];
        // GT6's MultiTileEntityBasicMachine starts input tanks at 1000 mB and scales each fluid's
        // largest recipe amount by parallel × 2.
        for (int i = 0; i < tanksInput.length; i++) {
            tanksInput[i] = new FluidTankGT(MachineFluidRules.INPUT_BASE_CAPACITY).setOnChanged(onChanged);
            tanksInput[i].setAdjustableCapacity(recipeMap::indexedMinTankSize,
                    MachineFluidRules.inputCapacityMultiplier(parallelLimit));
        }
        // GT6's MultiTileEntityBasicMachine output tanks are unbounded (new FluidTankGT()); a finite
        // cap silently refuses every recipe whose single output is larger than that cap.
        for (int i = 0; i < tanksOutput.length; i++) {
            tanksOutput[i] = new FluidTankGT(Long.MAX_VALUE).setOnChanged(onChanged);
        }
    }

    /**
     * Saved capacities are not machine settings: old saves still carry the previous 8000 mB base
     * and output cap. Reset the bases without dropping saved contents above them.
     */
    public void restoreConfiguredTankCapacities() {
        for (var tank : tanksInput) tank.setCapacityPreservingContents(MachineFluidRules.INPUT_BASE_CAPACITY);
        for (var tank : tanksOutput) tank.setCapacityPreservingContents(Long.MAX_VALUE);
    }

    public MachineItemHandler items() { return items; }
    public MachineItemHandler potionInput() { return potionInput; }
    public FluidTankGT[] tanksInput() { return tanksInput; }
    public FluidTankGT[] tanksOutput() { return tanksOutput; }
    public int inputCount() { return inputCount; }
    public int potionCount() { return potionCount; }

    /** Ordinary input slots followed by the dedicated potion slots, in matching order. */
    public List<ItemStack> matchingInputItems() {
        var result = inputItems();
        if (potionInput != null) result.add(potionInput.getStackInSlot(0));
        return result;
    }

    /** Matching inputs followed by the output slots, used for the recipe lookup's empty-output test. */
    public List<ItemStack> matchingSlots() {
        var result = matchingInputItems();
        for (int i = inputCount; i < items.getSlots(); i++) result.add(items.getStackInSlot(i));
        return result;
    }

    /** Checks the complete snapshot and publishes the resulting job after all of its inputs are paid. */
    boolean consumeRecipeInputs(boolean outputTanks, List<ItemStack> itemInputs, List<FluidStack> fluidInputs,
            RecipeInputs.Remaining remaining, Runnable installJob) {
        var current = matchingInputItems();
        for (int i = 0; i < current.size(); i++) {
            if (!ItemStack.matches(current.get(i), itemInputs.get(i))) return false;
        }
        return FluidTankGT.consumeAvailable(outputTanks ? tanksOutput : tanksInput, fluidInputs, remaining.fluids(), () -> {
            for (int i = 0; i < inputCount; i++) items.setRecipeInput(i, remaining.items().get(i));
            if (potionInput != null) potionInput.setRecipeInput(0, remaining.items().get(inputCount));
            installJob.run();
            if (!current.isEmpty()) onChanged.run();
        });
    }

    public boolean hasItemInputSpace() {
        if (potionInput != null && potionInput.getStackInSlot(0).isEmpty()) return true;
        for (int i = 0; i < items.inputCount(); i++) {
            var stack = items.getStackInSlot(i);
            if (stack.isEmpty() || stack.getCount() < Math.min(stack.getMaxStackSize(), items.getSlotLimit(i))) return true;
        }
        return false;
    }

    public boolean hasItemOutput() {
        for (int i = items.inputCount(); i < items.getSlots(); i++)
            if (!items.getStackInSlot(i).isEmpty()) return true;
        return false;
    }

    public boolean hasFluidInputSpace() {
        for (var tank : tanksInput) if (tank.isEmpty() || tank.getAmount() < tank.capacity()) return true;
        return false;
    }

    public boolean hasFluidOutput() {
        for (var tank : tanksOutput) if (!tank.isEmpty()) return true;
        return false;
    }

    public List<ItemStack> inputItems() {
        var result = new ArrayList<ItemStack>(inputCount);
        for (int i = 0; i < inputCount; i++) result.add(items.getStackInSlot(i));
        return result;
    }

    List<FluidStack> recipeFluids(boolean outputTanks) {
        var tanks = outputTanks ? tanksOutput : tanksInput;
        var result = new ArrayList<FluidStack>(tanks.length);
        for (var tank : tanks) result.add(tank.availableFluid());
        return result;
    }

    boolean hasReservedRecipeFluid(boolean searchOutputTanks) {
        for (var tank : tanksInput) {
            if (tank.hasPendingOutput()) return true;
        }
        if (searchOutputTanks) {
            for (var tank : tanksOutput) {
                if (tank.hasPendingOutput()) return true;
            }
        }
        return false;
    }

    @Override
    public int getTanks() { return tanksInput.length + tanksOutput.length; }

    @Override
    public @NotNull FluidStack getFluidInTank(int tank) {
        if (tank < tanksInput.length) return tanksInput[tank].getFluid();
        int outIdx = tank - tanksInput.length;
        return outIdx < tanksOutput.length ? tanksOutput[outIdx].getFluid() : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        if (tank < tanksInput.length) return tanksInput[tank].getCapacity();
        int outIdx = tank - tanksInput.length;
        return outIdx < tanksOutput.length ? tanksOutput[outIdx].getCapacity() : 0;
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
        if (tank < 0 || tank >= tanksInput.length) return false;
        if (tanksInput[tank].contains(stack)) return true;
        return tanksInput[tank].isEmpty() && recipeAcceptsFluid(stack);
    }

    /**
     * GT6 {@code MultiTileEntityBasicMachine.getFluidTankFillable2}: a tank already holding the
     * fluid keeps receiving it, a new fluid needs an unclaimed recipe input and an empty tank.
     * Returning the full tank as-is keeps a surplus input from spilling into the other slots.
     */
    private FluidTankGT inputTankFor(FluidStack resource) {
        if (resource == null || resource.isEmpty()) return null;
        for (var tank : tanksInput) if (tank.contains(resource)) return tank;
        if (!recipeAcceptsFluid(resource)) return null;
        for (var tank : tanksInput)
            if (tank.isEmpty() && tank.fill(resource, FluidAction.SIMULATE) > 0) return tank;
        return null;
    }

    private boolean recipeAcceptsFluid(FluidStack resource) {
        return recipeMap != null && recipeMap.containsInput(resource);
    }

    @Override
    public int receiveTransfer(FluidStack resource, IntFunction<FluidStack> supply) {
        FluidTankGT target = inputTankFor(resource);
        return target == null ? 0 : target.receiveTransfer(resource, supply);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        FluidTankGT target = inputTankFor(resource);
        return target == null ? 0 : target.fill(resource, action);
    }

    @Override
    public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
        var tank = drainableTank(tanksOutput, resource);
        return tank == null ? FluidStack.EMPTY : tank.drain(resource, action);
    }

    @Override
    public int transferOut(FluidStack resource, ToIntFunction<FluidStack> receive) {
        var tank = drainableTank(tanksOutput, resource);
        return tank == null ? 0 : tank.transferOut(resource, receive);
    }

    private static FluidTankGT drainableTank(FluidTankGT[] tanks, FluidStack resource) {
        for (var tank : tanks) if (!tank.drain(resource, FluidAction.SIMULATE).isEmpty()) return tank;
        return null;
    }

    @Override
    public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
        for (int i = 0; i < tanksOutput.length; i++) {
            FluidStack drained = tanksOutput[i].drain(maxDrain, action);
            if (!drained.isEmpty()) return drained;
        }
        return FluidStack.EMPTY;
    }

    /**
     * Attachment access drains outputs before inputs, as Original's tap and nozzle do.
     * Kept apart from {@link #drain}: pipes must never pull a recipe input through the capability.
     */
    public FluidStack toolDrain(FluidStack resource, FluidAction action) {
        var tank = toolDrainableTank(resource);
        return tank == null ? FluidStack.EMPTY : tank.drain(resource, action);
    }

    private FluidTankGT toolDrainableTank(FluidStack resource) {
        var tank = drainableTank(tanksOutput, resource);
        return tank == null ? drainableTank(tanksInput, resource) : tank;
    }

    public FluidStack toolDrain(int maxDrain, FluidAction action) {
        for (var tank : tanksOutput) {
            FluidStack drained = tank.drain(maxDrain, action);
            if (!drained.isEmpty()) return drained;
        }
        for (var tank : tanksInput) {
            FluidStack drained = tank.drain(maxDrain, action);
            if (!drained.isEmpty()) return drained;
        }
        return FluidStack.EMPTY;
    }

    /** Input-only view for cap nozzles and funnels; attachments bypass the facing capability. */
    public IFluidHandler toolFillHandler() {
        return toolFillView;
    }

    /** Drain-only view ordered output first, then input; the attachment filters gas and liquid. */
    public IFluidHandler toolDrainHandler() {
        return toolDrainView;
    }

    private FluidTankGT toolTank(int index) {
        if (index < 0) return null;
        if (index < tanksOutput.length) return tanksOutput[index];
        int input = index - tanksOutput.length;
        return input < tanksInput.length ? tanksInput[input] : null;
    }

    private final IFluidHandler toolFillView = new FluidTransferReceiver() {
        public int getTanks() { return tanksInput.length; }

        public @NotNull FluidStack getFluidInTank(int tank) {
            return tank >= 0 && tank < tanksInput.length ? tanksInput[tank].getFluid() : FluidStack.EMPTY;
        }

        public int getTankCapacity(int tank) {
            return tank >= 0 && tank < tanksInput.length ? tanksInput[tank].getCapacity() : 0;
        }

        public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
            return MachineInventory.this.isFluidValid(tank, stack);
        }

        public int fill(FluidStack resource, FluidAction action) {
            return MachineInventory.this.fill(resource, action);
        }
        public int receiveTransfer(FluidStack resource, IntFunction<FluidStack> supply) {
            return MachineInventory.this.receiveTransfer(resource, supply);
        }

        public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
        }
    };

    private final IFluidHandler toolDrainView = new FluidTransferSource() {
        public int getTanks() { return tanksOutput.length + tanksInput.length; }

        public @NotNull FluidStack getFluidInTank(int tank) {
            FluidTankGT found = toolTank(tank);
            return found == null ? FluidStack.EMPTY : found.getFluid();
        }

        public int getTankCapacity(int tank) {
            FluidTankGT found = toolTank(tank);
            return found == null ? 0 : found.getCapacity();
        }

        public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
            return false;
        }

        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }
        public int transferOut(FluidStack resource, ToIntFunction<FluidStack> receive) {
            var tank = toolDrainableTank(resource);
            return tank == null ? 0 : tank.transferOut(resource, receive);
        }

        public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
            return toolDrain(resource, action);
        }

        public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
            return toolDrain(maxDrain, action);
        }
    };

    /** One-slot input that only accepts vanilla potion items. */
    private static final class PotionInput extends MachineItemHandler {
        PotionInput(Runnable onChanged) { super(1, 1, onChanged); }

        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && stack.getItem() instanceof net.minecraft.world.item.PotionItem;
        }

        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? super.insertItem(slot, stack, simulate) : stack;
        }
    }
}
