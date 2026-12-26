package gregtech.api.platform.machine;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/**
 * Embedded runtime for one block entity. Drive it from the host's native callbacks on the owning
 * thread. The runtime is not a ticker, a block entity factory or a network transport.
 */
public interface MachineRuntime {
    /** Private assembly and dependency lookup, not an external discovery API. */
    MachineParts parts();

    /** Host access to the same mutation checks and notifications used by parts. */
    PartContext context();

    /**
     * Freeze topology and storage versions after construction, before state I/O or world attachment.
     * Discard the instance if validation fails. Repeated calls after success are harmless.
     */
    void seal();

    /**
     * Attach once the host is the current loaded entity, after the initial load if one exists.
     * Attaching a new host accepts its defaults. Repeated or inapplicable notifications are
     * ignored. Failed attachment unwinds successful links and throws {@link IllegalStateException}.
     */
    void attach();

    /** Close access before unlinking. Repeated notifications are harmless; removal is permanent. */
    void detach(DetachReason reason);

    /**
     * Runs the host's step once if live on this server thread and level. Re-entry throws
     * {@link IllegalStateException}. Pending notifications are finalized even on exceptional exit.
     */
    void serverTick(ServerLevel level, ServerStep step);

    /**
     * Returns null for a missing, denied or inactive port. Conflicting types throw
     * {@link IllegalStateException}. A null face is an explicit unsided request.
     */
    <A> @Nullable A port(PortKey<A> key, @Nullable Direction face);

    /**
     * Writes only {@code gt.machine}, even when unloaded. An owner implementing {@link StoredPart}
     * receives a separate body section, after all installed parts.
     */
    void save(StateWriter out);

    /**
     * Restores a full local snapshot, never a tracking update. Migrates sections before applying any;
     * missing sections receive defaults. Successful live server reloads call {@link MachineEffects#afterReload()}.
     * Invalid input is logged; an existing valid snapshot is restored when possible, otherwise the
     * original data is preserved in quarantine. Reattach after correcting a quarantined load.
     * State I/O must not be re-entered. Never load in a server step, batch or notification callback.
     * @throws IllegalArgumentException for a tracking-only update passed to this entry point
     */
    void load(StateReader in);

    /** True when state could not be restored. Do not run, drop or export contents in this state. */
    boolean isQuarantined();

    /** Writes only explicitly tracked part views to {@code gt.tracking}. */
    void writeTracking(StateWriter out);

    /** Applies present tracking sections on the receiving side only; omitted parts stay untouched. */
    void readTracking(StateReader in);
}
