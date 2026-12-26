package gregtech.api.platform.machine;

import java.util.Optional;
import java.util.function.Function;

/**
 * A single host's private assembly table. Keep the returned parts as ordinary fields. Lookups
 * use IDs and check the exact declared type; conflicting types throw {@link IllegalStateException}.
 */
public interface MachineParts {
    /**
     * Calls the factory once. It must return a new, non-null part of the declared type and may
     * only look up earlier parts. Do not access the world or invoke host behaviour during assembly.
     * @throws IllegalStateException for duplicate, invalid, recursive or late installation
     */
    <P> P add(PartKey<P> key, Function<PartContext, P> create);

    /** Returns an installed part or throws {@link IllegalStateException} for a missing dependency. */
    <P> P require(PartKey<P> key);

    /** Empty only for a missing ID. Never constructs or resolves a dependency lazily. */
    <P> Optional<P> find(PartKey<P> key);

    /**
     * Installs the sole side resolver for this protocol. Does not register a native capability.
     * @throws IllegalStateException for duplicate, recursive or late installation
     */
    <A> void expose(PortKey<A> key, SidedPort<A> provider);
}
