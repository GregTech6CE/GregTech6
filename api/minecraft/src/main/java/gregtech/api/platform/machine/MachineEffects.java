package gregtech.api.platform.machine;

import java.util.Set;

/** Called by the runtime; the host owns native effects, menus and platform caches. */
public interface MachineEffects {
    /** Delivers a non-empty immutable batch to the live server host. Recheck liveness after world callbacks. */
    void flushChanges(Set<Change> changes);

    /** Immediately invalidate cached capability views. Listeners may query the new state synchronously. */
    void invalidatePorts();

    /**
     * Called once after a successful full reload on a live server host, with access reopened and
     * ports invalidated. Refresh derived observers as needed; initial loads and rollbacks do not notify.
     */
    default void afterReload() {}
}
