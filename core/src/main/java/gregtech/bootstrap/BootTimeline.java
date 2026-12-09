package gregtech.bootstrap;

import java.util.Objects;

/**
 * Tracks which startup phase the orchestrator has reached. The production orchestrator uses
 * {@link #instance()}; tests create their own instance and never reset a shared one.
 */
public final class BootTimeline {
    private static final BootTimeline INSTANCE = new BootTimeline();

    private BootPhase current = BootPhase.NEW;
    private boolean orchestrating;

    public static BootTimeline instance() {
        return INSTANCE;
    }

    public BootPhase current() {
        return current;
    }

    /** Enters {@code next}; phases may be skipped but cannot move backwards. */
    public void advance(BootPhase next) {
        Objects.requireNonNull(next, "next");
        if (next.ordinal() < current.ordinal()) {
            throw new IllegalStateException("Cannot move boot phase back from " + current + " to " + next);
        }
        current = next;
        orchestrating = true;
    }

    /**
     * Asserts that the orchestrator has reached at least {@code minimum}. Before the first
     * {@link #advance} the timeline is not orchestrating and the check is a no-op, so unit tests
     * can exercise isolated code.
     */
    public void require(BootPhase minimum, String what) {
        if (!orchestrating) return;
        if (current.ordinal() < minimum.ordinal()) {
            throw new IllegalStateException(
                    what + " requires phase " + minimum + " or later, but the boot is at " + current);
        }
    }

    /** Asserts that the orchestrator has not reached {@code limit}; a no-op before orchestration. */
    public void requireBefore(BootPhase limit, String what) {
        if (!orchestrating) return;
        if (current.ordinal() >= limit.ordinal()) {
            throw new IllegalStateException(
                    what + " must run before phase " + limit + ", but the boot is at " + current);
        }
    }
}
