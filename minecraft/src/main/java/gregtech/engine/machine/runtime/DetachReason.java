package gregtech.engine.machine.runtime;

/** Explicit reason supplied by the host. A generic removal callback does not imply block destruction. */
public enum DetachReason {
    /** Reversible suspension, including cleanup after a failed attach. Never drop contents. */
    UNLOAD,
    /** Terminal removal. The host, not the runtime, performs any one-time drop settlement. */
    REMOVE
}
