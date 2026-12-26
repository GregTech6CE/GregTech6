/* Gregorius Techneticies / GregTech-6 Team; LGPL-3.0-or-later.
 * MultiTileEntityGeneratorHotFluid: buffered fuel, top HU and front cooled fluid. */
package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.content.block.machine.HeatExchangerBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.*;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.fluid.*;
import gregtech.engine.machine.HeatBuffer;
import gregtech.engine.multiblock.HeatExchangerRules;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.tool.*;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

public final class HeatExchangerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                CoverDrops.Machine,
                GTFluidHandler,
                FluidToolTarget,
                gregtech.api.machine.HeatHandler {
    private final HeatExchangerRules.Settings settings;
    private final ProcessTanks tanks;
    private final ProcessTanks.Ports ports;
    private final FluidTankGT hot, cold;
    private final HeatBuffer heat = parts.add(HeatBuffer.KEY, HeatBuffer::new);
    private long history;
    private boolean active;
    private Recipe lastRecipe;

    public HeatExchangerBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.HEAT_EXCHANGER.get(), pos, state, StateFormat.FLAT);
        settings = ((HeatExchangerBlock) state.getBlock()).spec().settings();
        tanks = parts.add(ProcessTanks.KEY, c -> new ProcessTanks(c, settings.inputCapacity(), Long.MAX_VALUE));
        hot = tanks.input;
        cold = tanks.output;
        ports = tanks.ports(stack -> FuelRecipeMaps.Hot.containsInput(stack));
        exposeFluids(side -> ports);
    }

    public long tankAmount(int tank) {
        return tank == 0 ? hot.getAmount() : cold.getAmount();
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
    public long temperatureK() {
        return gregtech.content.data.GregTechConstants.DEF_ENV_TEMP;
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
        long offered = Math.min(settings.rate(), heat.stored());
        if (offered > 0) {
            EnergyTransfer.emitEnergyToSide(GregTechTags.Energy.HU, Direction.UP, 1, offered, this);
            if (!canMutate()) return;
            heat.extract(offered, false); // Original wastes heat even without a connected consumer.
            if (settings.efficiency() < 1 || level.random.nextInt(settings.efficiency()) == 0) {
                BlockPos fire = worldPosition.offset(
                        level.random.nextInt(5) - 2, level.random.nextInt(4) - 1, level.random.nextInt(5) - 2);
                if (level.hasChunkAt(fire) && level.isEmptyBlock(fire)) {
                    var flame = net.minecraft.world.level.block.BaseFireBlock.getState(level, fire);
                    if (flame.canSurvive(level, fire)) level.setBlockAndUpdate(fire, flame);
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
        if (state.getValue(HeatExchangerBlock.ACTIVE) != (history != 0))
            level.setBlock(worldPosition, state.setValue(HeatExchangerBlock.ACTIVE, history != 0), 3);
        BlockPos front = worldPosition.relative(state.getValue(HeatExchangerBlock.FACING));
        if (!cold.isEmpty() && level.hasChunkAt(front)) {
            var target = gregtech.bridge.capability.BlockCapabilities.fluidHandler(
                    level, front, state.getValue(HeatExchangerBlock.FACING).getOpposite());
            if (target != null) tanks.pushOutput(target);
        }
        setChanged();
    }

    public InteractionResult interact(Player player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        if (GTToolHelper.matchesTool(held, GTToolType.PLUNGER)) {
            if (!level.isClientSide) {
                var tank = cold.isEmpty() ? hot : cold;
                if (!tank.isEmpty()) {
                    tank.setEmpty();
                    GTToolHelper.damageForUse(held, 1, player);
                }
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
        return canRead() ? ports.tool(filling) : null;
    }

    @Override
    public int getTanks() {
        return 2;
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return ports.getFluidInTank(tank);
    }

    @Override
    public int getTankCapacity(int tank) {
        return ports.getTankCapacity(tank);
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return ports.isFluidValid(tank, stack);
    }

    @Override
    public int fill(FluidAmount stack, FluidAction action) {
        connect();
        return ports.fill(stack, action);
    }

    @Override
    public FluidAmount drain(FluidAmount stack, FluidAction action) {
        connect();
        return ports.drain(stack, action);
    }

    @Override
    public FluidAmount drain(int amount, FluidAction action) {
        connect();
        return ports.drain(amount, action);
    }

    @Override
    public long getTankCapacityLong(int tank) {
        return ports.getTankCapacityLong(tank);
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return emitting && type == GregTechTags.Energy.HU;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return (side == null || side == Direction.UP)
                && WithMachineEnergy.super.isEnergyEmittingTo(type, side, theoretical);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return List.of(GregTechTags.Energy.HU);
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return 0;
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
        return Math.min(settings.rate(), heat.stored());
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.HU ? heat.stored() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.HU ? settings.bufferTarget() : 0;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tanks.write(tag, "gt.hot", "gt.cold", lookup);
        tag.putLong("gt.energy", heat.stored());
        tag.putLong("gt.active.data", history);
        tag.putBoolean("gt.active", active);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        tanks.read(tag, "gt.hot", "gt.cold", lookup);
        heat.restore(tag.getLong("gt.energy"));
        lastRecipe = null;
        history = tag.getLong("gt.active.data");
        active = tag.getBoolean("gt.active");
    }
}
