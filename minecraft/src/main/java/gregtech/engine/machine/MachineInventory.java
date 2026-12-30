package gregtech.engine.machine;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;

/** Recipe-machine storage composition, matching order and published flat save keys. */
public final class MachineInventory implements GTFluidHandler.Delegating {
    private static final String NBT_INVENTORY = "gt.inventory";
    private static final String NBT_POTION_INPUT = "gt.potion_input";
    private static final String NBT_TANKS_IN = "gt.tanks_input";
    private static final String NBT_TANKS_OUT = "gt.tanks_output";

    private final MachineItemStore slots;
    private final MachineTanks tanks;

    public MachineInventory(RecipeMap recipeMap, int parallelLimit, Runnable onChanged) {
        this(
                createItems(recipeMap, onChanged),
                new MachineTanks(
                        recipeMap.fluidInputTanks,
                        recipeMap.fluidOutputTanks,
                        MachineFluidRules.INPUT_BASE_CAPACITY,
                        Long.MAX_VALUE,
                        recipeMap::containsInput,
                        onChanged));
        // GT6 scales inputs by the largest recipe × parallel × 2. Output backpressure is not a tank cap.
        for (var tank : tanks.inputs())
            tank.setAdjustableCapacity(
                    recipeMap::minTankSize, MachineFluidRules.inputCapacityMultiplier(parallelLimit));
    }

    /** Client menu mirrors must enforce the same manual placement rules as the server. */
    public static MachineItemStore createItems(RecipeMap recipeMap, Runnable onChanged) {
        return new MachineItemStore(
                recipeMap.itemInputSlots,
                recipeMap.itemOutputSlots,
                recipeMap.potionInputSlots > 0
                        ? new MachineItemStore.DedicatedInputs(
                                NBT_POTION_INPUT,
                                recipeMap.potionInputSlots,
                                stack -> stack.getItem() instanceof PotionItem,
                                true)
                        : null,
                onChanged);
    }

    public MachineInventory(MachineItemStore slots, MachineTanks tanks) {
        this.slots = slots;
        this.tanks = tanks;
    }

    public MachineItemStore items() {
        return slots;
    }

    public MachineTanks tanks() {
        return tanks;
    }

    public void save(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        slots.save(tag, NBT_INVENTORY, lookup);
        tanks.save(tag, NBT_TANKS_IN, NBT_TANKS_OUT, lookup);
    }

    public void load(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        slots.load(tag, NBT_INVENTORY, lookup);
        tanks.load(tag, NBT_TANKS_IN, NBT_TANKS_OUT, lookup);
    }

    public void restoreConfiguredTankCapacities() {
        tanks.restoreConfiguredCapacities();
    }

    public GTItemHandler itemView() {
        return slots.view();
    }

    public FluidTankGT[] tanksInput() {
        return tanks.inputs();
    }

    public FluidTankGT[] tanksOutput() {
        return tanks.outputs();
    }

    public int inputCount() {
        return items().inputCount();
    }

    /** Includes dedicated input slots in recipe matching order. */
    public List<ItemStack> matchingInputItems() {
        return itemStacks(inputCount());
    }

    /** Matching inputs followed by the output slots, used for the recipe lookup's empty-output test. */
    public List<ItemStack> matchingSlots() {
        return itemStacks(slots.getSlots());
    }

    private List<ItemStack> itemStacks(int count) {
        var result = new ArrayList<ItemStack>(count);
        for (int i = 0; i < count; i++) result.add(slots.getStackInSlot(i));
        return result;
    }

    /** Applies a consumption plan produced from {@link #matchingInputItems()}. */
    public void applyRemainingItems(List<ItemStack> remaining) {
        for (int i = 0; i < inputCount(); i++) items().setStackInSlot(i, remaining.get(i));
    }

    /**
     * Recipe matching counts at most Integer.MAX_VALUE mB per tank. Apply only its delta to
     * the real long store, including when the recipe sources its inputs from the output tanks.
     */
    public void consumeFluids(List<FluidAmount> before, List<FluidAmount> remaining, boolean fromOutputs) {
        var source = fromOutputs ? tanksOutput() : tanksInput();
        for (int i = 0; i < source.length; i++) {
            int consumed = before.get(i).amountInt() - remaining.get(i).amountInt();
            if (consumed > 0) source[i].remove(consumed);
        }
    }

    public boolean hasItemInputSpace() {
        return slots.hasInputSpace();
    }

    public boolean hasItemOutput() {
        return slots.hasOutput();
    }

    public boolean hasFluidInputSpace() {
        return tanks.hasInputSpace();
    }

    public boolean hasFluidOutput() {
        return tanks.hasOutput();
    }

    public List<FluidAmount> inputFluids() {
        return tankFluids(tanksInput());
    }

    public List<FluidAmount> outputTankFluids() {
        return tankFluids(tanksOutput());
    }

    private static List<FluidAmount> tankFluids(FluidTankGT[] tanks) {
        var result = new ArrayList<FluidAmount>(tanks.length);
        for (var tank : tanks) result.add(tank.getFluid());
        return result;
    }

    public static Iterable<FluidAmount> contents(FluidTankGT[] tanks) {
        return tanks == null ? List.of() : tankFluids(tanks);
    }

    @Override
    public GTFluidHandler delegate() {
        return tanks.port();
    }

    public FluidAmount toolDrain(FluidAmount resource, FluidAction action) {
        return toolDrainHandler().drain(resource, action);
    }

    public FluidAmount toolDrain(int maxDrain, FluidAction action) {
        return toolDrainHandler().drain(maxDrain, action);
    }

    public GTFluidHandler toolFillHandler() {
        return tanks.toolFillHandler();
    }

    public GTFluidHandler toolDrainHandler() {
        return tanks.toolDrainHandler();
    }
}
