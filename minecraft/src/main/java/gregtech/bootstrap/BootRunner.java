package gregtech.bootstrap;

import com.mojang.logging.LogUtils;
import gregtech.engine.mod.GregTechIdentity;
import org.slf4j.Logger;

/**
 * Executes named boot steps in phase order, timing each one and appending it to the boot trace.
 * A failed step is logged with its phase and step and rethrown as {@link IllegalStateException}.
 */
public final class BootRunner {
    public static final String TRACE_PROPERTY = "gt6ce.bootTrace";

    private static final BootRunner INSTANCE = new BootRunner();
    private static final Logger LOGGER = LogUtils.getLogger();

    private final BootTimeline timeline = BootTimeline.instance();
    private final boolean trace = Boolean.getBoolean(TRACE_PROPERTY);

    private BootRunner() {}

    public static BootRunner instance() {
        return INSTANCE;
    }

    public BootTimeline timeline() {
        return timeline;
    }

    public InitializationStep step(String name, Runnable action) {
        return new NamedStep(name, action);
    }

    public void phase(BootPhase phase, InitializationStep... steps) {
        timeline.advance(phase);
        for (InitializationStep step : steps) {
            String name = step instanceof NamedStep named
                    ? named.name()
                    : step.getClass().getSimpleName();
            run(phase, name, step);
        }
    }

    private void run(BootPhase phase, String name, Runnable action) {
        long started = System.nanoTime();
        try {
            action.run();
        } catch (RuntimeException failure) {
            LOGGER.error("[{}] {} initialization failed at {}", GregTechIdentity.MOD_ID, phase, name, failure);
            throw new IllegalStateException(phase + " initialization failed: " + name, failure);
        }
        long millis = (System.nanoTime() - started) / 1_000_000L;
        String line = phase + " " + name + " thread=" + Thread.currentThread().getName() + " ms=" + millis;
        BootDump.record(line);
        if (trace) LOGGER.info("[boot] {}", line);
        else LOGGER.debug("[boot] {}", line);
    }

    private record NamedStep(String name, Runnable action) implements InitializationStep {
        @Override
        public void run() {
            action.run();
        }
    }
}
