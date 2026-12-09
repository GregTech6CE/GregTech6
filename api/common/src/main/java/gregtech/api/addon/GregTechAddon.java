/* SPDX-License-Identifier: LGPL-3.0-or-later */

package gregtech.api.addon;

/** One addon, identified by the loader mod id it registers from its mod constructor. */
public interface GregTechAddon {
    /** The addon's own loader mod ID. Register during the addon's mod constructor. */
    String id();

    /**
     * Called once after GT material/item linking and built-in machine recipes are ready.
     *
     * <p>Runs on an FML commonSetup worker thread, exactly once, after the built-in machine recipes
     * (including their fallback rows) and before the main-thread setup queue runs. The registries are
     * frozen at that point. Addons that need to change non-thread-safe vanilla structures (dispenser
     * behavior, composter, flower pot, brewing) must do so from their own
     * {@code FMLCommonSetupEvent.enqueueWork} callback.</p>
     */
    void onRecipesReady(Context context);

    /** Loader-neutral lifecycle information; Minecraft stacks remain platform types. */
    record Context(String platform, String minecraftVersion) {
        /**
         * Monotonic API version code ({@code major * 1000 + minor}) for an optional feature branch.
         * Compatibility is the loader version range.
         *
         * @deprecated Declare loader dependency ranges and compile against the matching SDK instead of
         *     branching on this integer version code at runtime.
         */
        @Deprecated(since = "1.12.0", forRemoval = true)
        @SuppressWarnings("removal")
        public int apiVersion() { return GregTechAddons.apiVersion(); }
    }
}
