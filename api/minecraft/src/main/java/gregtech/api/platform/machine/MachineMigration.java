package gregtech.api.platform.machine;

import java.util.Map;
import java.util.Set;

/**
 * One immutable step in the host's stored part layout, supplied to {@link MachineRuntime#seal(java.util.List)}.
 * Only storage keys change. Each section keeps its own version and contents for {@link StoredPart#migrate};
 * no part receives access to another part's data. Port keys and tracking updates are not migrated.
 *
 * @param fromVersion positive source version of {@code gt.machine}; the next version is one higher
 * @param renamedParts old to new namespaced IDs of stored parts, copied on construction. IDs not
 *                     listed stay unchanged. Use separate steps for successive renames.
 */
public record MachineMigration(int fromVersion, Map<String, String> renamedParts) {
    /**
     * @throws IllegalArgumentException for an invalid version or ID, repeated destination or an ID
     *         used both as source and destination in the same step
     */
    public MachineMigration {
        if (fromVersion < 1 || fromVersion == Integer.MAX_VALUE)
            throw new IllegalArgumentException("Invalid machine source version " + fromVersion);
        renamedParts = Map.copyOf(renamedParts);
        if (Set.copyOf(renamedParts.values()).size() != renamedParts.size())
            throw new IllegalArgumentException("Duplicate machine migration destination: " + renamedParts);
        for (var entry : renamedParts.entrySet()) {
            Machines.checkId(entry.getKey());
            Machines.checkId(entry.getValue());
            if (renamedParts.containsKey(entry.getValue()))
                throw new IllegalArgumentException("Conflicting machine migration ID " + entry.getValue());
        }
    }
}
