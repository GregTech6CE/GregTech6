package gregtech.api.platform.machine;

/** Whether a machine resource operation previews or commits a transfer. */
public enum TransferMode {
    /** Predict the result from the current state, without reserving resources or notifying observers. */
    SIMULATE,
    /** Check access and capacity again, then transfer only the reported amount. */
    EXECUTE
}
