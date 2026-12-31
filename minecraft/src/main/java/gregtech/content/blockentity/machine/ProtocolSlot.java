package gregtech.content.blockentity.machine;

import gregtech.api.sensor.CompressionSensorSource;
import gregtech.api.sensor.ProgressSensorSource;
import gregtech.api.sensor.TemperatureSource;
import gregtech.api.sensor.WeightSensorSource;
import gregtech.api.signal.GtSignalReceiver;
import gregtech.api.signal.GtSignalSource;
import gregtech.content.cover.CoverDrops;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.fluid.FluidToolTarget;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.MachineInspection;
import gregtech.engine.machine.MachinePorts;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;

/** Closed, typed indices. Direct implementations (including addons) take precedence over GT routes. */
public final class ProtocolSlot<T> {
    private enum Index {
        ITEMS,
        FLUIDS,
        FE,
        TEMPERATURE,
        WEIGHT,
        COMPRESSION,
        PROGRESS,
        SIGNAL_SOURCE,
        SIGNAL_RECEIVER,
        FLUID_TOOL,
        INSPECTION,
        DROPS
    }

    static final int COUNT = Index.values().length;
    static final ProtocolSlot<GTItemHandler> ITEMS =
            new ProtocolSlot<>(Index.ITEMS, target -> target instanceof GTItemHandler value ? value : null);
    static final ProtocolSlot<GTFluidHandler> FLUIDS =
            new ProtocolSlot<>(Index.FLUIDS, target -> target instanceof GTFluidHandler value ? value : null);
    static final ProtocolSlot<GTEnergyStorage> FE =
            new ProtocolSlot<>(Index.FE, target -> target instanceof GTEnergyStorage value ? value : null);

    public static final ProtocolSlot<TemperatureSource> TEMPERATURE =
            new ProtocolSlot<>(Index.TEMPERATURE, target -> target instanceof TemperatureSource value ? value : null);
    public static final ProtocolSlot<WeightSensorSource> WEIGHT =
            new ProtocolSlot<>(Index.WEIGHT, target -> target instanceof WeightSensorSource value ? value : null);
    public static final ProtocolSlot<CompressionSensorSource> COMPRESSION = new ProtocolSlot<>(
            Index.COMPRESSION, target -> target instanceof CompressionSensorSource value ? value : null);
    public static final ProtocolSlot<ProgressSensorSource> PROGRESS =
            new ProtocolSlot<>(Index.PROGRESS, target -> target instanceof ProgressSensorSource value ? value : null);
    public static final ProtocolSlot<GtSignalSource> SIGNAL_SOURCE =
            new ProtocolSlot<>(Index.SIGNAL_SOURCE, target -> target instanceof GtSignalSource value ? value : null);
    public static final ProtocolSlot<GtSignalReceiver> SIGNAL_RECEIVER = new ProtocolSlot<>(
            Index.SIGNAL_RECEIVER, target -> target instanceof GtSignalReceiver value ? value : null);
    public static final ProtocolSlot<FluidToolTarget> FLUID_TOOL =
            new ProtocolSlot<>(Index.FLUID_TOOL, target -> target instanceof FluidToolTarget value ? value : null);
    public static final ProtocolSlot<MachineInspection> INSPECTION =
            new ProtocolSlot<>(Index.INSPECTION, target -> target instanceof MachineInspection value ? value : null);
    public static final ProtocolSlot<CoverDrops.Machine> DROPS =
            new ProtocolSlot<>(Index.DROPS, target -> target instanceof CoverDrops.Machine value ? value : null);

    final int index;
    private final Function<Object, T> direct;

    private ProtocolSlot(Index index, Function<Object, T> direct) {
        this.index = index.ordinal();
        this.direct = direct;
    }

    /** Recipe hosts share the same physical stores for automation and tools. */
    static void bindRecipe(MachineBlockEntity host, MachinePorts ports, MachineInspection inspection) {
        host.exposeAlreadyGuardedItems(ports::itemCapability);
        host.exposeAlreadyGuardedFluids(ports::fluidCapability);
        host.expose(ProtocolSlot.FLUID_TOOL, side -> ports);
        host.expose(ProtocolSlot.INSPECTION, side -> inspection);
        host.expose(ProtocolSlot.DROPS, side -> CoverDrops.Machine.EMPTY_SHELL);
    }

    public @Nullable T find(@Nullable Object target, @Nullable Direction face) {
        var found = direct.apply(target);
        if (found != null) return found;
        return target instanceof MachineBlockEntity machine ? machine.protocol(this, face) : null;
    }
}
