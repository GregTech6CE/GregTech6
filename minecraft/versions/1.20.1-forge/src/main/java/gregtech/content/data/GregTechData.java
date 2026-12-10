package gregtech.content.data;

/**
 * One-shot bootstrap for GT6-style data tables (CS, TD, OP, RM, ...).
 * Call before material item registration.
 */
public final class GregTechData {
    private GregTechData() {}

    public static void init() {
        GregTechTags.bootstrap();
        AspectReferences.bootstrap();
        OreDictionaryNames.bootstrap();
        MaterialPrefixes.bootstrap();
        MachineRecipeMaps.bootstrap();
        FuelRecipeMaps.bootstrap();
        RegisteredFluids.bootstrap();
        ItemReferences.bootstrap();
        BlockIcons.bootstrap();
        ModReferences.UNKNOWN.getClass(); // ensure MD static holder
    }
}
