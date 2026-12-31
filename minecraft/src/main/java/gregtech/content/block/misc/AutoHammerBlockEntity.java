package gregtech.content.block.misc;

import gregtech.api.energy.EnergyType;
import gregtech.content.block.tool.MaterialAnvilBlock;
import gregtech.content.blockentity.tool.MaterialAnvilBlockEntity;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.data.GregTechTags;
import gregtech.content.tool.AnvilRules;
import gregtech.content.tool.AutoHammerControl;
import gregtech.content.tool.AutoHammerControl.ReadinessMode;
import gregtech.content.tool.AutoHammerControl.StrikeMode;
import gregtech.content.tool.AutomaticToolRules;
import gregtech.engine.sensor.ProgressSources;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.PoweredToolTarget;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * KU forward packets store work; reverse packets trigger the hammer stroke once charged.
 * Exposes readiness to Activity Detector (Possible) covers via {@link #coverPossible(Direction)}.
 */
public class AutoHammerBlockEntity extends AutoToolBlockEntity implements ProgressSources.Provider {
    /** Keep "working" visible for half a second after a successful strike. */
    private static final int WORKING_TICKS = 10;

    private static final String NBT_STRIKE_MODE = "gt.strike_mode";
    private static final String NBT_READINESS_MODE = "gt.readiness_mode";

    private boolean pullingBack;
    private boolean lastStrikeSucceeded;
    private long lastStrikeTick;
    private StrikeMode strikeMode = StrikeMode.CONTACT_FACE;
    private ReadinessMode readinessMode = ReadinessMode.NON_EMPTY;

    public AutoHammerBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.AUTO_HAMMER.get(), pos, state);
    }

    public StrikeMode strikeMode() {
        return strikeMode;
    }

    public ReadinessMode readinessMode() {
        return readinessMode;
    }

    public void setStrikeMode(StrikeMode mode) {
        strikeMode = mode == null ? StrikeMode.CONTACT_FACE : mode;
        syncMachineToClient();
    }

    public void setReadinessMode(ReadinessMode mode) {
        readinessMode = mode == null ? ReadinessMode.NON_EMPTY : mode;
        syncMachineToClient();
    }

    public void cycleStrikeMode(boolean reverse) {
        setStrikeMode(strikeMode.cycle(reverse));
    }

    public void cycleReadinessMode(boolean reverse) {
        setReadinessMode(readinessMode.cycle(reverse));
    }

    public Component strikeModeMessage() {
        return Component.translatable(
                "jade.gt6ce.omni.auto_hammer_strike_mode",
                Component.translatable("jade.gt6ce.omni.auto_hammer_strike_" + strikeMode.id()));
    }

    public Component readinessModeMessage() {
        return Component.translatable(
                "jade.gt6ce.omni.auto_hammer_readiness_mode",
                Component.translatable("jade.gt6ce.omni.auto_hammer_readiness_" + readinessMode.id()));
    }

    @Override
    public Component statusDescription() {
        return super.statusDescription()
                .copy()
                .append("  ")
                .append(strikeModeMessage())
                .append("  ")
                .append(readinessModeMessage());
    }

    @Override
    public boolean coverSupportsPossible() {
        return true;
    }

    @Override
    public boolean coverPossible(Direction side) {
        return !isRemoved() && workReadyEnergy() != 0;
    }

    @Override
    public boolean coverSuccess(Direction side) {
        return isActive();
    }

    @Override
    protected boolean isControlRunning() {
        return !stopped && (isActive() || (storedEnergy() > 0 && workReadyEnergy() != 0));
    }

    @Override
    public ProgressSources.Access progressSource(Direction side) {
        return new ProgressSources.Access() {
            @Override
            public long value() {
                long required = workReadyEnergy();
                if (required > 0) return Math.min(storedEnergy(), required);
                return isActive() ? 1L : 0L;
            }

            @Override
            public long maximum() {
                long required = workReadyEnergy();
                if (required > 0) return required;
                return isActive() ? 1L : 0L;
            }
        };
    }

    @Override
    public boolean consumesTool(ItemStack tool) {
        return PanelCoverHost.blockConsumesTool(this, tool)
                || GTToolHelper.isScrewdriver(tool)
                || GTToolHelper.isMonkeyWrench(tool)
                || GTToolHelper.isSoftHammer(tool);
    }

    @Override
    public EnergyType energyType() {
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

    /** Does not demand under-voltage or oversized KU packets; direct {@link #doInject} calls discard oversized KU without exploding. */
    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        if (!isEnergyAcceptingFrom(type, side, false) || size == 0 || size == Long.MIN_VALUE) return 0;
        if (Math.abs(size) < getEnergySizeInputMin(type, side) || AutomaticToolRules.overvoltage(size, input())) {
            return 0;
        }
        return 2;
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (!isEnergyAcceptingFrom(type, side, false) || size == 0 || size == Long.MIN_VALUE || amount <= 0) return 0;
        var decision = AutoHammerControl.inject(
                storedEnergy(),
                pullingBack,
                input(),
                getEnergySizeInputMin(type, side),
                size,
                amount,
                requiredStrikeEnergy());
        if (execute
                && decision.accepted() > 0
                && (storedEnergy() != decision.nextEnergy() || pullingBack != decision.nextPullingBack())) {
            energy.restore(decision.nextEnergy());
            pullingBack = decision.nextPullingBack();
            setChanged();
        }
        return decision.accepted();
    }

    private AnvilRules.Surface resolveAnvilSurface(MaterialAnvilBlockEntity anvil) {
        return switch (strikeMode) {
            case CONTACT_FACE -> {
                Direction anvilFacing = anvil.getBlockState().getValue(MaterialAnvilBlock.FACING);
                yield AnvilRules.surface(anvilFacing, facing().getOpposite(), 0.5, true);
            }
            case FORCE_TOP -> AnvilRules.Surface.TOP;
            case FORCE_SMALL -> AnvilRules.Surface.SMALL;
            case FORCE_BIG -> AnvilRules.Surface.BIG;
        };
    }

    protected long requiredStrikeEnergy() {
        return stopped ? 0 : workReadyEnergy();
    }

    /**
     * Required KU for the current target independent of {@link #stopped}, so an Activity Detector
     * (Possible) cover still detects newly arrived workpieces while the hammer or source is gated off.
     */
    protected long workReadyEnergy() {
        if (level == null) return 0;
        var target = worldPosition.relative(facing());
        if (!level.hasChunkAt(target)) return 0;
        var entity = level.getBlockEntity(target);
        if (entity instanceof MaterialAnvilBlockEntity anvil) {
            if (!readinessMode.allowsAnvil(
                    !anvil.workpiece(0).isEmpty(), !anvil.workpiece(1).isEmpty())) {
                return 0;
            }
            long wear = anvil.requiredPoweredHammerWear(resolveAnvilSurface(anvil));
            return AutoHammerControl.wearToKu(wear);
        }
        if (!readinessMode.allowsNonAnvil()) return 0;
        if (entity instanceof PoweredToolTarget tool && tool.supportsPoweredHammer(facing().getOpposite())) {
            return AutoHammerControl.UNKNOWN_TARGET_ENERGY;
        }
        var state = level.getBlockState(target);
        if (entity == null && state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            float hardness = state.getDestroySpeed(level, target);
            int needed = requiredPickaxeQuality(state);
            if (hardness >= 0 && quality() >= needed) {
                return Math.max(1L, (long) Math.ceil(hardness * 50.0));
            }
        }
        return 0;
    }

    private static int requiredPickaxeQuality(BlockState state) {
        return state.is(BlockTags.NEEDS_DIAMOND_TOOL)
                ? 3
                : state.is(BlockTags.NEEDS_IRON_TOOL) ? 2 : state.is(BlockTags.NEEDS_STONE_TOOL) ? 1 : 0;
    }

    @Override
    protected void operateTool() {
        if (level == null || level.isClientSide || stopped || !pullingBack || storedEnergy() <= 0) return;
        var target = worldPosition.relative(facing());
        if (!level.hasChunkAt(target)) return;
        pullingBack = false;
        var entity = level.getBlockEntity(target);
        long consumedKu = 0;
        boolean success = false;
        if (entity instanceof MaterialAnvilBlockEntity anvil) {
            if (readinessMode.allowsAnvil(
                    !anvil.workpiece(0).isEmpty(), !anvil.workpiece(1).isEmpty())) {
                long wear = anvil.usePoweredHammer(
                        resolveAnvilSurface(anvil), AutomaticToolRules.hammerBudget(storedEnergy()), quality());
                if (wear > 0) {
                    success = true;
                    consumedKu = AutoHammerControl.wearToKu(wear);
                }
            }
        } else if (readinessMode.allowsNonAnvil()) {
            if (entity instanceof PoweredToolTarget tool && tool.supportsPoweredHammer(facing().getOpposite())) {
                long wear = tool.usePoweredHammer(
                        facing().getOpposite(), AutomaticToolRules.hammerBudget(storedEnergy()), quality());
                if (wear > 0) {
                    success = true;
                    consumedKu = AutoHammerControl.wearToKu(wear);
                }
            }
            var state = level.getBlockState(target);
            if (!success && entity == null && state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
                float hardness = state.getDestroySpeed(level, target);
                int needed = requiredPickaxeQuality(state);
                long neededKu = Math.max(1L, (long) Math.ceil(hardness * 50.0));
                if (hardness >= 0 && neededKu <= storedEnergy() && quality() >= needed) {
                    var drops = net.minecraft.world.level.block.Block.getDrops(
                            state, (net.minecraft.server.level.ServerLevel) level, target, null);
                    if (level.destroyBlock(target, false)) {
                        for (var drop : drops) net.minecraft.world.level.block.Block.popResource(level, target, drop);
                        success = true;
                        consumedKu = neededKu;
                    }
                }
            }
            // A material anvil already plays its own strike sound.
            if (success) level.playSound(null, target, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1, 1);
        }
        if (success) {
            energy.add(-consumedKu);
            // Clear residual KU once no further ready work remains so running/progress sensors drop cleanly.
            if (workReadyEnergy() == 0) {
                energy.restore(0);
            }
        } else {
            long required = requiredStrikeEnergy();
            // Preserve partial charge only while actively accumulating a multi-cycle ready strike.
            if (required == 0 || storedEnergy() >= required) {
                energy.restore(0);
            }
        }
        lastStrikeSucceeded = success;
        lastStrikeTick = level.getGameTime();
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
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putBoolean("gt.pulling_back", pullingBack);
        tag.putBoolean("gt.last_strike_success", lastStrikeSucceeded);
        tag.putLong("gt.last_strike_tick", lastStrikeTick);
        tag.putString(NBT_STRIKE_MODE, strikeMode.id());
        tag.putString(NBT_READINESS_MODE, readinessMode.id());
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        energy.restore(AutomaticToolRules.hammerSaved(storedEnergy()));
        pullingBack = tag.getBoolean("gt.pulling_back");
        lastStrikeSucceeded = tag.getBoolean("gt.last_strike_success");
        lastStrikeTick = tag.getLong("gt.last_strike_tick");
        strikeMode = StrikeMode.fromId(tag.getString(NBT_STRIKE_MODE));
        readinessMode = ReadinessMode.fromId(tag.getString(NBT_READINESS_MODE));
    }
}
