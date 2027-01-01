package gregtech.content.blockentity.machine;

import gregtech.api.multiblock.PortChannel;
import gregtech.bridge.tool.ToolDamage;
import gregtech.content.registry.*;
import gregtech.content.world.GarbageData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidPort;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.PlungerTarget;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** GT6 17211–17214: a steam batch drives two consecutive RU pulses; 170 L condense to 1 L. */
public class LargeTurbineControllerBlockEntity extends AxialGeneratorBlockEntity
        implements GTFluidHandler.Delegating, PlungerTarget {
    @Override
    public boolean allowCovers(Direction side) {
        // MultiTileEntityLargeTurbine: every face except the front.
        Direction facing = blockFacing(net.minecraft.world.level.block.DirectionalBlock.FACING);
        return facing == null || side != facing;
    }

    private long pending;
    private int steamCounter;
    private final MachineTanks tanks = MachineTanks.singleInput(
            context,
            grade().inputMaximum() * 4,
            1,
            grade().inputMaximum() * 4,
            stack -> !stopped && !overloaded && isSteam(stack));
    private final FluidTankGT steam = tanks.inputs()[0], water = tanks.outputs()[0];
    private final GTFluidHandler controller = metered(tanks.port());
    private final GTFluidHandler steamInlet = metered(tanks.port(0, true, false, this::isStructureOk));
    private final GTFluidHandler input = new FluidPort(this, true, false), output = new FluidPort(this, false, true);

    public LargeTurbineControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LARGE_TURBINE.get(), pos, state);
        exposeFluids(side -> side == null || side == front() ? this : null);
    }

    @Override
    public void setBlockState(BlockState state) {
        Direction before = front();
        super.setBlockState(state);
        if (front() != before) refreshPortAccess();
    }

    private static boolean isSteam(FluidAmount stack) {
        var fluid = GTFluids.still("Steam");
        return !stack.isEmpty() && fluid != null && GTFluids.isPresent(fluid) && stack.fluid() == fluid.get();
    }

    @Override
    protected void tickServer(ServerLevel level) {
        boolean formed = isStructureOk();
        if (!formed || overloaded) {
            shaft.updateRotor(formed, false);
            return;
        }
        if (pending > 0) {
            energy.add(pending);
            pending = 0;
            setChanged();
        } else if (!stopped && FluidTankGT.bindInt(steam.getAmount()) >= grade().input()) {
            int amount = FluidTankGT.bindInt(steam.getAmount());
            steam.drain(amount, FluidAction.EXECUTE);
            energy.add(amount / 2);
            pending = amount / 2;
            int condensed = (steamCounter + amount)
                    / gregtech.content.multiblock.OriginalGeneratorParameters.STEAM_CONDENSATION_RATIO;
            steamCounter = (steamCounter + amount)
                    % gregtech.content.multiblock.OriginalGeneratorParameters.STEAM_CONDENSATION_RATIO;
            var distilled = GTFluids.still("DistW");
            if (condensed > 0 && distilled != null && GTFluids.isPresent(distilled))
                water.fill(FluidAmount.of(distilled.get(), condensed), FluidAction.EXECUTE);
            // As in GT6 the distilled-water tank voids excess; a full output never blocks the shaft.
            setChanged();
        }
        convertAndEmit();
        if (overloaded) pending = 0;
        shaft.updateRotor(true, !overloaded && isConvertingThisTick());
    }

    @Override
    public InteractionResult usePlunger(Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) {
            var drained = purgeSteamOrWater();
            if (!drained.isEmpty()) {
                GarbageData.get(level).trash(drained);
                GTToolHelper.damageForToolClickReturn(
                        player.getItemInHand(hand), drained.amount(), player, ToolDamage.slot(hand));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** GT6 plunger empties the input tank first, then the condensed water tank. */
    public int purgeFluid() {
        return purgeSteamOrWater().amountInt();
    }

    private FluidAmount purgeSteamOrWater() {
        if (level == null) return FluidAmount.EMPTY;
        connect();
        if (!tanks.allowed(FluidAction.EXECUTE)) return FluidAmount.EMPTY;
        var tank = steam.isEmpty() ? water : steam;
        return tank.drain(FluidTankGT.bindInt(tank.getAmount()), FluidAction.EXECUTE);
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        return switch (role) {
            case FLUID_INPUT -> input;
            case FLUID_OUTPUT -> output;
            case FLUID_IO -> this;
            default -> null;
        };
    }

    @Override
    public GTFluidHandler portFluidTank(MultiblockLayout.Role role, int tank) {
        if (role == null || tank < 0) return null;
        boolean accepts = role.allows(PortChannel.FLUID_INPUT);
        if (tank == 0 && accepts) return steamInlet;
        return tanks.port(tank, accepts, role.allows(PortChannel.FLUID_OUTPUT), this::isStructureOk);
    }

    @Override
    public GTFluidHandler delegate() {
        connect();
        return controller;
    }

    private GTFluidHandler metered(GTFluidHandler port) {
        return new GTFluidHandler.Delegating() {
            @Override
            public GTFluidHandler delegate() {
                return port;
            }

            @Override
            public int fill(FluidAmount stack, FluidAction action, BooleanSupplier bound) {
                int filled = port.fill(stack, action, bound);
                if (action.execute() && filled > 0 && level != null)
                    conversionMeter().input(level.getGameTime(), filled);
                return filled;
            }
        };
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putLong("gt.pending", pending);
        tag.putInt("gt.steam_counter", steamCounter);
        tanks.saveNative(tag, "gt.steam", i -> "gt.water", lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        pending = Math.max(0, Math.min(grade().inputMaximum(), tag.getLong("gt.pending")));
        steamCounter = Math.floorMod(
                tag.getInt("gt.steam_counter"),
                gregtech.content.multiblock.OriginalGeneratorParameters.STEAM_CONDENSATION_RATIO);
        tanks.loadNative(tag, "gt.steam", i -> "gt.water", false, lookup);
        if (!steam.isEmpty() && !isSteam(steam.getFluid())) steam.setEmpty();
    }
}
