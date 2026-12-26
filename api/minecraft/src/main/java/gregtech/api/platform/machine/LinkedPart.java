package gregtech.api.platform.machine;

/** Optional role for parts with world subscriptions or other temporary links. */
public interface LinkedPart {
    /** Establish links in installation order, before writes open. Clean up own partial work if this throws. */
    void attach();

    /** Release successful links in reverse order, with all external access already closed. */
    void detach(DetachReason reason);
}
