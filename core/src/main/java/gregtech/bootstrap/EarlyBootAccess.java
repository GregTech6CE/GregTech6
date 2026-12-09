package gregtech.bootstrap;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reports the first access from each call site that has to force a holder's lazy initialization.
 * The DATA step calls the holders directly, so any warning means something ran before it.
 */
public final class EarlyBootAccess {
    private static final System.Logger LOGGER = System.getLogger("gt6ce.bootstrap");
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private EarlyBootAccess() {}

    public static void warn(String access, Class<?> owner) {
        String site = StackWalker.getInstance()
                .walk(frames -> frames.filter(frame -> !frame.getClassName().equals(EarlyBootAccess.class.getName())
                                && !frame.getClassName().equals(owner.getName()))
                        .findFirst()
                        .map(EarlyBootAccess::describe)
                        .orElse("unknown"));
        if (!REPORTED.add(site)) return;
        LOGGER.log(
                System.Logger.Level.WARNING,
                access + " before DATA completed at " + site,
                new Throwable("early holder access"));
    }

    private static String describe(StackWalker.StackFrame frame) {
        return frame.getClassName() + "." + frame.getMethodName() + "(" + frame.getFileName() + ":"
                + frame.getLineNumber() + ")";
    }
}
