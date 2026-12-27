package gregtech.api.platform.machine;

/**
 * Stable private identity of a storage or tracking section within a host. The declared type
 * checks the binding; changing it does not create a second slot. Not a public port.
 *
 * @param id explicit, lower-case resource identifier such as {@code example:line/feed}
 * @param type non-primitive component type
 * @param <P> component API or class
 */
public record PartKey<P>(String id, Class<P> type) {
    /** @throws IllegalArgumentException for invalid identifiers or primitive types */
    public PartKey {
        Machines.checkKey(id, type);
    }
}
