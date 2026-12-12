package gregtech.api.internal;

import java.util.Arrays;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * Internal: not part of the addon contract; may change without notice.
 * One-time bind, lock-free read. The first bind owns the implementation; a later bind fails
 * with the first binder's class and a cause carrying its call stack.
 * GregTech installs the platform services; addons must not call {@code bind}.
 */
@ApiStatus.Internal
public final class InstalledService<T> {
    private volatile @Nullable T value;
    private @Nullable Throwable firstBind;

    public synchronized void bind(T implementation, String missingArgument, String alreadyInstalled) {
        if (implementation == null) throw new IllegalArgumentException(missingArgument);
        if (firstBind != null) {
            String caller = Arrays.stream(firstBind.getStackTrace())
                    .filter(frame -> !frame.getClassName().startsWith("gregtech.api."))
                    .findFirst().map(StackTraceElement::toString).orElse("unknown");
            throw new IllegalStateException(alreadyInstalled + " (first bound by " + caller + ")", firstBind);
        }
        firstBind = new Throwable("first bind");
        value = implementation;
    }

    /** True once a service has been bound. */
    public boolean isBound() {
        return value != null;
    }

    public T get(String missing) {
        T installed = value;
        if (installed == null) throw new IllegalStateException(missing);
        return installed;
    }
}
