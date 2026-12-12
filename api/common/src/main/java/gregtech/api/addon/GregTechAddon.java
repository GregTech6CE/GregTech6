package gregtech.api.addon;

/** One addon, identified by the loader mod id it registers from its mod constructor. */
public interface GregTechAddon {
    /** The addon's own loader mod ID. Register during the addon's mod constructor. */
    String id();

    /**
     * Called once on a common-setup worker thread after GT links materials to items and registers
     * the common-setup machine recipes. Queue changes to non-thread-safe vanilla state through
     * your own {@code FMLCommonSetupEvent.enqueueWork} listener.
     *
     * <p>The built-in centrifuge rows for vanilla eggs, GT eggs, slime balls and sticky goo
     * are registered later through {@code FMLLoadCompleteEvent.enqueueWork}. A conflicting addon
     * row registered here can prevent a later row from being added. Among usable rows in the
     * same lookup group, earlier registration breaks priority ties. Server datapack recipes
     * are also applied later.
     *
     * <p>After callbacks return, GT still checks exclusive machine outputs, resolves structure
     * blocks and validates multiblocks. A failed check can still abort startup.
     */
    void onRecipesReady(Context context);

    /** Loader-neutral lifecycle information; Minecraft stacks remain platform types. */
    record Context(String platform, String minecraftVersion) {}
}
