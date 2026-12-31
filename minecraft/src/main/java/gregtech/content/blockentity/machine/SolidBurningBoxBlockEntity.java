package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.machine.GTFacingMachineBlock;
import gregtech.content.data.GregTechConstants;
import gregtech.content.data.GregTechTags;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.machine.FurnaceFuelHelper;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.util.GTEntityHelper;
import gregtech.util.GTPlacementCode;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Solid-fuel burning box (GT6 {@code MultiTileEntityGeneratorSolid}).
 * Emits HU from the top face; fuel and ashes use front-face click inventory (no GUI).
 */
public class SolidBurningBoxBlockEntity extends BurningBoxBaseBlockEntity
        implements gregtech.content.item.behavior.ManualToolBehaviorAccess.Ignitable,
                gregtech.engine.tool.PoweredToolTarget {
    public static final int SLOT_LIMIT = 64;
    private static final int FUEL_SLOT = 0;
    private static final int ASH_SLOT = 1;

    public SolidBurningBoxBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.SOLID_BURNING_BOX.get(), pos, state, 2);
    }

    @Override
    protected boolean acceptsFuel(ItemStack stack) {
        return gregtech.engine.machine.FurnaceFuelValue.getBurnValue(stack) > 0;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        long oldEnergy = energy.stored();
        boolean wasBurning = burning;
        long rate = spec.outputRate();
        if (burning) {
            emitHeat(rate);
            if (!canMutate()) return;
            flushPendingAsh();
            if (energy.stored() < rate * 2) {
                tryConsumeFuel();
            }
            if (energy.stored() < rate) {
                burning = false;
            }
        } else if (level != null && level.random.nextInt(200) == 0 && isFrontIgnited()) {
            burning = true;
        }
        setMachineLit(burning);
        if (oldEnergy != energy.stored() || wasBurning != burning) changed(Change.SAVE);
    }

    private boolean isFrontIgnited() {
        if (level == null) {
            return false;
        }
        BlockState front = level.getBlockState(frontPos());
        return front.is(Blocks.FIRE) || front.is(Blocks.SOUL_FIRE);
    }

    private boolean canConsumeFuel() {
        return isFrontAir() && (pendingAsh == null || pendingAsh.isEmpty());
    }

    private void tryConsumeFuel() {
        if (!canConsumeFuel()) {
            return;
        }
        ItemStack fuel = inventory.getStackInSlot(FUEL_SLOT);
        if (fuel.isEmpty()) {
            return;
        }
        var result = FurnaceFuelHelper.burnOne(fuel, spec.efficiency());
        if (result.isEmpty()) {
            return;
        }
        FurnaceFuelHelper.FuelBurnResult burn = result.get();
        if (!canStoreAsh(burn.container()) || !canStoreAsh(burn.byproduct())) {
            return;
        }
        energy.add(burn.heatUnits());
        inventory.extractItem(FUEL_SLOT, 1, false);
        if (burn.container() != null && !burn.container().isEmpty()) {
            queueAsh(burn.container());
        }
        if (burn.byproduct() != null && !burn.byproduct().isEmpty()) {
            queueAsh(burn.byproduct());
        }
        flushPendingAsh();
    }

    private void queueAsh(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (pendingAsh == null || pendingAsh.isEmpty()) {
            pendingAsh = stack.copy();
            return;
        }
        if (StackCompat.sameItem(pendingAsh, stack)) {
            pendingAsh.grow(stack.getCount());
            pendingAsh.setCount(Math.min(SLOT_LIMIT, pendingAsh.getCount()));
        } else {
            flushPendingAsh();
            if (pendingAsh == null || pendingAsh.isEmpty()) {
                pendingAsh = stack.copy();
            }
        }
    }

    private boolean canStoreAsh(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return true;
        }
        ItemStack ash = inventory.getStackInSlot(ASH_SLOT);
        if (ash.isEmpty()) {
            return stack.getCount() <= SLOT_LIMIT;
        }
        if (!StackCompat.sameItem(ash, stack)) {
            return false;
        }
        return ash.getCount() + stack.getCount() <= SLOT_LIMIT;
    }

    public InteractionResult handleToolUse(Player player, InteractionHand hand, BlockHitResult hit) {
        if (level == null || level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        ItemStack held = player.getItemInHand(hand);

        if (GTToolHelper.matchesTool(held, GTToolType.WRENCH)) {
            float lx = (float) (hit.getLocation().x - hit.getBlockPos().getX());
            float ly = (float) (hit.getLocation().y - hit.getBlockPos().getY());
            float lz = (float) (hit.getLocation().z - hit.getBlockPos().getZ());
            Direction target = GTPlacementCode.getSideWrenching(hit.getDirection(), lx, ly, lz);
            if (!isValidWrenchFacing(target)) {
                return InteractionResult.SUCCESS;
            }
            if (target != getFrontFacing()) {
                level.setBlock(worldPosition, getBlockState().setValue(GTFacingMachineBlock.FACING, target), 3);
                level.playSound(
                        null,
                        worldPosition,
                        gregtech.content.registry.GTSounds.WRENCH.get(),
                        net.minecraft.sounds.SoundSource.BLOCKS,
                        1.0F,
                        1.0F);
                GTToolHelper.damageForToolClickReturn(held, 10000L, player);
            }
            return InteractionResult.CONSUME;
        }

        if (hit.getDirection() == getFrontFacing() && GTToolHelper.matchesTool(held, GTToolType.SHOVEL)) {
            ItemStack ash = inventory.getStackInSlot(ASH_SLOT);
            if (ash.isEmpty()) {
                return InteractionResult.PASS;
            }
            ItemStack removed = ash.copy();
            inventory.setStackInSlot(ASH_SLOT, ItemStack.EMPTY);
            if (!player.addItem(removed)) {
                player.drop(removed, false);
            }
            GTToolHelper.damageForToolClickReturn(held, 1000L * removed.getCount(), player);
            setChanged();
            return InteractionResult.CONSUME;
        }

        return InteractionResult.PASS;
    }

    private boolean isValidWrenchFacing(Direction side) {
        if (!side.getAxis().isHorizontal()) {
            return false;
        }
        return !burning || side == getFrontFacing();
    }

    public InteractionResult handleUse(Player player, InteractionHand hand, BlockHitResult hit) {
        if (level == null || level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (hit.getDirection() != getFrontFacing()) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            return extractFromFront(player, hand);
        }
        if (held.is(Items.FLINT_AND_STEEL)) {
            if (usePoweredIgniter(hit.getDirection(), Long.MAX_VALUE, 0)) {
                if (!player.isCreative()) {
                    gregtech.bridge.tool.ToolDamage.hurtAndBreak(held, 1, player, hand);
                }
                return InteractionResult.CONSUME;
            }
            return InteractionResult.SUCCESS;
        }
        if (!FurnaceFuelHelper.burnOne(held, spec.efficiency()).isPresent()) {
            return InteractionResult.PASS;
        }
        ItemStack remainder = inventory.insertItem(FUEL_SLOT, held.copy(), false);
        if (remainder.getCount() == held.getCount()) {
            // A full fuel stack must not fall through to using a second lava bucket on the world.
            return StackCompat.sameItem(inventory.getStackInSlot(FUEL_SLOT), held)
                    ? InteractionResult.CONSUME
                    : InteractionResult.PASS;
        }
        if (!player.isCreative()) held.setCount(remainder.getCount());
        return InteractionResult.CONSUME;
    }

    private InteractionResult extractFromFront(Player player, InteractionHand hand) {
        ItemStack ash = inventory.getStackInSlot(ASH_SLOT);
        if (!ash.isEmpty()) {
            player.setItemInHand(hand, ash.copy());
            inventory.setStackInSlot(ASH_SLOT, ItemStack.EMPTY);
            if (burning) {
                float damage = Math.max(1.0F, Math.min(5.0F, spec.outputRate() / 20.0F));
                GTEntityHelper.applyHeatDamage(player, damage);
            }
            return InteractionResult.CONSUME;
        }
        ItemStack fuel = inventory.getStackInSlot(FUEL_SLOT);
        if (!burning && !fuel.isEmpty()) {
            player.setItemInHand(hand, inventory.extractItem(FUEL_SLOT, fuel.getMaxStackSize(), false));
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putLong(GregTechConstants.NBT_OUTPUT, spec.outputRate());
        tag.putInt(GregTechConstants.NBT_EFFICIENCY, spec.efficiency());
    }

    public long getStoredHeat() {
        return energy.stored();
    }

    public ItemStack getFuelStack() {
        return inventory.getStackInSlot(FUEL_SLOT);
    }

    public ItemStack getAshStack() {
        return inventory.getStackInSlot(ASH_SLOT);
    }

    /** GT6 {@code onEntityCollidedWithBlock} heat when burning. */
    public float getHeatContactDamage() {
        return Math.min(10.0F, spec.outputRate() / 10.0F);
    }

    @Override
    public long getEnergyOffered(EnergyType energyType, @Nullable Direction side, long size) {
        if (energyType != GregTechTags.Energy.HU || side != Direction.UP || !burning) {
            return 0;
        }
        return Math.min(spec.outputRate(), energy.available());
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType energyType, @Nullable Direction side) {
        return energyType == GregTechTags.Energy.HU ? spec.outputRate() : 0;
    }

    @Override
    public boolean usePoweredIgniter(net.minecraft.core.Direction side, long budget, int quality) {
        if (level == null
                || level.isClientSide
                || budget <= 0
                || !(!burning && !inventory.getStackInSlot(FUEL_SLOT).isEmpty() && isFrontAir())) return false;
        burning = true;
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
