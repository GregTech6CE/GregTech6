package gregtech.engine.machine;

import gregtech.api.platform.machine.MachineControl;
import gregtech.content.cover.MachineCoverSpec;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.PartContext;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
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
            LongSupplier capacity) {}

    private final MachineControl view;
    private final Runnable onToggle;
    private boolean stopped;
    private int signals;
    private long ticks;

    /** No progress or six-face signalling on simple switchable machines. */
    public ControlPanel(PartContext context, BooleanSupplier running, BooleanSupplier active) {
        onToggle = () -> context.changed(Change.SAVE);
        view = MachineControls.switchable(context, () -> !stopped, this::setEnabled, running, active);
    }

    /** Cover-equipped machines can expose different activity and progress than their block lights. */
    public ControlPanel(PartContext context, Activity activity, Meters meters, Runnable onToggle, Runnable onStop) {
        var owner = context.owner();
        this.onToggle = onToggle;
        view = new MachineControl() {
            public boolean available() {
                return !owner.isRemoved() && (owner.getLevel() == null || context.canRead());
            }

            public boolean enabled() {
                return available() && !stopped;
            }

            public boolean setEnabled(boolean value) {
                if (context.canMutate() && context.revalidate()) {
                    ControlPanel.this.setEnabled(value);
                    if (!value && context.canMutate()) onStop.run();
                }
                return enabled();
            }

            public boolean running() {
                return available() && activity.running();
            }

            public boolean active() {
                return available() && activity.active();
            }

            public long progress() {
                return !available() ? 0 : activity.completed() ? 1 : meters.progress.getAsLong();
            }

            public long progressMax() {
                return !available() ? 0 : activity.completed() ? 1 : meters.maximum.getAsLong();
            }

            public long progressPerTick() {
                return active() ? meters.rate.getAsLong() : 0;
            }

            public long energy() {
                return available() ? meters.energy.getAsLong() : 0;
            }

            public long energyCapacity() {
                return available() ? meters.capacity.getAsLong() : 0;
            }

            public int externalSignal(Direction side) {
                return available() && side != null ? (signals >>> (side.ordinal() * 4)) & 15 : 0;
            }

            public boolean setExternalSignal(Direction side, int strength) {
                if (side == null || strength < 0 || strength > 15 || !context.canMutate() || !context.revalidate())
                    return false;
                if (externalSignal(side) != strength) {
                    int shift = side.ordinal() * 4;
                    signals = (signals & ~(15 << shift)) | (strength << shift);
                    context.changed(Change.INVENTORY);
                }
                return true;
            }
        };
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
        if (stopped != enabled) return;
        stopped = !enabled;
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
            var stack = host.getCover(side);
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
