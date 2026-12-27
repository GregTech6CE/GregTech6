package gregtech.api.platform.machine;

import java.util.function.Function;

/**
 * A host's private state and port declarations. Construct ordinary helpers directly and pass
 * dependencies as fields or constructor arguments. No component is attached or ticked automatically.
 */
public interface MachineParts {
    /**
     * Registers a {@link StoredPart} or {@link TrackedPart} under a stable ID, returning it for
     * the host to keep. The factory must return a fresh instance without accessing the world.
     * @throws IllegalStateException for duplicate, invalid, recursive or late installation,
     *         including an object implementing neither state interface
     */
    <P> P add(PartKey<P> key, Function<PartContext, P> create);

    /**
     * Installs the sole side resolver for this protocol. Does not register a native capability.
     * @throws IllegalStateException for duplicate, recursive or late installation
     */
    <A> void expose(PortKey<A> key, SidedPort<A> provider);
}
