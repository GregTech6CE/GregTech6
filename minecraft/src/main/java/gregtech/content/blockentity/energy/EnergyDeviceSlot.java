package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.engine.energy.EnergyNodeSpec;
import gregtech.engine.energy.MachineOverload;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.runtime.PartContext;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/**
 * Stable converter slot. Tuning replaces its device-specific internals, never the slot,
 * meter or registered port providers. The block supplies the original spec again on reload.
 */
final class EnergyDeviceSlot {
    private final EnergyNodeBlockEntity host;
    private final PartContext context;
    private EnergyDeviceBehavior current;
    private EnergyNodeSpec spec;
    private int overloadCount;
    private boolean inverted;
    boolean stopped;
    /** Stored in input units (litres of steam for turbines). */
    final EnergyBuffer input;

    EnergyDeviceSlot(EnergyNodeBlockEntity host, PartContext context) {
        this.host = host;
        this.context = context;
        input = new EnergyBuffer(context);
    }

    boolean canMutate() {
        return context.canMutate();
    }

    EnergyNodeSpec spec() {
        return spec;
    }

    EnergyDeviceBehavior current() {
        return current;
    }

    void bind(EnergyNodeSpec nextSpec) {
        Objects.requireNonNull(nextSpec, "Energy node spec");
        if (nextSpec.equals(spec)) return;
        boolean compatible = spec != null
                && spec.deviceType() == nextSpec.deviceType()
                && spec.kind() == nextSpec.kind()
                && spec.inType() == nextSpec.inType()
                && spec.outType() == nextSpec.outType()
                && spec.batterySlots() == nextSpec.batterySlots();
        if (host.getLevel() != null && !compatible)
            throw new IllegalArgumentException(
                    "Cannot change the device family, energy types or slot layout of an attached energy node");

        var next = EnergyDeviceBehavior.create(host, nextSpec);
        var previous = current;
        if (!compatible) {
            input.restore(0);
            stopped = false;
            inverted = false;
            overloadCount = 0;
        }
        spec = nextSpec;
        current = next;
        next.onBound();
        if (previous == null) return;

        // Menu slots and cached inlets of the retired device must close before any world callback.
        previous.detach();
        if (context.canMutate()) {
            previous.dropContents();
            host.setChanged();
            context.invalidatePorts();
        }
    }

    boolean inverted() {
        return inverted;
    }

    boolean toggleInverted() {
        inverted = !inverted;
        current.inversionChanged();
        host.setChanged();
        return inverted;
    }

    long effectiveInputRate() {
        return inverted ? spec.outputRate() : spec.inputRate();
    }

    long effectiveOutputRate() {
        return inverted ? spec.inputRate() : spec.outputRate();
    }

    /** Input units consumed per emitted packet (solar generates, so 1:1 on output units). */
    long inputCostPerOutputPacket() {
        return switch (spec.kind()) {
            case SOLAR, STORAGE -> effectiveOutputRate();
            default -> Math.max(1, effectiveInputRate());
        };
    }

    int overloads() {
        return overloadCount;
    }

    void restoreOverloads(int count) {
        overloadCount = Math.max(0, count);
    }

    void coolDownOverload(boolean conversionPossible) {
        if (host.getLevel().getGameTime() % 600 == 5 && !conversionPossible && overloadCount > 0) overloadCount--;
    }

    void handleConverterOverload(long packetSize, EnergyType energyType) {
        handleOverload(packetSize, energyType, false);
    }

    void handleInputOverload(long packetSize) {
        handleOverload(packetSize, spec.inType(), true);
    }

    private void handleOverload(long packetSize, EnergyType energyType, boolean drainInput) {
        if (overloadCount < 100) {
            drainInput = true;
            overloadCount++;
        } else {
            MachineOverload.apply(host, packetSize, energyType);
            if (host.isRemoved() || host.getLevel() != null && !context.revalidate()) return;
        }
        // A nested overload must not clear the input already offered to a receiver.
        if (drainInput) input.add(-input.available());
        host.setChanged();
    }

    void save(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putBoolean("gt.inverted", inverted);
        tag.putBoolean("gt.converter_stopped", stopped);
        current.save(tag, lookup);
    }

    void load(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        inverted = tag.getBoolean("gt.inverted");
        stopped = tag.getBoolean("gt.converter_stopped");
        overloadCount = 0;
        current.load(tag, lookup);
    }
}
