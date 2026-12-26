package gregtech.api.platform.machine;

/** Optional machine part role for client-visible state, independent of world persistence. */
public interface TrackedPart {
    /** Writes only fields needed for client display, not a persistent machine snapshot. */
    void writeTracking(StateWriter out);

    /** Updates the local display without running server logic. Omitted fields do not imply a reset. */
    void readTracking(StateReader in);
}
