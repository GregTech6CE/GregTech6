package gregtech.engine.machine;

import gregtech.api.platform.machine.MachineControl;
import gregtech.content.cover.CoverAdmission;
import gregtech.content.cover.MachineCoverSpec;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.PartContext;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/**
 * One latched switch per machine. Structure loss suspends work without rewriting the switch.
 * Only the view goes to neighbours; the owner chooses when to sample covers and advance work.
 */
public final class ControlPanel {
    private static final Direction[] FACES = Direction.values();

    /** A job can be reserved and powered while waiting for startup charge. */
    public static final class Activity {
        private boolean running;
        private boolean active;
        private boolean completed;

        public boolean running() {
            return running;
        }

        public boolean active() {
            return active;
        }

        public boolean completed() {
            return completed;
        }

        public boolean stop() {
            boolean changed = running || active;
            running = active = false;
            return changed;
        }

        public void run(boolean processing) {
            running = true;
            active = processing;
        }

        public void complete() {
            completed = true;
        }

        public void clearCompletion() {
            completed = false;
        }

        public MachineCoverSpec.State state(boolean possible) {
            return new MachineCoverSpec.State(possible, running, active, completed);
        }
    }

    public record Meters(
            LongSupplier progress,
            LongSupplier maximum,
            LongSupplier rate,
            LongSupplier energy,
            LongSupplier capacity) {
        public Meters(LongSupplier progress, LongSupplier maximum) {
            this(progress, maximum, () -> 0, () -> 0, () -> 0);
        }
    }

    private final MachineControl view;
    private final Runnable onToggle;
    private boolean stopped;
    private int signals;
    private long ticks;

    public ControlPanel(PartContext context, BooleanSupplier running, BooleanSupplier active) {
        this(context, running, active, null);
    }

    /** A local latch with optional meters. Only cover-equipped hosts accept external signals. */
    public ControlPanel(PartContext context, BooleanSupplier running, BooleanSupplier active, @Nullable Meters meters) {
        onToggle = () -> context.changed(Change.SAVE);
        view = new View(context, () -> !stopped, this::setEnabled, running, active, meters);
    }

    /** Cover-equipped machines can expose different activity and progress than their block lights. */
    public ControlPanel(PartContext context, Activity activity, Meters meters, Runnable onToggle, Runnable onStop) {
        this.onToggle = onToggle;
        view =
                new View(
                        context,
                        () -> !stopped,
                        value -> {
                            setEnabled(value);
                            if (!value && context.canMutate()) onStop.run();
                        },
                        activity::running,
                        activity::active,
                        meters) {
                    @Override
                    boolean completed() {
                        return activity.completed();
                    }

                    @Override
                    public int externalSignal(Direction side) {
                        return available() && side != null ? (signals >>> (side.ordinal() * 4)) & 15 : 0;
                    }

                    @Override
                    public boolean setExternalSignal(Direction side, int strength) {
                        if (side == null || strength < 0 || strength > 15 || !writable(context)) return false;
                        if (externalSignal(side) != strength) {
                            int shift = side.ordinal() * 4;
                            signals = (signals & ~(15 << shift)) | (strength << shift);
                            context.changed(Change.INVENTORY);
                        }
                        return true;
                    }
                };
    }

    /** Devices with their own latch share the same control view without copying the switch state. */
    public static MachineControl switchable(
            PartContext context,
            BooleanSupplier enabled,
            Consumer<Boolean> setEnabled,
            BooleanSupplier running,
            BooleanSupplier active) {
        return new View(context, enabled, setEnabled, running, active, null);
    }

    public static MachineControl switchable(
            PartContext context,
            BooleanSupplier enabled,
            Consumer<Boolean> setEnabled,
            BooleanSupplier running,
            BooleanSupplier active,
            IntSupplier mode,
            IntConsumer setMode) {
        return new View(context, enabled, setEnabled, running, active, null) {
            @Override
            public boolean supportsMode() {
                return true;
            }

            @Override
            public int mode() {
                return available() ? mode.getAsInt() : 0;
            }

            @Override
            public int setMode(int value) {
                if (writable(context)) setMode.accept(Math.max(0, Math.min(15, value)));
                return mode();
            }
        };
    }

    private static class View implements MachineControl {
        private final PartContext context;
        private final BooleanSupplier enabled, running, active;
        private final Consumer<Boolean> setEnabled;

        @Nullable
        private final Meters meters;

