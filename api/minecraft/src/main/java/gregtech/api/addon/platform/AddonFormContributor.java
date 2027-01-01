package gregtech.api.addon.platform;

/**
 * Declares existing items' intrinsic forms. List the provider in
 * {@code META-INF/services/gregtech.api.addon.platform.AddonFormContributor} on both sides.
 * This does not request generation of new items or register material amounts.
 */
public interface AddonFormContributor {
    /** The addon's loader mod ID. One provider per addon. */
    String addonId();

    /**
     * Called once on the common-setup worker, after item registration and before form freeze.
     * Use the registrar only in this callback. Invalid declarations abort startup.
     *
     * @param registrar collector for this addon
     */
    void register(FormRegistrar registrar);
}
