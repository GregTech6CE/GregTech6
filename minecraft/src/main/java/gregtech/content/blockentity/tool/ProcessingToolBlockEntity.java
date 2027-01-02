package gregtech.content.blockentity.tool;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.tool.ProcessingToolBlock;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.tool.OpenVesselRules;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidContainerInteraction;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.recipe.*;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.PlungerTarget;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** GT6 bowl/bath/juicer: manual 32 GU recipes, finite tanks and atomic processing. */
public final class ProcessingToolBlockEntity extends MachineBlockEntity implements BlockContents, PlungerTarget {
    @Override
    public boolean supportsCovers() {
        return false;
    }

    private final RecipeMap recipes;
    private final boolean juicer;
    private final boolean wooden;
    private final boolean bowl;
    private final GTItemStackHandler items;
    private final FluidTankGT[] inputs, outputs;

    public FluidTankGT[] inputTanksForInspection() {
        return inputs.clone();
    }

    public FluidTankGT[] outputTanksForInspection() {
        return outputs.clone();
    }

    private final GTItemHandler itemHandler;

    public ProcessingToolBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.PROCESSING_TOOL.get(), pos, state, StateFormat.FLAT);
        exposeFluids(this::fluidPort);
        exposeItems(this::itemPort);
        String id = ((ProcessingToolBlock) state.getBlock()).toolId();
        var profile = gregtech.content.tool.OpenVesselRules.profile(id);
        juicer = profile.juicer();
        wooden = profile.wooden();
        bowl = profile.bowl();
        recipes = MachineRecipeMaps.forOpenVessel(profile);
        items = new GTItemStackHandler(recipes.itemInputSlots + recipes.itemOutputSlots) {

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return slot >= 0 && slot < recipes.itemInputSlots && !stack.isEmpty() && isRecipeInput(stack);
            }

            @Override
            protected void onContentsChanged(int slot) {
                changed();
            }
        };
        inputs = tanks(recipes.fluidInputTanks, gregtech.content.tool.OpenVesselRules.inputCapacity(wooden));
        outputs = tanks(recipes.fluidOutputTanks, gregtech.content.tool.OpenVesselRules.outputCapacity(juicer, wooden));
        itemHandler = new GTItemHandler() {

            public int getSlots() {
                return items.getSlots();
            }

            public ItemStack getStackInSlot(int slot) {
                return items.getStackInSlot(slot);
            }

            public int getSlotLimit(int slot) {
                return items.getSlotLimit(slot);
            }

            public boolean isItemValid(int slot, ItemStack stack) {
                if (!items.isItemValid(slot, stack)) return false;
                // Keep one input slot per ingredient, even when that slot is full. Otherwise
                // a hopper fills every slot with the first ingredient and blocks mixed recipes.
                for (int i = 0; i < recipes.itemInputSlots; i++) {
                    if (stack.is(items.getStackInSlot(i).getItem())) return i == slot;
                }
                return isRecipeInput(stack);
            }

            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return isItemValid(slot, stack) ? items.insertItem(slot, stack, simulate) : stack;
            }

            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return slot < recipes.itemInputSlots ? ItemStack.EMPTY : items.extractItem(slot, amount, simulate);
            }
        };
    }

    private FluidTankGT[] tanks(int count, int capacity) {
        var tanks = new FluidTankGT[count];
        var material = wooden
                ? gregtech.content.material.generated.WoodMaterials.Wood
                : bowl || juicer
                        ? gregtech.content.material.Materials.Ceramic
                        : gregtech.content.material.Materials.StainlessSteel;
        for (int i = 0; i < count; i++)
            tanks[i] = new FluidTankGT(capacity)
                    .setMaxTemperature(material.getMeltingPoint() - (wooden ? 0 : 100))
                    .setOnChanged(this::changed);
        return tanks;
    }

    /** GT6's open-vessel fill gates; the wooden bath accepts only simple, non-hazardous liquids. */
    private boolean acceptsFluid(FluidAmount stack) {
        if (stack == null || stack.isEmpty()) return false;
        var fluid = stack.fluid();
        var entry = gregtech.content.registry.GTFluids.entryForFluid(fluid);
        long temperature = entry == null ? FluidCompat.temperature(fluid) : entry.temperature();
        int density = FluidCompat.density(fluid);
        long limit = inputs.length == 0 ? Long.MAX_VALUE : inputs[0].maxTemperature();
        return gregtech.content.tool.OpenVesselRules.accepts(
                wooden,
                bowl,
                temperature,
                limit,
                density,
                gregtech.engine.fluid.FluidHazards.isSimple(fluid),
                gregtech.engine.fluid.FluidHazards.isGas(fluid),
                gregtech.engine.fluid.FluidHazards.isAcid(fluid),
                gregtech.engine.fluid.FluidHazards.isMagic(fluid));
    }

    /** Original GT6: collect rainfall every 600 ticks, doubled during thunderstorms. */
    public static int rainfallAmount(float downfall, float temperature, boolean thunder) {
        return gregtech.content.tool.OpenVesselRules.rainfallAmount(downfall, temperature, thunder);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        if (gregtech.content.tool.OpenVesselRules.rainDue(level.getGameTime())) collectRain();
    }

    public void collectRain() {
        if (juicer || level == null || level.isClientSide || !level.isRainingAt(worldPosition.above())) return;
        var above = worldPosition.above();
        var cover = level.getBlockState(above);
        if (!cover.getFluidState().isEmpty()
                || cover.isFaceSturdy(level, above, Direction.DOWN)
                || cover.isFaceSturdy(level, above, Direction.UP)) return;
        var climate = level.getBiome(worldPosition).value().getModifiedClimateSettings();
        int amount = rainfallAmount(climate.downfall(), climate.temperature(), level.isThundering());
        if (amount == 0) return;
        var water = FluidAmount.of(net.minecraft.world.level.material.Fluids.WATER, amount);
        // Use the original input-tank preference without requiring an installed recipe for water.
        for (var tank : inputs)
            if (tank.getFluidInTank(0).sameFluid(water)) {
                tank.fill(water, GTFluidHandler.FluidAction.EXECUTE);
                return;
            }
        for (var tank : inputs)
            if (tank.isEmpty()) {
                tank.fill(water, GTFluidHandler.FluidAction.EXECUTE);
                return;
            }
    }

    public RecipeMap recipes() {
        return recipes;
    }

    /** Automatic insertion remains restricted to the device's recipe inputs. */
    public boolean isRecipeInput(ItemStack stack) {
        return recipes.containsInput(stack);
    }

    /** Manual storage aligns with automation: recipe inputs only, excluding fluid containers. */
    public boolean handlesHandInput(ItemStack stack) {
        return !juicer
                && !stack.isEmpty()
                && !FluidContainerInteraction.isFluidContainer(stack)
                && isRecipeInput(stack);
    }

    /** GT6 faucets pour into bathing pots and mixing bowls, never into a juicer. */
    public boolean acceptsFaucetPour() {
        return !juicer;
    }

    public GTItemHandlerModifiable inventory() {
        return items;
    }

    private List<ItemStack> inputItems() {
        var result = new ArrayList<ItemStack>();
        for (int i = 0; i < recipes.itemInputSlots; i++) result.add(items.getStackInSlot(i));
        return result;
    }

    private List<FluidAmount> inputFluids() {
        return Arrays.stream(inputs).map(t -> t.getFluidInTank(0)).toList();
    }

    /** Output capacity is checked at worst-case yields before inputs or RNG are touched. */
    public boolean process(Player player) {
        return process(player, ItemStack.EMPTY);
    }

    public boolean processMixer(Player player, ItemStack stack) {
        return player != null
                && player.mayBuild()
                && level.mayInteract(player, worldPosition)
                && bowl
                && stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric
                && electric.toolName().equals("Mixer")
                && electric.isPoweredUsable(stack)
                && process(player, stack);
    }

    private record Batch(Recipe recipe, RecipeInputs.Remaining remaining) {}

    @Nullable
    private Batch planBatch(List<ItemStack> items, List<FluidAmount> fluids) {
        Recipe recipe = recipes.findStaticRecipe(
                items, fluids, row -> OpenVesselRules.recipePower(row.energyPerTick) && canOutput(row));
        if (recipe == null) return null;
        var remaining = RecipeInputs.consume(recipe, items, fluids, 1);
        return remaining == null ? null : new Batch(recipe, remaining);
    }

    private boolean process(Player player, ItemStack powered) {
        if (juicer || level == null || level.isClientSide) return false;
        var batch = planBatch(inputItems(), inputFluids());
        if (batch == null) return false;
        var recipe = batch.recipe();
        var remaining = batch.remaining();
        for (int i = 0; i < remaining.items().size(); i++)
            items.setStackInSlot(i, remaining.items().get(i));
        for (int i = 0; i < inputs.length; i++)
            inputs[i].setFluid(remaining.fluids().get(i));
        for (int i = 0; i < recipe.itemOutputs.length; i++) {
            var out = recipe.itemOutputs[i];
            long count = recipe.rollOutputCount(i, 1, level.random::nextInt);
            if (count > 0) mergeOutput(i, out.copyWithCount((int) count));
        }
        for (int i = 0; i < recipe.fluidOutputs.length; i++)
            outputs[i].fill(recipe.fluidOutputs[i], GTFluidHandler.FluidAction.EXECUTE);
        if (powered.getItem() instanceof gregtech.content.item.ElectricToolItem electric) {
            long total = Math.max(1, Math.abs(recipe.energyPerTick) * (long) recipe.durationTicks);
            electric.consumeInteractionEnergy(powered, Math.max(1, (total + 3) / 4), player);
        } else if (player != null) {
            double divisor = OpenVesselRules.exhaustionDivisor(juicer, recipes == MachineRecipeMaps.Bath);
            player.causeFoodExhaustion((float) Math.min(
                    Float.MAX_VALUE, Math.abs((double) recipe.energyPerTick) * recipe.durationTicks / divisor));
        }
        changed();
        return true;
    }

    private boolean canOutput(Recipe recipe) {
        if (recipe.itemOutputs.length > recipes.itemOutputSlots || recipe.fluidOutputs.length > outputs.length)
            return false;
        if (recipe.needsEmptyOutput) {
            for (int i = recipes.itemInputSlots; i < items.getSlots(); i++)
                if (!items.getStackInSlot(i).isEmpty()) return false;
            for (var tank : outputs) if (!tank.isEmpty()) return false;
        }
        for (int i = 0; !juicer && i < recipe.itemOutputs.length; i++) {
            var out = recipe.itemOutputs[i];
            if (out == null || out.isEmpty()) continue;
            var present = items.getStackInSlot(recipes.itemInputSlots + i);
            if ((!present.isEmpty() && !StackCompat.sameItem(present, out))
                    || present.getCount() + out.getCount() > out.getMaxStackSize()) return false;
        }
        for (int i = 0; i < recipe.fluidOutputs.length; i++) {
            var out = recipe.fluidOutputs[i];
            if (out == null || out.isEmpty()) continue;
            // GT6 Juicer.canOutput checks existing liquid, not capacity minus the next batch.
            if (juicer && outputs[i].getFluidInTank(0).amount() >= Math.max(1000L, 1L + out.amount())) return false;
            if (outputs[i].fill(out, GTFluidHandler.FluidAction.SIMULATE) != out.amountInt()) return false;
        }
        return true;
    }

    private void mergeOutput(int index, ItemStack stack) {
        int slot = recipes.itemInputSlots + index;
        var out = items.getStackInSlot(slot).copy();
        if (out.isEmpty()) out = stack;
        else out.grow(stack.getCount());
        items.setStackInSlot(slot, out);
    }

    public net.minecraft.world.InteractionResult clientResult(Player player, InteractionHand hand, Direction side) {
        var held = player.getItemInHand(hand);
        if (FluidContainerInteraction.canInteract(player, hand)
                || held.isEmpty()
                || held.getItem() instanceof gregtech.content.item.ElectricToolItem
                || GTToolHelper.matchesTool(held, GTToolType.PLUNGER)
                || juicer
                || (side == Direction.UP && !player.isShiftKeyDown())
                || recipes.itemInputSlots > 0) {
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
        return net.minecraft.world.InteractionResult.PASS;
    }

    @Override
    public boolean handlesPlunger() {
        return inputs.length > 0 || outputs.length > 0;
    }

    @Override
    public InteractionResult usePlunger(Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) interact(player, hand, hit.getDirection());
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public void interact(Player player, InteractionHand hand, Direction side) {
        if (level == null || level.isClientSide || !player.mayBuild() || !level.mayInteract(player, worldPosition))
            return;
        var held = player.getItemInHand(hand);
        if (held.getItem() instanceof gregtech.content.item.ElectricToolItem electric
                && electric.toolName().equals("Mixer")) {
            if (side == Direction.UP) processMixer(player, held);
            return;
        }
        if (GTToolHelper.matchesTool(held, GTToolType.PLUNGER)) {
            if (!permitsWorldTransfer(true)) return;
            var drained = manualFluids.drain(1000, GTFluidHandler.FluidAction.EXECUTE);
            PlungerTarget.recover(level, player, hand, drained);
            return;
        }
        if (juicer) {
            if (!juiceHeld(player, hand)) FluidContainerInteraction.use(player, hand, manualFluids);
            return;
        }
        if (FluidContainerInteraction.isFluidContainer(held)) {
            FluidContainerInteraction.use(player, hand, manualFluids);
            return;
        }
        if (side == Direction.UP && !player.isShiftKeyDown() && process(player)) return;
        if (collectOutputs(player)) return;
        if (!held.isEmpty()) {
            ItemStack remaining = held.copy();
            for (int i = 0; i < recipes.itemInputSlots; i++) remaining = itemHandler.insertItem(i, remaining, false);
            if (!player.getAbilities().instabuild) player.setItemInHand(hand, remaining);
        } else {
            for (int i = 0; i < recipes.itemInputSlots; i++) {
                var stack = items.extractItem(i, Integer.MAX_VALUE, false);
                if (!stack.isEmpty()) {
                    give(player, stack);
                    return;
                }
            }
        }
    }

    /** GT6 has no item inventory here: recipes consume the held stack and give every solid output. */
    private boolean juiceHeld(Player player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        if (held.isEmpty()) return false;
        var batch = planBatch(List.of(held), List.of());
        if (batch == null) return false;
        var recipe = batch.recipe();
        if (!player.getAbilities().instabuild)
            player.setItemInHand(hand, batch.remaining().items().get(0));
        for (int i = 0; i < recipe.itemOutputs.length; i++) {
            long count = recipe.rollOutputCount(i, 1, level.random::nextInt);
            while (count > 0) {
                int amount = (int) Math.min(count, recipe.itemOutputs[i].getMaxStackSize());
                give(player, recipe.itemOutputs[i].copyWithCount(amount));
                count -= amount;
            }
        }
        for (int i = 0; i < recipe.fluidOutputs.length; i++)
            if (recipe.fluidOutputs[i] != null)
                outputs[i].fill(recipe.fluidOutputs[i], GTFluidHandler.FluidAction.EXECUTE);
        player.causeFoodExhaustion((float)
                Math.min(Float.MAX_VALUE, Math.abs((double) recipe.energyPerTick) * recipe.durationTicks / 10000));
        level.playSound(
                null,
                worldPosition,
                net.minecraft.sounds.SoundEvents.SLIME_SQUISH,
                net.minecraft.sounds.SoundSource.BLOCKS,
                .5F,
                1F);
        changed();
        return true;
    }

    private boolean collectOutputs(Player player) {
        for (int i = recipes.itemInputSlots; i < items.getSlots(); i++) {
            var stack = items.extractItem(i, Integer.MAX_VALUE, false);
            if (!stack.isEmpty()) {
                give(player, stack);
                return true;
            }
        }
        return false;
    }

    private static void give(Player player, ItemStack stack) {
        if (!player.addItem(stack)) player.drop(stack, false);
    }

    private List<FluidTankGT> allTanks() {
        var result = new ArrayList<FluidTankGT>(Arrays.asList(outputs));
        result.addAll(Arrays.asList(inputs));
        return result;
    }

    private final GTFluidHandler fluids = fluidAccess(false);
    private final GTFluidHandler manualFluids = fluidAccess(true);

    /** Pipes take products only; held containers may also recover unprocessed ingredients. */
    private GTFluidHandler fluidAccess(boolean manual) {
        return new GTFluidHandler() {

            public int getTanks() {
                return inputs.length + outputs.length;
            }

            public FluidAmount getFluidInTank(int tank) {
                return allTanks().get(tank).getFluidInTank(0);
            }

            public int getTankCapacity(int tank) {
                return allTanks().get(tank).getTankCapacity(0);
            }

            public boolean isFluidValid(int tank, FluidAmount stack) {
                return tank >= outputs.length && acceptsFluid(stack);
            }

            public int fill(FluidAmount stack, FluidAction action) {
                if (!acceptsFluid(stack)) return 0;
                for (var tank : inputs) if (tank.getFluidInTank(0).sameFluid(stack)) return tank.fill(stack, action);
                for (var tank : inputs) if (tank.isEmpty()) return tank.fill(stack, action);
                return 0;
            }

            public FluidAmount drain(FluidAmount stack, FluidAction action) {
                for (var tank : outputs) if (tank.getFluidInTank(0).sameFluid(stack)) return tank.drain(stack, action);
                if (manual)
                    for (var tank : inputs)
                        if (tank.getFluidInTank(0).sameFluid(stack)) return tank.drain(stack, action);
                return FluidAmount.EMPTY;
            }

            public FluidAmount drain(int amount, FluidAction action) {
                // GT6 rotates the first output once per second so one fluid cannot starve the others.
                for (int i = 0; i < outputs.length; i++) {
                    int index = manual || level == null ? i : (int) ((level.getGameTime() / 20 + i) % outputs.length);
                    if (!outputs[index].isEmpty()) return outputs[index].drain(amount, action);
                }
                if (manual) for (var tank : inputs) if (!tank.isEmpty()) return tank.drain(amount, action);
                return FluidAmount.EMPTY;
            }
        };
    }

    public FluidAmount displayFluid() {
        for (var tank : allTanks()) if (!tank.isEmpty()) return tank.getFluidInTank(0);
        return FluidAmount.EMPTY;
    }

    public ItemStack displayItem() {
        for (int i = items.getSlots() - 1; i >= 0; i--)
            if (!items.getStackInSlot(i).isEmpty())
                return items.getStackInSlot(i).copy();
        return ItemStack.EMPTY;
    }

    public GTFluidHandler fluidHandler() {
        return fluids;
    }

    private @Nullable GTItemHandler itemPort(@Nullable Direction side) {
        return juicer ? null : itemHandler;
    }

    private @Nullable GTFluidHandler fluidPort(@Nullable Direction side) {
        return fluids;
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide)
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    public void dropContents() {
        BlockContents.drop(this, items);
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.put("gt.items", gregtech.bridge.stack.HandlerNbt.save(items, lookup));
        var list = new ListTag();
        for (var tank : allTanks()) {
            var data = new CompoundTag();
            gregtech.bridge.stack.NbtCompat.writeTank(tank, data, lookup);
            list.add(data);
        }
        tag.put("gt.tanks", list);
    }
    /** Preserve legacy overflow for draining, but never restore the obsolete million-litre capacity. */
    private CompoundTag restoredTank(CompoundTag saved, int index) {
        if (!juicer || index >= outputs.length) return saved;
        CompoundTag migrated = saved.copy();
        migrated.putLong("Capacity", gregtech.content.tool.OpenVesselRules.outputCapacity(true, wooden));
        return migrated;
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (tag.contains("gt.items")) gregtech.bridge.stack.HandlerNbt.load(items, tag.getCompound("gt.items"), lookup);
        var list = tag.getList("gt.tanks", 10);
        var tanks = allTanks();
        for (int i = 0; i < tanks.size() && i < list.size(); i++)
            gregtech.bridge.stack.NbtCompat.readTank(tanks.get(i), restoredTank(list.getCompound(i), i), lookup);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeWithoutMetadata(tag, lookup);
    }
}
