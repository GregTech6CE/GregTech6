package gregtech.api.platform.machine;

/**
 * A protocol explicitly exposed by one host. Its ID space is independent of {@link PartKey}.
 *
 * @param id explicit, lower-case resource identifier such as {@code example:coolant}
 * @param type non-primitive view type, identical for all queries of this ID
 * @param <A> API of the restricted view, not the backing component
 */
public record PortKey<A>(String id, Class<A> type) {
    /** @throws IllegalArgumentException for invalid identifiers or primitive types */
    public PortKey {
        Machines.checkKey(id, type);
    }
}
