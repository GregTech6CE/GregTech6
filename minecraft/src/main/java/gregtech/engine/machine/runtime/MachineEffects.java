package gregtech.engine.machine.runtime;

import java.util.Set;

/** Called by the runtime; the host owns native effects, menus and platform caches. */
public interface MachineEffects {
    /** Delivers a non-empty immutable batch to the live server host. Recheck liveness after world callbacks. */
    void flushChanges(Set<Change> changes);

    default void detached(net.minecraft.server.level.ServerLevel level) {}

    /** Immediately invalidate cached capability views. Listeners may query the new state synchronously. */
    void invalidatePorts();
}
