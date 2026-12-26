package gregtech.engine.machine;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** Items, input tanks and output tanks of a basic machine, including the block-facing fluid contract. */
public final class MachineInventory implements GTFluidHandler {
    private final RecipeMap recipeMap;
    private final MachineItemHandler items;
    private final MachineItemHandler potionInput;
    private final FluidTankGT[] tanksInput;
    private final FluidTankGT[] tanksOutput;
    private final int inputCount;
    private final int potionCount;

    public MachineInventory(RecipeMap recipeMap, int parallelLimit, Runnable onChanged) {
        this.recipeMap = recipeMap;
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
            tanksInput[i] = new FluidTankGT(MachineFluidRules.INPUT_BASE_CAPACITY)
                    .setAdjustableCapacity(
                            recipeMap::minTankSize, MachineFluidRules.inputCapacityMultiplier(parallelLimit))
                    .setOnChanged(onChanged);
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

    public MachineItemHandler items() {
        return items;
    }

    public MachineItemHandler potionInput() {
        return potionInput;
    }

    public FluidTankGT[] tanksInput() {
        return tanksInput;
    }

    public FluidTankGT[] tanksOutput() {
        return tanksOutput;
    }

    public int inputCount() {
        return inputCount;
    }

    public int potionCount() {
        return potionCount;
    }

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

    /** Applies a consumption plan produced from {@link #matchingInputItems()}. */
    public void applyRemainingItems(List<ItemStack> remaining) {
        for (int i = 0; i < inputCount; i++) items.setStackInSlot(i, remaining.get(i));
        if (potionInput != null) potionInput.setStackInSlot(0, remaining.get(inputCount));
    }

    /**
     * Recipe matching counts at most Integer.MAX_VALUE mB per tank. Apply only its delta to
     * the real long store, including when the recipe sources its inputs from the output tanks.
     */
    public void consumeFluids(List<FluidAmount> before, List<FluidAmount> remaining, boolean fromOutputs) {
        var tanks = fromOutputs ? tanksOutput : tanksInput;
        for (int i = 0; i < tanks.length; i++) {
            int consumed = before.get(i).amountInt() - remaining.get(i).amountInt();
            if (consumed > 0) tanks[i].remove(consumed);
        }
    }

    public boolean hasItemInputSpace() {
        if (potionInput != null && potionInput.getStackInSlot(0).isEmpty()) return true;
        for (int i = 0; i < items.inputCount(); i++) {
            var stack = items.getStackInSlot(i);
            if (stack.isEmpty() || stack.getCount() < Math.min(stack.getMaxStackSize(), items.getSlotLimit(i)))
                return true;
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

    public List<FluidAmount> inputFluids() {
        var result = new ArrayList<FluidAmount>(tanksInput.length);
        for (var tank : tanksInput) result.add(tank.getFluidInTank(0));
        return result;
    }

    public List<FluidAmount> outputTankFluids() {
        var result = new ArrayList<FluidAmount>(tanksOutput.length);
        for (var tank : tanksOutput) result.add(tank.getFluidInTank(0));
        return result;
    }

    public static Iterable<FluidAmount> contents(FluidTankGT[] tanks) {
        if (tanks == null) return Collections.emptyList();
        FluidAmount[] list = new FluidAmount[tanks.length];
        for (int i = 0; i < tanks.length; i++) list[i] = tanks[i].getFluid();
        return Arrays.asList(list);
    }

    @Override
    public int getTanks() {
        return tanksInput.length + tanksOutput.length;
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        if (tank < tanksInput.length) return tanksInput[tank].getFluid();
        int outIdx = tank - tanksInput.length;
        return outIdx < tanksOutput.length ? tanksOutput[outIdx].getFluid() : FluidAmount.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        if (tank < tanksInput.length) return tanksInput[tank].getCapacity();
        int outIdx = tank - tanksInput.length;
        return outIdx < tanksOutput.length ? tanksOutput[outIdx].getCapacity() : 0;
    }

    @Override
    public long getTankCapacityLong(int tank) {
        if (tank < tanksInput.length) return tanksInput[tank].capacity();
        int outIdx = tank - tanksInput.length;
        return outIdx < tanksOutput.length ? tanksOutput[outIdx].capacity() : 0L;
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        if (tank < 0 || tank >= tanksInput.length) return false;
        if (tanksInput[tank].contains(stack)) return true;
        return tanksInput[tank].isEmpty() && recipeAcceptsFluid(stack);
    }

    /**
     * GT6 {@code MultiTileEntityBasicMachine.getFluidTankFillable2}: a tank already holding the
     * fluid keeps receiving it, a new fluid needs an unclaimed recipe input and an empty tank.
     * Returning the full tank as-is keeps a surplus input from spilling into the other slots.
     */
    private FluidTankGT inputTankFor(FluidAmount resource) {
        if (resource == null || resource.isEmpty()) return null;
        for (var tank : tanksInput) if (tank.contains(resource)) return tank;
        if (!recipeAcceptsFluid(resource)) return null;
        for (var tank : tanksInput) if (tank.isEmpty()) return tank;
        return null;
    }

    private boolean recipeAcceptsFluid(FluidAmount resource) {
        return recipeMap != null && recipeMap.containsInput(resource);
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        FluidTankGT target = inputTankFor(resource);
        return target == null ? 0 : target.fill(resource, action);
    }

    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        for (int i = 0; i < tanksOutput.length; i++) {
            FluidAmount drained = tanksOutput[i].drain(resource, action);
            if (!drained.isEmpty()) return drained;
        }
        return FluidAmount.EMPTY;
    }

    @Override
    public FluidAmount drain(int maxDrain, FluidAction action) {
        for (int i = 0; i < tanksOutput.length; i++) {
            FluidAmount drained = tanksOutput[i].drain(maxDrain, action);
            if (!drained.isEmpty()) return drained;
        }
        return FluidAmount.EMPTY;
    }

    /**
     * Attachment access drains outputs before inputs, as Original's tap and nozzle do.
     * Kept apart from {@link #drain}: pipes must never pull a recipe input through the capability.
     */
    public FluidAmount toolDrain(FluidAmount resource, FluidAction action) {
        for (var tank : tanksOutput) {
            FluidAmount drained = tank.drain(resource, action);
            if (!drained.isEmpty()) return drained;
        }
        for (var tank : tanksInput) {
            FluidAmount drained = tank.drain(resource, action);
            if (!drained.isEmpty()) return drained;
        }
        return FluidAmount.EMPTY;
    }

    public FluidAmount toolDrain(int maxDrain, FluidAction action) {
        for (var tank : tanksOutput) {
            FluidAmount drained = tank.drain(maxDrain, action);
            if (!drained.isEmpty()) return drained;
        }
        for (var tank : tanksInput) {
            FluidAmount drained = tank.drain(maxDrain, action);
            if (!drained.isEmpty()) return drained;
        }
        return FluidAmount.EMPTY;
    }

    /** Input-only view for cap nozzles and funnels; attachments bypass the facing capability. */
    public GTFluidHandler toolFillHandler() {
        return toolFillView;
    }

    /** Drain-only view ordered output first, then input; the attachment filters gas and liquid. */
    public GTFluidHandler toolDrainHandler() {
        return toolDrainView;
    }

    private FluidTankGT toolTank(int index) {
        if (index < 0) return null;
        if (index < tanksOutput.length) return tanksOutput[index];
        int input = index - tanksOutput.length;
        return input < tanksInput.length ? tanksInput[input] : null;
    }

    private final GTFluidHandler toolFillView = new GTFluidHandler() {
        @Override
        public int getTanks() {
            return tanksInput.length;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return tank >= 0 && tank < tanksInput.length ? tanksInput[tank].getFluid() : FluidAmount.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank >= 0 && tank < tanksInput.length ? tanksInput[tank].getCapacity() : 0;
        }

        @Override
        public long getTankCapacityLong(int tank) {
            return tank >= 0 && tank < tanksInput.length ? tanksInput[tank].capacity() : 0L;
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return MachineInventory.this.isFluidValid(tank, stack);
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            return MachineInventory.this.fill(resource, action);
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return FluidAmount.EMPTY;
        }
    };

    private final GTFluidHandler toolDrainView = new GTFluidHandler() {
        @Override
        public int getTanks() {
            return tanksOutput.length + tanksInput.length;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            FluidTankGT found = toolTank(tank);
            return found == null ? FluidAmount.EMPTY : found.getFluid();
        }

        @Override
        public int getTankCapacity(int tank) {
            FluidTankGT found = toolTank(tank);
            return found == null ? 0 : found.getCapacity();
        }

        @Override
        public long getTankCapacityLong(int tank) {
            FluidTankGT found = toolTank(tank);
            return found == null ? 0L : found.capacity();
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return false;
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return toolDrain(resource, action);
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return toolDrain(maxDrain, action);
        }
    };

    /** One-slot input that only accepts vanilla potion items. */
    private static final class PotionInput extends MachineItemHandler {
        PotionInput(Runnable onChanged) {
            super(1, 1, onChanged);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && stack.getItem() instanceof net.minecraft.world.item.PotionItem;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? super.insertItem(slot, stack, simulate) : stack;
        }
    }
}
