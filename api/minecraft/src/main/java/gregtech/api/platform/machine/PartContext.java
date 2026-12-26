package gregtech.api.platform.machine;

import net.minecraft.world.level.block.entity.BlockEntity;

/** Live connection to the owning block entity. Not a world snapshot or permission grant. */
public interface PartContext {
    /** The actual host, also during construction and while unloaded. */
    BlockEntity owner();

    /** True only on the server thread for an attached, loaded and current host outside state restoration. */
    boolean canMutate();

    /**
     * Reports a committed change on the server. Coalesced during a server step, immediate otherwise;
     * ignored when {@link #canMutate()} is false. This does not mutate the part for the caller.
     */
    void changed(Change change);

    /** After changing access rules, immediately expire cached ports. Not for ordinary amount changes. */
    void invalidatePorts();
}
