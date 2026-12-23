package gregtech.content.block.misc;

import gregtech.api.energy.EnergyType;
import gregtech.content.data.GregTechTags;
import gregtech.engine.tool.PoweredToolTarget;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

/** KU forward packets store work; a reverse packet triggers the hammer stroke. */
public class AutoHammerBlockEntity extends AutoToolBlockEntity {
    /** Keep "working" visible for half a second after a successful strike. */
    private static final int WORKING_TICKS = 10;

    private boolean pullingBack;
    private boolean lastStrikeSucceeded;
    private long lastStrikeTick;

    public AutoHammerBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.AUTO_HAMMER.get(), pos, state);
    }

    @Override
    protected EnergyType energyType() {
        return GregTechTags.Energy.KU;
    }

    @Override
    protected boolean acceptsSide(Direction side) {
        return side == null || side == facing().getOpposite();
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, Direction side) {
        return Math.max(1, input() / 8);
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (!isEnergyAcceptingFrom(type, side, false) || size == 0 || size == Long.MIN_VALUE || amount <= 0) return 0;
        if (execute) {
            if (size > 0) {
                pullingBack = false;
                energy = gregtech.content.tool.AutomaticToolRules.hammerStored(energy, size, amount);
                // Unlike generic overcharge(), GT6's automatic hammer calls explode() directly.
                if (gregtech.content.tool.AutomaticToolRules.overvoltage(size, input()))
                    gregtech.engine.energy.MachineOverload.explode(
                            this, gregtech.content.energy.OriginalRotaryConverter.overloadPower(size, energyType()));
            } else pullingBack = true;
            setChanged();
        }
        return amount;
    }

    @Override
    public void tick() {
        if (level == null || level.isClientSide || stopped || !pullingBack || energy <= 0) return;
        var target = worldPosition.relative(facing());
        var entity = level.getBlockEntity(target);
        boolean success = entity instanceof PoweredToolTarget tool
                && tool.usePoweredHammer(
                                facing().getOpposite(),
                                gregtech.content.tool.AutomaticToolRules.hammerBudget(energy),
                                quality())
                        > 0;
        var state = level.getBlockState(target);
        if (!success && entity == null && state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            float hardness = state.getDestroySpeed(level, target);
            int needed = state.is(BlockTags.NEEDS_DIAMOND_TOOL)
                    ? 3
                    : state.is(BlockTags.NEEDS_IRON_TOOL) ? 2 : state.is(BlockTags.NEEDS_STONE_TOOL) ? 1 : 0;
            if (hardness >= 0 && hardness * 50 <= energy && quality() >= needed) {
                var drops = net.minecraft.world.level.block.Block.getDrops(
                        state, (net.minecraft.server.level.ServerLevel) level, target, null);
                if (level.destroyBlock(target, false)) {
                    for (var drop : drops) net.minecraft.world.level.block.Block.popResource(level, target, drop);
                    success = true;
                }
            }
        }
        if (success) level.playSound(null, target, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1, 1);
        lastStrikeSucceeded = success;
        lastStrikeTick = level.getGameTime();
        energy = 0;
        setChanged();
    }

    @Override
    public boolean isActive() {
        // A charged but idle hammer is waiting; only a recent successful strike counts as working.
        if (!lastStrikeSucceeded || level == null) return false;
        // A strike tick saved in another world can lie past the current game time; treat it as stale.
        long elapsed = level.getGameTime() - lastStrikeTick;
        return elapsed >= 0 && elapsed < WORKING_TICKS;
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putBoolean("gt.pulling_back", pullingBack);
        tag.putBoolean("gt.last_strike_success", lastStrikeSucceeded);
        tag.putLong("gt.last_strike_tick", lastStrikeTick);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        energy = gregtech.content.tool.AutomaticToolRules.hammerSaved(energy);
        pullingBack = tag.getBoolean("gt.pulling_back");
        lastStrikeSucceeded = tag.getBoolean("gt.last_strike_success");
        lastStrikeTick = tag.getLong("gt.last_strike_tick");
    }
}
