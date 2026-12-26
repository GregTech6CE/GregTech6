package gregtech.api.platform.machine;

/** Optional machine part role for local, persistent state. Not used for tracking updates. */
public interface StoredPart {
    /** Writes a complete snapshot of this part only. Must also work without a world. */
    void save(StateWriter out);

    /**
     * Restores this same instance from a complete snapshot, resetting missing optional fields to
     * defaults. Reject invalid data by throwing; never perform world actions or send notifications.
     */
    void load(StateReader in);
}
