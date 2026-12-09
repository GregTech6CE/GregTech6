package gregtech.bootstrap;

import gregtech.content.data.FluidCatalog;
import gregtech.content.data.FuelRecipeMaps;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.data.ModReferences;
import gregtech.engine.mod.ClassInitialization;

/**
 * Static data tables and prefix definitions every later phase reads. Both loaders run this once in
 * DATA; after that the holders are plain read-only state.
 */
public final class DataHolders {
    private DataHolders() {}

    public static void initialize() {
        ClassInitialization.ensure(ModReferences.class);
        gregtech.engine.prefix.PrefixRegistry.initialize();
        gregtech.engine.prefix.BlockPrefixRegistry.initialize();
        FluidCatalog.initialize();
        ClassInitialization.ensure(MachineRecipeMaps.class);
        ClassInitialization.ensure(FuelRecipeMaps.class);
        ClassInitialization.ensure(GregTechTags.class);
        GregTechTags.initialize();

        MaterialPrefix.verify();
        MaterialPrefixes.verify();
        FluidCatalog.verify();
        FuelRecipeMaps.verify();
        GregTechTags.verify();
    }
}
