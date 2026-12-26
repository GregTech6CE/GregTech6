package gregtech.engine.machine;

import gregtech.api.platform.machine.MachineControl;
import gregtech.api.platform.machine.PartContext;
import java.util.function.*;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Small adapters owned by each machine definition; no central instanceof registry. */
public final class MachineControls {
    private MachineControls() {}

    /** Legacy hosts without a PartContext still reject stale handles and off-thread writes. */
    static boolean canMutate(BlockEntity owner) {
        if (owner.isRemoved()
                || !(owner.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread()) return false;
        var pos = owner.getBlockPos();
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) == owner;
    }

    public static MachineControl switchable(
            PartContext context,
            BooleanSupplier enabled,
            Consumer<Boolean> setEnabled,
            BooleanSupplier running,
            BooleanSupplier active) {
        return switchable(context.owner(), context, enabled, setEnabled, running, active, null, null);
    }

    public static MachineControl switchable(
            BlockEntity owner,
            BooleanSupplier enabled,
            Consumer<Boolean> setEnabled,
            BooleanSupplier running,
            BooleanSupplier active) {
        return switchable(owner, enabled, setEnabled, running, active, null, null);
    }

    public static MachineControl switchable(
            BlockEntity owner,
            BooleanSupplier enabled,
            Consumer<Boolean> setEnabled,
            BooleanSupplier running,
            BooleanSupplier active,
            IntSupplier mode,
            IntConsumer setMode) {
        return switchable(owner, null, enabled, setEnabled, running, active, mode, setMode);
    }

    private static MachineControl switchable(
            BlockEntity owner,
            @Nullable PartContext context,
            BooleanSupplier enabled,
            Consumer<Boolean> setEnabled,
            BooleanSupplier running,
            BooleanSupplier active,
            IntSupplier mode,
            IntConsumer setMode) {
        return new MachineControl() {
            private boolean writable() {
                if (context != null) return context.canMutate();
                return !owner.isRemoved() && (owner.getLevel() == null || !owner.getLevel().isClientSide);
            }

            public boolean available() {
                return !owner.isRemoved() && (context == null || owner.getLevel() == null || context.canRead());
            }

            public boolean enabled() {
                return available() && enabled.getAsBoolean();
            }

            public boolean setEnabled(boolean value) {
                if (writable()) setEnabled.accept(value);
                return enabled();
            }

            public boolean running() {
                return available() && running.getAsBoolean();
            }

            public boolean active() {
                return available() && active.getAsBoolean();
            }

            public boolean supportsProgress() {
                return false;
            }

            public long progress() {
                return 0;
            }

            public long progressMax() {
                return 0;
            }

            public boolean supportsMode() {
                return mode != null && setMode != null;
            }

            public int mode() {
                return available() && supportsMode() ? mode.getAsInt() : 0;
            }

            public int setMode(int value) {
                if (writable() && supportsMode()) setMode.accept(Math.max(0, Math.min(15, value)));
                return mode();
            }
        };
    }
}
