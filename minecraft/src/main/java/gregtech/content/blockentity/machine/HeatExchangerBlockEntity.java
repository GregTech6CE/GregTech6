/* Gregorius Techneticies / GregTech-6 Team; LGPL-3.0-or-later.
 * MultiTileEntityGeneratorHotFluid: buffered fuel, top HU and front cooled fluid. */
package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.content.block.machine.HeatExchangerBlock;
import gregtech.content.blockentity.GTEnergyBlockEntity;
import gregtech.content.data.*;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.fluid.*;
import gregtech.engine.multiblock.HeatExchangerRules;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.tool.*;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

public final class HeatExchangerBlockEntity extends GTEnergyBlockEntity
        implements GTFluidHandler, FluidToolTarget, gregtech.api.machine.HeatHandler {
    private final HeatExchangerRules.Settings settings;
    private final FluidTankGT hot, cold;
    private long heat, history;
    private boolean active;
    private Recipe lastRecipe;

    public HeatExchangerBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.HEAT_EXCHANGER.get(), pos, state);
        settings = ((HeatExchangerBlock) state.getBlock()).spec().settings();
        hot = new FluidTankGT(settings.inputCapacity()).setOnChanged(this::setChanged);
        cold = new FluidTankGT().setOnChanged(this::setChanged);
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
        return heat;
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
        if (signedHU == 0) return 0;
        if (signedHU > 0) {
            long accepted = heat < 0 ? signedHU : Math.min(signedHU, Long.MAX_VALUE - heat);
            if (!simulate && accepted > 0) {
                heat += accepted;
                setChanged();
            }
            return accepted;
        }
        if (signedHU == Long.MIN_VALUE) return 0;
        long removed = Math.min(Math.max(0, heat), -signedHU);
        if (!simulate && removed > 0) {
            heat -= removed;
            setChanged();
        }
        return -removed;
    }

    @Override
    public long extractHeat(long signedHU, boolean simulate) {
        if (signedHU == 0) return 0;
        if (signedHU > 0) {
            long removed = Math.min(Math.max(0, heat), signedHU);
            if (!simulate && removed > 0) {
                heat -= removed;
                setChanged();
            }
            return removed;
        }
        if (signedHU == Long.MIN_VALUE) return 0;
        return -insertHeat(-signedHU, simulate);
    }

    public void tick() {
        if (level == null || level.isClientSide) return;
        long offered = Math.min(settings.rate(), heat);
        if (offered > 0) {
            EnergyTransfer.emitEnergyToSide(GregTechTags.Energy.HU, Direction.UP, 1, offered, this);
            heat -= offered; // Original wastes heat even without a connected consumer.
            if (settings.efficiency() < 1 || level.random.nextInt(settings.efficiency()) == 0) {
                BlockPos fire = worldPosition.offset(
                        level.random.nextInt(5) - 2, level.random.nextInt(4) - 1, level.random.nextInt(5) - 2);
                if (level.hasChunkAt(fire) && level.isEmptyBlock(fire)) {
                    var flame = net.minecraft.world.level.block.BaseFireBlock.getState(level, fire);
                    if (flame.canSurvive(level, fire)) level.setBlockAndUpdate(fire, flame);
                }
            }
        }
        if (heat < settings.bufferTarget()) {
            active = false;
            if (cold.getAmount() < settings.outputBackpressure()) {
                var result = HotFluidFuelCycle.charge(settings, hot, cold, heat, history, lastRecipe);
                heat = result.heat();
                lastRecipe = result.recipe();
                active = result.active();
            }
        }
        history = (history << 1) | (active ? 1 : 0);
        var state = getBlockState();
        if (state.getValue(HeatExchangerBlock.ACTIVE) != (history != 0))
            level.setBlock(worldPosition, state.setValue(HeatExchangerBlock.ACTIVE, history != 0), 3);
        var facing = state.getValue(HeatExchangerBlock.FACING);
        BlockPos front = worldPosition.relative(facing);
        if (!cold.isEmpty()
                && level.hasChunkAt(front)
                && !FluidNetworkSources.offer(
                        this, level.getBlockEntity(front), facing.getOpposite(), cold, cold.getAmount())) {
            var target = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, front, facing.getOpposite());
            if (target != null) cold.drain(target.fill(cold.getFluid(), FluidAction.EXECUTE), FluidAction.EXECUTE);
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
                player.displayClientMessage(
                        Component.literal("Input: ")
                                .append(gregtech.engine.multiblock.MultiblockTools.tankContent(hot, "Empty")),
                        false);
                player.displayClientMessage(
                        Component.literal("Output: ")
                                .append(gregtech.engine.multiblock.MultiblockTools.tankContent(cold, "Empty")),
                        false);
                GTToolHelper.damageForUse(held, 1, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    private final GTFluidHandler tap = new GTFluidHandler() {
        private FluidTankGT tank() {
            return cold.isEmpty() ? hot : cold;
        }

        public int getTanks() {
            return 1;
        }

        public FluidAmount getFluidInTank(int slot) {
            return slot == 0 ? tank().getFluid() : FluidAmount.EMPTY;
        }

        public int getTankCapacity(int slot) {
            return tank().getCapacity();
        }

        public boolean isFluidValid(int slot, FluidAmount stack) {
            return false;
        }

        public int fill(FluidAmount stack, FluidAction action) {
            return 0;
        }

        public FluidAmount drain(FluidAmount stack, FluidAction action) {
            return tank().drain(stack, action);
        }

        public FluidAmount drain(int amount, FluidAction action) {
            return tank().drain(amount, action);
        }
    };

    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        return isRemoved() ? null : filling ? new FluidPort(this, true, false) : tap;
    }

    @Override
    public int getTanks() {
        return 2;
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return tank == 0 ? hot.getFluid() : tank == 1 ? cold.getFluid() : FluidAmount.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank == 0 ? hot.getCapacity() : tank == 1 ? cold.getCapacity() : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return tank == 0 && FuelRecipeMaps.Hot.containsInput(stack);
    }

    @Override
    public int fill(FluidAmount stack, FluidAction action) {
        return isFluidValid(0, stack) ? hot.fill(stack, action) : 0;
    }

    @Override
    public FluidAmount drain(FluidAmount stack, FluidAction action) {
        return cold.drain(stack, action);
    }

    @Override
    public FluidAmount drain(int amount, FluidAction action) {
        return cold.drain(amount, action);
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return this;
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return emitting && type == GregTechTags.Energy.HU;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return (side == null || side == Direction.UP) && super.isEnergyEmittingTo(type, side, theoretical);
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
        return Math.min(settings.rate(), heat);
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.HU ? heat : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.HU ? settings.bufferTarget() : 0;
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        var input = new CompoundTag();
        var output = new CompoundTag();
        hot.writeToNBT(input, lookup);
        cold.writeToNBT(output, lookup);
        tag.put("gt.hot", input);
        tag.put("gt.cold", output);
        tag.putLong("gt.energy", heat);
        tag.putLong("gt.active.data", history);
        tag.putBoolean("gt.active", active);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        hot.readFromNBT(tag.getCompound("gt.hot"), lookup);
        cold.readFromNBT(tag.getCompound("gt.cold"), lookup);
        heat = Math.max(0, tag.getLong("gt.energy"));
        history = tag.getLong("gt.active.data");
        active = tag.getBoolean("gt.active");
    }
}
