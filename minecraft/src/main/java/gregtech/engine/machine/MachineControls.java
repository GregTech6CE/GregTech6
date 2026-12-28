package gregtech.engine.machine;

import gregtech.api.platform.machine.MachineControl;
import gregtech.engine.machine.runtime.PartContext;
import java.util.function.*;

/** Small adapters owned by each machine definition; no central instanceof registry. */
public final class MachineControls {
    private MachineControls() {}

    /** Each operation resolves its target inside the relay's own binding or cycle check. */
    public abstract static class Relay implements MachineControl {
        private final PartContext context;

        protected Relay(PartContext context) {
            this.context = context;
        }

        protected abstract <T> T forward(T absent, Function<MachineControl, T> operation);

        public boolean available() {
            return forward(false, MachineControl::available);
        }

        public boolean supportsSwitch() {
            return forward(false, MachineControl::supportsSwitch);
        }

        public boolean supportsProgress() {
            return forward(false, MachineControl::supportsProgress);
        }

        public boolean supportsMode() {
            return forward(false, MachineControl::supportsMode);
        }

        public int mode() {
            return forward(0, MachineControl::mode);
        }

        public int setMode(int value) {
            return forward(0, target -> context.canMutate() ? target.setMode(value) : 0);
        }

        public boolean enabled() {
            return forward(false, MachineControl::enabled);
        }

        public boolean setEnabled(boolean value) {
            return forward(false, target -> context.canMutate() && target.setEnabled(value));
        }

        public boolean running() {
            return forward(false, MachineControl::running);
        }

        public boolean active() {
            return forward(false, MachineControl::active);
        }
    }

    public static MachineControl switchable(
            PartContext context,
            BooleanSupplier enabled,
            Consumer<Boolean> setEnabled,
            BooleanSupplier running,
            BooleanSupplier active) {
        return switchable(context, enabled, setEnabled, running, active, null, null);
    }

    public static MachineControl switchable(
            PartContext context,
            BooleanSupplier enabled,
            Consumer<Boolean> setEnabled,
            BooleanSupplier running,
            BooleanSupplier active,
            IntSupplier mode,
            IntConsumer setMode) {
        var owner = context.owner();
        return new MachineControl() {
            public boolean available() {
                return owner.getLevel() == null ? !owner.isRemoved() : context.canRead();
            }

            public boolean enabled() {
                return available() && enabled.getAsBoolean();
            }

            public boolean setEnabled(boolean value) {
                if (context.canMutate()) setEnabled.accept(value);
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
                if (context.canMutate() && supportsMode()) setMode.accept(Math.max(0, Math.min(15, value)));
                return mode();
            }
        };
    }
}