        View(
                PartContext context,
                BooleanSupplier enabled,
                Consumer<Boolean> setEnabled,
                BooleanSupplier running,
                BooleanSupplier active,
                @Nullable Meters meters) {
            this.context = context;
            this.enabled = enabled;
            this.setEnabled = setEnabled;
            this.running = running;
            this.active = active;
            this.meters = meters;
        }

        @Override
        public boolean available() {
            var owner = context.owner();
            return !owner.isRemoved() && (owner.getLevel() == null || context.canRead());
        }

        @Override
        public boolean enabled() {
            return available() && enabled.getAsBoolean();
        }

        @Override
        public boolean setEnabled(boolean value) {
            if (writable(context)) setEnabled.accept(value);
            return enabled();
        }

        @Override
        public boolean running() {
            return available() && running.getAsBoolean();
        }

        @Override
        public boolean active() {
            return available() && active.getAsBoolean();
        }

        @Override
        public boolean supportsProgress() {
            return meters != null;
        }

        boolean completed() {
            return false;
        }

        @Override
        public long progress() {
            return meters == null || !available() ? 0 : completed() ? 1 : meters.progress.getAsLong();
        }

        @Override
        public long progressMax() {
            return meters == null || !available() ? 0 : completed() ? 1 : meters.maximum.getAsLong();
        }

        @Override
        public long progressPerTick() {
            return meters != null && active() ? meters.rate.getAsLong() : 0;
        }

        @Override
        public long energy() {
            return meters != null && available() ? meters.energy.getAsLong() : 0;
        }

        @Override
        public long energyCapacity() {
            return meters != null && available() ? meters.capacity.getAsLong() : 0;
        }
    }

    private static boolean writable(PartContext context) {
        return context.canMutate() && context.revalidate();
    }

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
            return forward(0, target -> writable(context) ? target.setMode(value) : 0);
        }

        public boolean enabled() {
            return forward(false, MachineControl::enabled);
        }

        public boolean setEnabled(boolean value) {
            return forward(false, target -> writable(context) && target.setEnabled(value));
        }

        public boolean running() {
            return forward(false, MachineControl::running);
        }

        public boolean active() {
            return forward(false, MachineControl::active);
        }
    }

    public MachineControl view() {
        return view;
    }

    public boolean stopped() {
        return stopped;
    }

    public boolean allows(boolean ready) {
        return ready && !stopped;
    }

    private void setEnabled(boolean enabled) {
        boolean nextStopped = !enabled;
        if (stopped == nextStopped) return;
        stopped = nextStopped;
        onToggle.run();
    }

    /** A switch must observe the previous completion before a new work interval clears it. */
    public boolean beginWork(PanelCoverHost.Controlled host, Activity activity, boolean formed) {
        boolean allowed = formed && sample(host);
        activity.clearCompletion();
        return allowed;
    }

    public void beginTick() {
        ticks++;
    }

    public long ticks() {
        return ticks;
    }

    /** Only the last switch in face order owns the latch. Detectors never issue commands. */
    public boolean sample(PanelCoverHost.Controlled host) {
        var owner = host.coverOwner();
        var level = owner.getLevel();
        if (level == null || level.isClientSide || owner.isRemoved()) return !stopped;
        for (int i = FACES.length - 1; i >= 0; i--) {
            Direction side = FACES[i];
            var stack = CoverAdmission.activeCover(host, side);
            var spec = MachineCoverSpec.of(stack);
            if (spec == null || spec.detector()) continue;
            var neighbor = owner.getBlockPos().relative(side);
            int signal = Math.max(
                    level.hasChunkAt(neighbor) ? level.getSignal(neighbor, side) : 0, view.externalSignal(side));
            setEnabled(spec.allows(host.coverState(), signal, MachineCoverSpec.inverted(stack), ticks));
            break;
        }
        return !stopped;
    }

    public void restoreStopped(boolean stopped) {
        this.stopped = stopped;
    }

    public void save(CompoundTag tag) {
        tag.putBoolean("gt.control_stopped", stopped);
        tag.putInt("gt.external_signals", signals);
        tag.putLong("gt.cover_ticks", ticks);
    }

    public void load(CompoundTag tag) {
        stopped = tag.getBoolean("gt.control_stopped");
        signals = tag.getInt("gt.external_signals") & 0xffffff;
        ticks = Math.max(0, tag.getLong("gt.cover_ticks"));
    }
}
