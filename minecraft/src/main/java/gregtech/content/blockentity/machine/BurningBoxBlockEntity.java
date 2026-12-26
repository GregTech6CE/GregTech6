package gregtech.content.blockentity.machine;

import static gregtech.content.data.FuelRecipeMaps.*;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.*;
import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.PartKey;
import gregtech.bridge.inventory.ItemHandlerCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.machine.BurningBoxBlock;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidContainerInteraction;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.machine.*;
import gregtech.engine.recipe.FluidFuelChargeMath;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeInputs;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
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
public class BurningBoxBlockEntity extends BurningBoxBaseBlockEntity
        implements gregtech.content.item.behavior.ManualToolBehaviorAccess.Ignitable,
                gregtech.engine.tool.PoweredToolTarget {

    private static final PartKey<FluidTankGT> FUEL = new PartKey<>("gt6ce:fuel", FluidTankGT.class);
    private final BurningBoxFuelType fuelType;
    private final RecipeMap recipeMap;
    private final FluidTankGT fuelTank;
    private int cooldown;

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

    @Override
    protected boolean acceptsFuel(ItemStack stack) {
        return recipeMap.containsInput(stack);
    }

    public BurningBoxBlockEntity(BlockPos pos, BlockState state) {
        this(pos, state, (BurningBoxBlock) state.getBlock());
    }

    private BurningBoxBlockEntity(BlockPos pos, BlockState state, BurningBoxBlock block) {
        super(
                gregtech.content.registry.GTBlockEntities.BURNING_BOX.get(),
                pos,
                state,
                block.fuelType() == BurningBoxFuelType.FLUIDIZED_BED ? 2 : 0);
        this.fuelType = block.fuelType();
        this.recipeMap = switch (fuelType) {
            case LIQUID -> Burn;
            case GAS -> Gas;
            case FLUIDIZED_BED -> FluidBed;
            case SOLID -> null;
        };
        fuelTank = fuelType == BurningBoxFuelType.SOLID
                ? null
                : parts.add(FUEL, c -> new FluidTankGT(fuelCapacity()).setOnChanged(this::setChanged));
        exposeFluids(side -> fuelTank);
    }

    private long fuelCapacity() {
        return fuelType == BurningBoxFuelType.FLUIDIZED_BED
                ? Math.max(spec.outputRate(), recipeMap.maxFluidInputSize)
                : spec.outputRate() * 10;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        long oldEnergy = energy;
        boolean wasBurning = burning;
        int oldCooldown = cooldown;
        long rate = spec.outputRate();
        if (burning) {
            emitHeat(rate);
            if (!canMutate()) return;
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
        if (oldEnergy != energy || wasBurning != burning || oldCooldown != cooldown) changed(Change.SAVE);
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

    private boolean canStoreAsh(@Nullable ItemStack stack) {
        if (inventory.getSlots() < 2) return true;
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

    // ── Player interaction ───────────────────────────────────────────────────

    public InteractionResult handleUse(Player player, InteractionHand hand, BlockHitResult hit) {
        if (level == null) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide) {
            if (held.is(Items.FLINT_AND_STEEL)) return InteractionResult.SUCCESS;
            if (held.isEmpty() && hit.getDirection() == getFrontFacing()) return InteractionResult.SUCCESS;
            if (fuelTank != null && FluidContainerInteraction.canInteract(player, hand))
                return InteractionResult.SUCCESS;
            if (inventory.getSlots() > 0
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
            if (inventory.getSlots() > 1) {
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
        if (inventory.getSlots() > 0 && hit.getDirection() == getFrontFacing()) {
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
            if (inventory.getSlots() > 1) {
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
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putInt("gt.cooldown", cooldown);
        if (fuelTank != null) {
            CompoundTag t = new CompoundTag();
            gregtech.bridge.stack.NbtCompat.writeTank(fuelTank, t, lookup);
            tag.put("gt.tank", t);
        }
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        cooldown = tag.getInt("gt.cooldown");
        if (fuelTank != null) {
            fuelTank.readFromNBT(tag.getCompound("gt.tank"), lookup);
            fuelTank.setCapacityPreservingContents(fuelCapacity());
        }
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
