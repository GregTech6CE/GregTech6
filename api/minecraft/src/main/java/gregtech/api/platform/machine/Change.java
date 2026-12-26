package gregtech.api.platform.machine;

/** Independent host notifications. Only {@link #INVENTORY} implies another flag. */
public enum Change {
    /** Mark persistent state dirty without notifying neighbours. */
    SAVE,
    /** Inventory and comparator update; also includes {@link #SAVE}. */
    INVENTORY,
    /** Update clients tracking the block. */
    TRACKING,
    /** Refresh open menus. */
    MENU,
    /** Refresh signal observers. */
    SIGNAL
}
