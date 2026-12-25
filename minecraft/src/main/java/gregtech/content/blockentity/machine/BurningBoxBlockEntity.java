package gregtech.content.blockentity.machine;

import static gregtech.content.data.FuelRecipeMaps.*;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.*;
import gregtech.bridge.inventory.ItemHandlerCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.machine.BurningBoxBlock;
import gregtech.content.data.GregTechTags;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidContainerInteraction;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.*;
import gregtech.engine.recipe.FluidFuelChargeMath;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeInputs;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Generic GT6 Burning Box (generator) for liquid, gas, and fluidized-bed fuel types.
 *
 * <p>Liquid  — fluid fuel, FM.Burn RecipeMap, exhaust voided.
 * Gas     — fluid fuel (gas-only), FM.Gas RecipeMap, exhaust voided, redstone control.
 * Fluidized Bed — slot fuel (dust) + fluid calcite, FM.FluidBed RecipeMap, ash output.
 * All emit HU upward. Dense versions multiply output rate by 4x.</p>
 */
public class BurningBoxBlockEntity extends GTFacingMachineBlockEntity
        implements gregtech.content.item.behavior.ManualToolBehaviorAccess.Ignitable,
                gregtech.engine.tool.PoweredToolTarget {

    protected final BurningBoxFuelType fuelType;
    protected final MachineSpec spec;
    protected final RecipeMap recipeMap;
    protected long energy;
    protected boolean burning;
    protected int cooldown;
    protected GTItemStackHandler inventory;
    protected FluidTankGT fuelTank;

    @Nullable
    protected ItemStack pendingAsh;

    public long remainingFuelEnergy() {
        return energy;
    }

    public FluidTankGT fuelTankForInspection() {
        return fuelTank;
    }

    public ItemStack fuelForInspection() {
        return inventory.getSlots() > 0 ? inventory.getStackInSlot(0).copy() : ItemStack.EMPTY;
    }

    public ItemStack ashForInspection() {
        return inventory.getSlots() > 1 ? inventory.getStackInSlot(1).copy() : ItemStack.EMPTY;
    }

    public ItemStack pendingAshForInspection() {
        return pendingAsh == null ? ItemStack.EMPTY : pendingAsh.copy();
    }

    private final GTItemHandler automation = new GTItemHandler() {
        public int getSlots() {
            return inventory == null ? 0 : inventory.getSlots();
        }

        public ItemStack getStackInSlot(int slot) {
            return inventory.getStackInSlot(slot);
        }

        public int getSlotLimit(int slot) {
            return inventory.getSlotLimit(slot);
        }

        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && recipeMap != null && recipeMap.containsInput(stack);
        }

        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? inventory.insertItem(slot, stack, simulate) : stack;
        }

        public ItemStack extractItem(int slot, int count, boolean simulate) {
            return slot == 1 ? inventory.extractItem(slot, count, simulate) : ItemStack.EMPTY;
        }
    };

    public BurningBoxBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.BURNING_BOX.get(), pos, state, specFrom(state));
        this.spec = specFrom(state);
        BurningBoxBlock block = (BurningBoxBlock) state.getBlock();
        this.fuelType = block.fuelType();
        this.recipeMap = switch (fuelType) {
            case LIQUID -> Burn;
            case GAS -> Gas;
            case FLUIDIZED_BED -> FluidBed;
            case SOLID -> null;
        };
        initInventoryAndTank();
    }

    private static MachineSpec specFrom(BlockState state) {
        if (state.getBlock() instanceof BurningBoxBlock box) {
            return box.spec();
        }
        throw new IllegalStateException("BurningBoxBlockEntity on wrong block: " + state.getBlock());
    }

    private void initInventoryAndTank() {
        switch (fuelType) {
            case FLUIDIZED_BED -> {
                inventory = new GTItemStackHandler(2) {
                    @Override
                    protected void onContentsChanged(int slot) {
                        setChanged();
                    }
                };
                inventory.setStackInSlot(0, ItemStack.EMPTY); // fuel dust
                inventory.setStackInSlot(1, ItemStack.EMPTY); // ash
            }
            case LIQUID, GAS -> inventory = new GTItemStackHandler(0);
            case SOLID -> inventory = new GTItemStackHandler(0);
        }
        if (fuelType == BurningBoxFuelType.LIQUID
                || fuelType == BurningBoxFuelType.GAS
                || fuelType == BurningBoxFuelType.FLUIDIZED_BED) {
            fuelTank = new FluidTankGT(
                    fuelType == BurningBoxFuelType.FLUIDIZED_BED
                            ? Math.max(spec.outputRate(), recipeMap.maxFluidInputSize)
                            : spec.outputRate() * 10);
        }
    }

    // ── Tick ─────────────────────────────────────────────────────────────────

    public static void serverTick(Level level, BlockPos pos, BlockState state, BurningBoxBlockEntity be) {
        if (be.spec == null || level.isClientSide) return;
        be.tickServer();
    }

    private void tickServer() {
        long rate = spec.outputRate();
        if (burning) {
            if (energy >= rate) {
                EnergyTransfer.emitEnergyToSide(GregTechTags.Energy.HU, Direction.UP, 1, Math.min(rate, energy), this);
                energy -= rate;
            }
            flushPendingAsh();
            if (energy < rate * 2) {
                if (fuelType == BurningBoxFuelType.FLUIDIZED_BED) {
                    // GT6 burns at most one solid charge per tick.
                    if (tryConsumeFuel()) cooldown = 100;
                } else {
                    // Liquid/gas charges can be smaller than one output packet.
                    // Each success consumes fluid and credits positive heat before retrying.
                    while (energy < rate * 2 && tryConsumeFuel()) cooldown = 100;
                }
            }
            if (energy < rate) {
                burning = false;
            }
        } else if (level != null && level.random.nextInt(200) == 0 && isFrontIgnited()) {
            burning = true;
            cooldown = 100;
        }
        if (energy < 0) energy = 0;
        if (cooldown > 0) cooldown--;
        setMachineLit(burning);
        setChanged();
    }

    private boolean isFrontIgnited() {
        if (level == null) return false;
        BlockPos front = worldPosition.relative(getFrontFacing());
        return level.getBlockState(front).is(net.minecraft.tags.BlockTags.FIRE);
    }

    // ── Fuel consumption ─────────────────────────────────────────────────────

    private boolean tryConsumeFuel() {
        if (!isFrontAir()) return false;
        return switch (fuelType) {
            case LIQUID, GAS -> tryConsumeFluidFuel();
            case FLUIDIZED_BED -> tryConsumeFluidBedFuel();
            case SOLID -> false;
        };
    }

    private boolean tryConsumeFluidFuel() {
        if (fuelTank == null || fuelTank.isEmpty()) return false;
        FluidAmount tankFluid = fuelTank.getFluid();
        if (tankFluid.isEmpty()) return false;
        List<FluidAmount> fluids = List.of(tankFluid);
        Recipe recipe = recipeMap.findRecipe(Collections.emptyList(), fluids, false, 0, 0);
        if (recipe == null) return false;
        long heat = FluidFuelChargeMath.energy(recipe.energyPerTick, recipe.durationTicks, spec.efficiency());
        if (heat <= 0 || energy > Long.MAX_VALUE - heat) return false;
        var remaining = RecipeInputs.consume(recipe, Collections.emptyList(), fluids, 1);
        // A kept-only or malformed extension row must not generate free heat or loop forever.
        if (remaining == null || remaining.fluids().get(0).amount() >= tankFluid.amount()) return false;
        // The recipe sees an int-sized view; debit the real long tank without replacing it.
        if (!fuelTank.drainAll(tankFluid.amount() - remaining.fluids().get(0).amount())) return false;
        energy += heat;
        return true;
    }

    private boolean tryConsumeFluidBedFuel() {
        flushPendingAsh();
        if (pendingAsh != null && !pendingAsh.isEmpty()) return false;
        ItemStack fuel = inventory.getStackInSlot(0);
        if (fuel.isEmpty() || fuelTank == null || fuelTank.isEmpty()) return false;
        FluidAmount tankFluid = fuelTank.getFluid();
        if (tankFluid.isEmpty()) return false;
        List<ItemStack> items = List.of(fuel);
        List<FluidAmount> fluids = List.of(tankFluid);
        Recipe recipe = recipeMap.findRecipe(items, fluids, false, 1, 1);
        if (recipe == null) return false;
        if (recipe.itemOutputs.length > 0 && !canStoreAsh(recipe.itemOutputs[0])) return false;
        long heat = FluidFuelChargeMath.energy(recipe.energyPerTick, recipe.durationTicks, spec.efficiency());
        if (heat <= 0 || energy > Long.MAX_VALUE - heat) return false;
        var remaining = RecipeInputs.consume(recipe, items, fluids, 1);
        if (remaining == null
                || remaining.items().get(0).getCount() >= fuel.getCount()
                        && remaining.fluids().get(0).amount() >= tankFluid.amount()) return false;
        if (!fuelTank.drainAll(tankFluid.amount() - remaining.fluids().get(0).amount())) return false;
        inventory.setStackInSlot(0, remaining.items().get(0));
        energy += heat;
        // Queue ash from first output
        ItemStack[] outputs = recipe.itemOutputs;
        if (outputs.length > 0 && outputs[0] != null && !outputs[0].isEmpty()) queueAsh(outputs[0].copy());
        flushPendingAsh();
        return true;
    }

    // ── Ash (Fluidized Bed) ──────────────────────────────────────────────────

    private boolean canStoreAsh() {
        if (inventory == null || inventory.getSlots() < 2) return true;
        return true;
    }

    private boolean canStoreAsh(@Nullable ItemStack stack) {
        if (inventory == null || inventory.getSlots() < 2) return true;
        if (stack == null || stack.isEmpty()) return true;
        ItemStack ashSlot = inventory.getStackInSlot(1);
        if (ashSlot.isEmpty()) return true;
        return StackCompat.sameItem(ashSlot, stack)
                && ashSlot.getCount() + stack.getCount() <= ashSlot.getMaxStackSize();
    }

    private void queueAsh(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (pendingAsh == null) pendingAsh = stack.copy();
        else if (StackCompat.sameItem(pendingAsh, stack)) pendingAsh.grow(stack.getCount());
        else flushPendingAsh();
    }

    private void flushPendingAsh() {
        if (pendingAsh == null || pendingAsh.isEmpty() || inventory == null || inventory.getSlots() < 2) {
            pendingAsh = null;
            return;
        }
        ItemStack leftover = inventory.insertItem(1, pendingAsh.copy(), false);
        pendingAsh = leftover.isEmpty() ? null : leftover;
    }

    public void dropContents() {
        if (level == null || level.isClientSide) return;
        if (inventory != null) {
            for (int slot = 0; slot < inventory.getSlots(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (!stack.isEmpty()) {
                    gregtech.util.GTItemDrops.dropItemStack(
                            level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
                    inventory.setStackInSlot(slot, ItemStack.EMPTY);
                }
            }
        }
        if (pendingAsh != null && !pendingAsh.isEmpty()) {
            gregtech.util.GTItemDrops.dropItemStack(
                    level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), pendingAsh);
            pendingAsh = null;
        }
    }

    // ── Player interaction ───────────────────────────────────────────────────

    public InteractionResult handleUse(Player player, InteractionHand hand, BlockHitResult hit) {
        if (level == null) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide) {
            if (held.is(Items.FLINT_AND_STEEL)) return InteractionResult.SUCCESS;
            if (held.isEmpty() && hit.getDirection() == getFrontFacing()) return InteractionResult.SUCCESS;
            if (fuelTank != null && FluidContainerInteraction.canInteract(player, hand))
                return InteractionResult.SUCCESS;
            if (inventory != null
                    && inventory.getSlots() > 0
                    && hit.getDirection() == getFrontFacing()
                    && fuelType == BurningBoxFuelType.FLUIDIZED_BED
                    && recipeMap != null
                    && recipeMap.containsInput(held)) {
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }

        // Flint and steel: ignite
        if (held.is(Items.FLINT_AND_STEEL)) {
            if (usePoweredIgniter(hit.getDirection(), Long.MAX_VALUE, 0)) {
                cooldown = 100;
                if (!player.isCreative()) gregtech.bridge.tool.ToolDamage.hurtAndBreak(held, 1, player, hand);
                return InteractionResult.CONSUME;
            }
            return InteractionResult.SUCCESS;
        }

        // Empty hand: extract items from front
        if (held.isEmpty() && hit.getDirection() == getFrontFacing()) {
            if (inventory != null && inventory.getSlots() > 1) {
                ItemStack ash = inventory.getStackInSlot(1);
                if (!ash.isEmpty()) {
                    ItemHandlerCompat.giveItemToPlayer(player, inventory.extractItem(1, ash.getCount(), false));
                    return InteractionResult.CONSUME;
                }
                if (!burning && inventory.getSlots() > 0) {
                    ItemStack fuel = inventory.getStackInSlot(0);
                    if (!fuel.isEmpty()) {
                        ItemHandlerCompat.giveItemToPlayer(player, inventory.extractItem(0, fuel.getCount(), false));
                        return InteractionResult.CONSUME;
                    }
                }
            }
            return InteractionResult.PASS;
        }

        // Fluid container: fill/drain from tank
        if (fuelTank != null && FluidContainerInteraction.canInteract(player, hand)) {
            if (FluidContainerInteraction.use(player, hand, fuelTank)) setChanged();
            return InteractionResult.CONSUME;
        }

        // Insert item fuel for FluidizedBed
        if (inventory != null && inventory.getSlots() > 0 && hit.getDirection() == getFrontFacing()) {
            if (fuelType == BurningBoxFuelType.FLUIDIZED_BED && recipeMap != null && recipeMap.containsInput(held)) {
                return insertFuelItem(player, held);
            }
        }

        return InteractionResult.PASS;
    }

    private InteractionResult insertFuelItem(Player player, ItemStack held) {
        ItemStack fuelSlot = inventory.getStackInSlot(0);
        if (fuelSlot.isEmpty()) {
            ItemStack inserted = inventory.insertItem(0, held.copy(), false);
            if (inserted.getCount() < held.getCount()) {
                if (!player.isCreative()) held.setCount(inserted.getCount());
                setChanged();
                return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        }
        if (StackCompat.sameItem(fuelSlot, held)) {
            int space = fuelSlot.getMaxStackSize() - fuelSlot.getCount();
            if (space > 0) {
                int moved = Math.min(space, held.getCount());
                fuelSlot.grow(moved);
                if (!player.isCreative()) held.shrink(moved);
                setChanged();
                return InteractionResult.CONSUME;
            }
        }
        return InteractionResult.PASS;
    }

    public InteractionResult handleToolUse(Player player, InteractionHand hand, BlockHitResult hit) {
        if (level == null) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide) {
            if (GTToolHelper.matchesTool(held, GTToolType.WRENCH)
                    || GTToolHelper.matchesTool(held, GTToolType.MONKEY_WRENCH)) {
                return InteractionResult.SUCCESS;
            }
            if (fuelType == BurningBoxFuelType.FLUIDIZED_BED
                    && hit.getDirection() == getFrontFacing()
                    && (GTToolHelper.matchesTool(held, GTToolType.SHOVEL)
                            || GTToolHelper.matchesTool(held, GTToolType.SPADE)
                            || GTToolHelper.matchesTool(held, GTToolType.UNIVERSAL_SPADE))) {
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }

        // Wrench: rotate facing
        if (GTToolHelper.matchesTool(held, GTToolType.WRENCH)
                || GTToolHelper.matchesTool(held, GTToolType.MONKEY_WRENCH)) {
            Direction target = gregtech.engine.tool.ToolInteractions.selectedFace(hit);
            if (burning && target != getFrontFacing()) return InteractionResult.SUCCESS;
            gregtech.engine.tool.ToolInteractions.use(getBlockState(), level, worldPosition, player, hand, hit);
            return InteractionResult.CONSUME;
        }

        // Shovel: extract ash (FluidizedBed)
        if (fuelType == BurningBoxFuelType.FLUIDIZED_BED
                && hit.getDirection() == getFrontFacing()
                && (GTToolHelper.matchesTool(held, GTToolType.SHOVEL)
                        || GTToolHelper.matchesTool(held, GTToolType.SPADE)
                        || GTToolHelper.matchesTool(held, GTToolType.UNIVERSAL_SPADE))) {
            if (inventory != null && inventory.getSlots() > 1) {
                ItemStack ash = inventory.getStackInSlot(1);
                if (!ash.isEmpty()) {
                    ItemStack removed = ash.copy();
                    inventory.setStackInSlot(1, ItemStack.EMPTY);
                    if (!player.addItem(removed)) player.drop(removed, false);
                    GTToolHelper.damageForToolClickReturn(held, 1000L * removed.getCount(), player);
                    setChanged();
                    return InteractionResult.CONSUME;
                }
            }
        }

        return InteractionResult.PASS;
    }

    // ── Capabilities ─────────────────────────────────────────────────────────

    @Override
    public void setBlockState(BlockState state) {
        Direction oldFacing = getFrontFacing();
        super.setBlockState(state);
        if (getFrontFacing() != oldFacing) {
            invalidateBlockCapabilities();
        }
    }

    @Override
    protected @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        return inventory != null && side != getFrontFacing() ? automation : null;
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return fuelTank;
    }

    // ── Energy ───────────────────────────────────────────────────────────────

    @Override
    public boolean isEnergyType(EnergyType energyType, @Nullable Direction side, boolean emitting) {
        return emitting && energyType == GregTechTags.Energy.HU;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return side == Direction.UP && super.isEnergyEmittingTo(energyType, side, theoretical);
    }

    @Override
    public long getEnergyOffered(EnergyType energyType, @Nullable Direction side, long size) {
        return Math.min(spec.outputRate(), energy);
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType energyType, @Nullable Direction side) {
        return spec.outputRate();
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType energyType, @Nullable Direction side) {
        return spec.outputRate();
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType energyType, @Nullable Direction side) {
        return spec.outputRate();
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return List.of(GregTechTags.Energy.HU);
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType energyType, @Nullable Direction side) {
        return 0;
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long getEnergyDemanded(EnergyType energyType, @Nullable Direction side, long size) {
        return 0;
    }

    // ── State ────────────────────────────────────────────────────────────────

    public boolean isBurning() {
        return burning;
    }

    // ── NBT ──────────────────────────────────────────────────────────────────

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putLong("gt.energy", energy);
        tag.putBoolean("gt.active", burning);
        tag.putInt("gt.cooldown", cooldown);
        if (fuelTank != null) {
            CompoundTag t = new CompoundTag();
            gregtech.bridge.stack.NbtCompat.writeTank(fuelTank, t, lookup);
            tag.put("gt.tank", t);
        }
        if (inventory != null) {
            tag.put("gt.inv", gregtech.bridge.stack.HandlerNbt.save(inventory, lookup));
        }
        if (pendingAsh != null && !pendingAsh.isEmpty()) {
            tag.put("gt.pending_ash", gregtech.bridge.stack.NbtCompat.saveItem(pendingAsh, lookup));
        }
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        energy = tag.getLong("gt.energy");
        burning = tag.getBoolean("gt.active");
        cooldown = tag.getInt("gt.cooldown");
        if (fuelTank != null && tag.contains("gt.tank"))
            gregtech.bridge.stack.NbtCompat.readTank(fuelTank, tag.getCompound("gt.tank"), lookup);
        if (fuelType == BurningBoxFuelType.FLUIDIZED_BED && fuelTank != null) {
            // Old saves persist the undersized rate*10 capacity. Raise its floor without
            // shrinking an existing tank or discarding any saved fluid above that floor.
            fuelTank.setCapacity(Math.max(
                    Math.max(fuelTank.baseCapacity(), fuelTank.getAmount()),
                    Math.max(spec.outputRate(), recipeMap.maxFluidInputSize)));
        }
        if (inventory != null && tag.contains("gt.inv"))
            gregtech.bridge.stack.HandlerNbt.load(inventory, tag.getCompound("gt.inv"), lookup);
        pendingAsh = tag.contains("gt.pending_ash")
                ? gregtech.bridge.stack.NbtCompat.readItem(tag.getCompound("gt.pending_ash"), lookup)
                : null;
    }

    public MachineSpec spec() {
        return spec;
    }

    @Override
    public boolean usePoweredIgniter(net.minecraft.core.Direction side, long budget, int quality) {
        if (level == null || level.isClientSide || budget <= 0 || !(!burning && isFrontAir())) return false;
        burning = true;
        cooldown = 100;
        setChanged();
        return true;
    }

    @Override
    public long onIgnite(
            Level world,
            BlockPos pos,
            Direction side,
            @Nullable Player player,
            ItemStack igniter,
            boolean sneaking,
            float hx,
            float hy,
            float hz) {
        if (side != getFrontFacing()) return 0;
        return usePoweredIgniter(side, Long.MAX_VALUE, 0) ? 10000L : 0L;
    }
}
