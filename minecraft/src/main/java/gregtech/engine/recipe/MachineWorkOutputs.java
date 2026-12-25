package gregtech.engine.recipe;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;

/** Rolled exactly once at job start; unfinished output survives saves and backpressure. */
public final class MachineWorkOutputs {
    private final List<ItemStack> items = new ArrayList<>();
    private final List<FluidAmount> fluids = new ArrayList<>();

    public static MachineWorkOutputs roll(Recipe recipe, int parallel, java.util.function.IntUnaryOperator random) {
        return roll(recipe, parallel, random, false);
    }
    /** {@code exclusive} rolls the first item chance once and emits that one item, scaled by the batch. */
    public static MachineWorkOutputs roll(
            Recipe recipe, int parallel, java.util.function.IntUnaryOperator random, boolean exclusive) {
        var result = new MachineWorkOutputs();
        if (exclusive) {
            int declared = recipe.itemOutputs == null ? 0 : recipe.itemOutputs.length;
            gregtech.engine.addon.ExclusiveOutputRules.requirePair(
                    declared, gregtech.engine.addon.ExclusiveOutputMaps.nonEmptyItems(recipe.itemOutputs));
            int index = gregtech.engine.addon.ExclusiveOutputRules.choose(recipe.getOutputChance(0), random);
            var output = recipe.itemOutputs[index];
            long count = (long) output.getCount() * parallel;
            while (count > 0) {
                int take = (int) Math.min(count, output.getMaxStackSize());
                result.items.add(output.copyWithCount(take));
                count -= take;
            }
        } else
            for (int i = 0; i < recipe.itemOutputs.length; i++) {
                var output = recipe.itemOutputs[i];
                long count = recipe.rollOutputCount(i, parallel, random);
                while (count > 0) {
                    int take = (int) Math.min(count, output.getMaxStackSize());
                    result.items.add(output.copyWithCount(take));
                    count -= take;
                }
            }
        for (var output : recipe.fluidOutputs)
            if (output != null && !output.isEmpty()) {
                result.fluids.add(output.withAmount(Math.toIntExact(output.amount() * parallel)));
            }
        return result;
    }
    /**
     * Deliver the rolled outputs, keeping whatever does not fit pending.
     * <p>
     * Pass 0 merges into slots/tanks that already hold the same thing, pass 1 uses empty
     * slots/tanks. A slot holding a different item is never touched: the earlier implementation
     * merged into any occupied slot, which inflated that stack and destroyed the pending output.
     * </p>
     */
    public boolean flush(GTItemHandlerModifiable inventory, int firstOutput, FluidTankGT[] tanks) {
        for (var pending : items) {
            for (int pass = 0; pass < 2 && !pending.isEmpty(); pass++)
                for (int i = firstOutput; i < inventory.getSlots() && !pending.isEmpty(); i++) {
                    var present = inventory.getStackInSlot(i);
                    if (present.isEmpty() ? pass == 0 : !gregtech.engine.stack.StackCompat.sameItem(present, pending))
                        continue;
                    int space = Math.min(inventory.getSlotLimit(i), pending.getMaxStackSize()) - present.getCount();
                    int take = Math.min(Math.max(0, space), pending.getCount());
                    if (take == 0) continue;
                    var combined = present.isEmpty()
                            ? pending.copyWithCount(take)
                            : present.copyWithCount(present.getCount() + take);
                    inventory.setStackInSlot(i, combined);
                    pending.shrink(take);
                }
        }
        for (int f = 0; f < fluids.size(); f++) {
            FluidAmount pending = fluids.get(f);
            for (int pass = 0; pass < 2 && !pending.isEmpty(); pass++)
                for (var tank : tanks) {
                    if (pending.isEmpty()) break;
                    if (tank.isEmpty()
                            ? pass == 0
                            : !gregtech.engine.stack.StackCompat.sameFluid(tank.getFluidInTank(0), pending)) continue;
                    int moved = tank.fill(pending, GTFluidHandler.FluidAction.EXECUTE);
                    if (moved > 0) {
                        pending = pending.minus(moved);
                        fluids.set(f, pending);
                    }
                }
        }
        return items.stream().allMatch(ItemStack::isEmpty) && fluids.stream().allMatch(FluidAmount::isEmpty);
    }

    /** How many item stacks of rolled output are still waiting for space. */
    public int pendingItemStacks() {
        return (int) items.stream().filter(stack -> !stack.isEmpty()).count();
    }

    /** How many fluid outputs are still waiting for space. */
    public int pendingFluids() {
        return (int) fluids.stream().filter(fluid -> !fluid.isEmpty()).count();
    }

    /** Copies of already rolled outputs; inspection must never roll recipes or flush inventories. */
    public List<ItemStack> inspectionItems(int limit) {
        return items.stream()
                .filter(stack -> !stack.isEmpty())
                .limit(Math.max(0, limit))
                .map(ItemStack::copy)
                .toList();
    }

    public List<FluidAmount> inspectionFluids(int limit) {
        return fluids.stream()
                .filter(stack -> !stack.isEmpty())
                .limit(Math.max(0, limit))
                .toList();
    }

    public CompoundTag save(net.minecraft.core.HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        var itemList = new ListTag();
        var fluidList = new ListTag();
        for (var stack : items)
            if (!stack.isEmpty()) itemList.add(gregtech.engine.stack.NbtCompat.saveItem(stack, lookup));
        for (var stack : fluids)
            if (!stack.isEmpty()) fluidList.add(gregtech.engine.stack.NbtCompat.saveFluid(stack, lookup));
        tag.put("items", itemList);
        tag.put("fluids", fluidList);
        return tag;
    }

    public static MachineWorkOutputs load(CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
        var result = new MachineWorkOutputs();
        for (var data : tag.getList("items", 10))
            result.items.add(gregtech.engine.stack.NbtCompat.readItem((CompoundTag) data, lookup));
        for (var data : tag.getList("fluids", 10))
            result.fluids.add(gregtech.engine.stack.NbtCompat.readFluidAmount((CompoundTag) data, lookup));
        return result;
    }
}
