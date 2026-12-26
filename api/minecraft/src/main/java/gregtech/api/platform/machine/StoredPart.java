package gregtech.api.platform.machine;

/** Optional machine part role for local, persistent state. Not used for tracking updates. */
public interface StoredPart {
    /**
     * Positive schema version for this part's data (or the owner's body). Fixed at seal time.
     * A newer version in storage is rejected before loading any part.
     */
    default int storageVersion() {
        return 1;
    }

    /**
     * Converts one complete section from {@code fromVersion} to {@code fromVersion + 1}.
     * Write the complete next section, using {@link StateWriter#copyFrom} for unchanged fields.
     * Never mutate the machine or world here. Missing sections use load defaults, not migrations.
     * The default rejects older versions.
     */
    default void migrate(int fromVersion, StateReader oldData, StateWriter nextData) {
        throw new IllegalArgumentException("No migration from version " + fromVersion);
    }

    /** Writes a complete snapshot of this part only. Must also work without a world. */
    void save(StateWriter out);

    /**
     * Restores this same instance from a complete snapshot, resetting missing optional fields to
     * defaults. Reject invalid data by throwing; never perform world actions or send notifications.
     */
    void load(StateReader in);
}
