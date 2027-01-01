package gregtech.content.block.misc;

import gregtech.api.energy.EnergyType;
import gregtech.content.data.GregTechTags;
import gregtech.engine.sensor.ProgressSources;
import gregtech.engine.tool.PoweredToolTarget;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Original ten-tick trigger and hundred-tick recharge pause. */
public class AutoIgniterBlockEntity extends AutoToolBlockEntity implements ProgressSources.Provider {
    private int cooldown;
    private boolean lastIgnitionSucceeded;

    public AutoIgniterBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.AUTO_IGNITER.get(), pos, state);
    }

    @Override
    public EnergyType energyType() {
        return GregTechTags.Energy.EU;
    }

    @Override
    protected boolean acceptsSide(Direction side) {
        return side != facing();
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (!isEnergyAcceptingFrom(type, side, false) || size <= 0 || amount <= 0) return 0;
        if (execute) {
            if (gregtech.content.tool.AutomaticToolRules.overvoltage(size, input())) {
                gregtech.engine.energy.MachineOverload.apply(this, size, energyType());
                return 1;
            }
            if (cooldown == 0 && storedEnergy() < input() * 10) energy.add(size);
            setChanged();
        }
        return 1;
    }

    @Override
    protected void operateTool() {
        if (level == null
                || level.isClientSide
                || !gregtech.content.tool.AutomaticToolRules.igniterDue(level.getGameTime())) return;
        if (cooldown > 0) {
            cooldown--;
            setChanged();
        }
        if (stopped || storedEnergy() == 0) return;
        var target = worldPosition.relative(facing());
        if (!level.hasChunkAt(target)) return;
        long budget = gregtech.content.tool.AutomaticToolRules.igniterBudget(storedEnergy());
        boolean success = level.getBlockEntity(target) instanceof PoweredToolTarget tool
                && tool.usePoweredIgniter(facing().getOpposite(), budget, quality());
        if (!success)
            success = gregtech.content.item.behavior.ItemBehaviors.igniteToolClick(
                            level,
                            target,
                            facing().getOpposite(),
                            null,
                            net.minecraft.world.item.ItemStack.EMPTY,
                            false,
                            0.5F,
                            0.5F,
                            0.5F)
                    > 0;
        var state = level.getBlockState(target);
        if (!success
                && (CampfireBlock.canLight(state) || CandleBlock.canLight(state) || CandleCakeBlock.canLight(state))) {
            level.setBlockAndUpdate(
                    target,
                    state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, true));
            success = true;
        }
        if (!success && state.isAir() && BaseFireBlock.canBePlacedAt(level, target, facing())) {
            level.setBlockAndUpdate(target, BaseFireBlock.getState(level, target));
            success = true;
        }
        if (success) level.playSound(null, target, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1);
        lastIgnitionSucceeded = success;
        energy.restore(0);
        cooldown = gregtech.content.tool.AutomaticToolRules.RECHARGE_STEPS;
        setChanged();
    }

    public int cooldown() {
        return cooldown;
    }

    @Override
    public boolean isActive() {
        // Work is shown only while recharging after a successful ignition.
        return cooldown > 0 && lastIgnitionSucceeded;
    }

    @Override
    public boolean coverSuccess(Direction side) {
        return isActive();
    }

    @Override
    public ProgressSources.Access progressSource(Direction side) {
        return new ProgressSources.Access() {
            @Override
            public long value() {
                return cooldown > 0 ? gregtech.content.tool.AutomaticToolRules.RECHARGE_STEPS - cooldown : 0L;
            }

            @Override
            public long maximum() {
                return cooldown > 0 ? gregtech.content.tool.AutomaticToolRules.RECHARGE_STEPS : 0L;
            }
        };
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putInt("gt.cooldown", cooldown);
        tag.putBoolean("gt.last_ignition_success", lastIgnitionSucceeded);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        cooldown = Math.max(
                0, Math.min(gregtech.content.tool.AutomaticToolRules.RECHARGE_STEPS, tag.getInt("gt.cooldown")));
        lastIgnitionSucceeded = tag.getBoolean("gt.last_ignition_success");
    }
}
