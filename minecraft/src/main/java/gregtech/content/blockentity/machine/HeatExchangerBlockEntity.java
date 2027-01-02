/* Gregorius Techneticies / GregTech-6 Team; LGPL-3.0-or-later.
 * MultiTileEntityGeneratorHotFluid: buffered fuel, top HU and front cooled fluid. */
package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.content.block.machine.HeatExchangerBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.data.*;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.fluid.*;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.FluidDelivery;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.multiblock.HeatExchangerRules;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.tool.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class HeatExchangerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy.Thermal, BufferedHeatHandler, FluidToolTarget, PlungerTarget {
    private final HeatExchangerRules.Settings settings;
    private final MachineTanks tanks;
    private final FluidTankGT hot, cold;
    private final EnergyBuffer heat = new EnergyBuffer(context);
    private long history;
    private boolean active;
    private Recipe lastRecipe;

    public HeatExchangerBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.HEAT_EXCHANGER.get(), pos, state, StateFormat.FLAT);
        settings = ((HeatExchangerBlock) state.getBlock()).spec().settings();
        tanks = MachineTanks.pair(
                context, settings.inputCapacity(), Long.MAX_VALUE, stack -> FuelRecipeMaps.Hot.containsInput(stack));
        hot = tanks.inputs()[0];
        cold = tanks.outputs()[0];
        exposeAlreadyGuardedFluids(side -> tanks.port());
    }

    public boolean isConverting() {
        return active;
    }

    public HeatExchangerRules.Settings settings() {
        return settings;
    }

    // ── HeatHandler: the exchanger buffers HU for its upward outlets ────────────────────────

    @Override
    public long heatStored() {
        return heat.stored();
    }

    @Override
    public long heatCapacity() {
        return settings.bufferTarget();
    }

    @Override
    public long insertHeat(long signedHU, boolean simulate) {
        connect();
        return heat.insert(signedHU, simulate);
    }

    @Override
    public long extractHeat(long signedHU, boolean simulate) {
        connect();
        return heat.extract(signedHU, simulate);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        // Send first, then dissipate the entire offer even when no outlet accepts it.
        long spent = heat.dispatch(settings.rate(), (amount, debit) -> {
            long sent = EnergyTransfer.emitEnergyToSide(GregTechTags.Energy.HU, Direction.UP, 1, amount, this, debit);
            debit.accept(amount - sent);
        });
        if (spent > 0) {
            if (!canMutate()) return;
            if (settings.efficiency() < 1 || level.random.nextInt(settings.efficiency()) == 0) {
                BlockPos fire = worldPosition.offset(
                        level.random.nextInt(5) - 2, level.random.nextInt(4) - 1, level.random.nextInt(5) - 2);
                if (level.hasChunkAt(fire) && level.isEmptyBlock(fire)) {
                    var flame = net.minecraft.world.level.block.BaseFireBlock.getState(level, fire);
                    if (flame.canSurvive(level, fire)) {
                        level.setBlockAndUpdate(fire, flame);
                        if (!context.revalidate()) return;
                    }
                }
            }
        }
        if (heat.stored() < settings.bufferTarget()) {
            active = false;
            if (cold.getAmount() < settings.outputBackpressure()) {
                var result = HotFluidFuelCycle.charge(settings, hot, cold, heat.stored(), history, lastRecipe);
                heat.restore(result.heat());
                lastRecipe = result.recipe();
                active = result.active();
            }
        }
        history = (history << 1) | (active ? 1 : 0);
        var state = getBlockState();
        if (state.getValue(HeatExchangerBlock.ACTIVE) != (history != 0)) {
            level.setBlock(worldPosition, state.setValue(HeatExchangerBlock.ACTIVE, history != 0), 3);
            if (!context.revalidate()) return;
            state = getBlockState();
        }
        var facing = state.getValue(HeatExchangerBlock.FACING);
        BlockPos front = worldPosition.relative(facing);
        if (!cold.isEmpty() && level.hasChunkAt(front)) {
            var open = FluidDelivery.outlet(
                    this, facing, cold, () -> getBlockState().getValue(HeatExchangerBlock.FACING) == facing);
            long amount = cold.getAmount();
            if (open.getAsBoolean()
                    && !FluidNetworkSources.offer(
                            this, level.getBlockEntity(front), facing.getOpposite(), cold, amount, amount, open)) {
                var target =
                        gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, front, facing.getOpposite());
                if (!context.revalidate()) return;
                if (target != null) tanks.pushOutput(target, open);
                if (!canMutate()) return;
            }
        }
        setChanged();
    }

    @Override
    public InteractionResult usePlunger(Player player, InteractionHand hand, BlockHitResult hit) {
        return interact(player, hand);
    }

    public InteractionResult interact(Player player, InteractionHand hand) {
        if (level == null) return InteractionResult.PASS;
        var held = player.getItemInHand(hand);
        if (GTToolHelper.matchesTool(held, GTToolType.PLUNGER)) {
            if (!level.isClientSide) {
                connect();
                PlungerTarget.recover(level, player, hand, tanks.purgeProcessTank(false));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (GTToolHelper.matchesTool(held, GTToolType.MAGNIFYING_GLASS)) {
            if (!level.isClientSide) {
                TankInspection.append(hot, cold, line -> player.displayClientMessage(line, false));
                GTToolHelper.damageForUse(held, 1, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        connect();
        return canRead() ? tanks.tool(filling) : null;
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return emitting && type == GregTechTags.Energy.HU;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return (side == null || side == Direction.UP)
                && WithMachineEnergy.Thermal.super.isEnergyEmittingTo(type, side, theoretical);
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return settings.rate();
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType type, Direction side) {
        return settings.rate();
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType type, Direction side) {
        return settings.rate();
    }

    @Override
    public long getEnergyOffered(EnergyType type, Direction side, long size) {
        return Math.min(settings.rate(), heat.available());
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tanks.savePair(tag, "gt.hot", "gt.cold", lookup);
        heat.save(tag, "gt.energy");
        tag.putLong("gt.active.data", history);
        tag.putBoolean("gt.active", active);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        tanks.loadPair(tag, "gt.hot", "gt.cold", lookup);
        heat.load(tag, "gt.energy");
        lastRecipe = null;
        history = tag.getLong("gt.active.data");
        active = tag.getBoolean("gt.active");
    }
}
