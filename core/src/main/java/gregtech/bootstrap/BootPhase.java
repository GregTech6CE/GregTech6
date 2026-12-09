package gregtech.bootstrap;

/** Ordered startup phases shared by both loaders; later phases may be skipped but never revisited. */
public enum BootPhase {
    NEW,
    BIND,
    DATA,
    MATERIALS,
    CONTENT,
    SUBMIT,
    COMPOSITIONS,
    FORMS,
    RECIPES,
    ADDONS,
    VERIFY,
    MAIN_THREAD,
    LOAD_COMPLETE
}
