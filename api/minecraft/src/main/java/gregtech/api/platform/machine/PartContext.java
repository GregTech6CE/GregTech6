package gregtech.api.platform.machine;

import net.minecraft.world.level.block.entity.BlockEntity;

/** Live connection to the owning block entity. Not a world snapshot or permission grant. */
public interface PartContext {
    /** The actual host, also during construction and while unloaded. */
    BlockEntity owner();

    /**
     * Whether a held view can read this current, attached instance on the owning side outside
     * state I/O. Includes client display access; never use this check to authorize a transfer.
     */
    default boolean canRead() {
        return canMutate();
    }

    /** True only on the server thread for an attached, loaded and current host outside state I/O. */
    boolean canMutate();

    /**
     * Runs a synchronous server operation only if {@link #canMutate()} is true. The machine runtime
     * coalesces changes until the outermost batch or server step exits, including on exceptional exit.
     * Not a transaction: committed writes are not undone. Recheck liveness after external callbacks.
     */
    default void batch(Runnable operation) {
        if (canMutate()) operation.run();
    }

    /**
     * Reports a committed change on the server. Coalesced during a server step or batch, immediate otherwise;
     * ignored when {@link #canMutate()} is false. This does not mutate the part for the caller.
     */
    void changed(Change change);

    /** After changing access rules, immediately expire cached ports. Not for ordinary amount changes. */
    void invalidatePorts();
}
