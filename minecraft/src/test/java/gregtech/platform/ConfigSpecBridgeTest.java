package gregtech.platform;

import gregtech.bridge.platform.ConfigSpecBridge;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.GregTechConfig;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.ModConfigSpec;
*///?} else {
import net.minecraftforge.common.ForgeConfigSpec;
//?}

/** Unit tests for {@link ConfigSpecBridge} across both loader config specs. */
final class ConfigSpecBridgeTest {
    private enum SampleMode {
        ALPHA,
        BETA,
        GAMMA
    }

    @Test
    void safeDefaultReadsAndMetadataWorkBeforeLoad() {
        ConfigSpecBridge.Builder builder = ConfigSpecBridge.createBuilder();
        builder.comment("Nested section header.").push("section");
        BooleanSupplier nestedFlag = builder.worldRestart().defineBoolean("flag", true, "Nested flag.");
        builder.pop();

        BooleanSupplier topFlag = builder.defineBoolean("general.enabled", false, "Top-level flag.");
        IntSupplier intValue = builder.defineIntInRange("limits.count", 42, 0, 100, "Count limit.", "Second line.");
        Supplier<SampleMode> enumValue = builder.defineEnum("modes.choice", SampleMode.BETA, "Mode choice.");
        Supplier<List<? extends String>> stringList =
                builder.worldRestart().defineStringList("filters.entries", "Allowed entries.", "Restart required.");

        ConfigSpecBridge.BuiltSpec spec = builder.build();

        assertTrue(nestedFlag.getAsBoolean());
        assertFalse(topFlag.getAsBoolean());
        assertEquals(42, intValue.getAsInt());
        assertEquals(SampleMode.BETA, enumValue.get());
        assertEquals(List.of(), stringList.get());

        ConfigSpecBridge.EntryMetadata nestedMeta = spec.metadata("section.flag");
        assertNotNull(nestedMeta);
        assertEquals(Boolean.TRUE, nestedMeta.defaultValue());
        assertNotNull(nestedMeta.comment());
        assertTrue(nestedMeta.comment().contains("Nested flag."));

        ConfigSpecBridge.EntryMetadata topMeta = spec.metadata("general.enabled");
        assertNotNull(topMeta);
        assertEquals(Boolean.FALSE, topMeta.defaultValue());
        assertNotNull(topMeta.comment());
        assertTrue(topMeta.comment().contains("Top-level flag."));

        ConfigSpecBridge.EntryMetadata intMeta = spec.metadata("limits.count");
        assertNotNull(intMeta);
        assertEquals(42, intMeta.defaultValue());
        assertNotNull(intMeta.comment());
        assertTrue(intMeta.comment().contains("Count limit."));
        assertTrue(intMeta.comment().contains("Second line."));

        ConfigSpecBridge.EntryMetadata enumMeta = spec.metadata("modes.choice");
        assertNotNull(enumMeta);
        assertEquals(SampleMode.BETA, enumMeta.defaultValue());
        assertNotNull(enumMeta.comment());
        assertTrue(enumMeta.comment().contains("Mode choice."));

        ConfigSpecBridge.EntryMetadata listMeta = spec.metadata("filters.entries");
        assertNotNull(listMeta);
        assertEquals(List.of(), listMeta.defaultValue());
        assertNotNull(listMeta.comment());
        assertTrue(listMeta.comment().contains("Allowed entries."));
        assertTrue(listMeta.comment().contains("Restart required."));

        assertNull(spec.metadata("missing.key"));
        assertNull(spec.metadata("section"));
        assertNull(spec.metadata(""));
        assertNull(spec.metadata(null));
    }

    @Test
    void gameRestartAndTranslationPropagateToNativeSpec() {
        ConfigSpecBridge.Builder builder = ConfigSpecBridge.createBuilder();
        BooleanSupplier restartOption =
                builder.gameRestart().defineBoolean("general.requires_restart", false, "Requires restart.");
        BooleanSupplier translatedOption = builder.translation("gt6ce.configuration.client.flag")
                .defineBoolean("client.flag", true, "Client option.");

        ConfigSpecBridge.BuiltSpec built = builder.build();
        assertFalse(restartOption.getAsBoolean());
        assertTrue(translatedOption.getAsBoolean());

//? if >=1.21.1 {
        /*ModConfigSpec nativeSpec = built.nativeSpec();
        assertNotNull(nativeSpec);
        ModConfigSpec.ValueSpec restartSpec =
                (ModConfigSpec.ValueSpec) nativeSpec.getSpec().get(List.of("general", "requires_restart"));
        assertNotNull(restartSpec);
        assertEquals(ModConfigSpec.RestartType.GAME, restartSpec.restartType());
        ModConfigSpec.ValueSpec translatedSpec =
                (ModConfigSpec.ValueSpec) nativeSpec.getSpec().get(List.of("client", "flag"));
        assertNotNull(translatedSpec);
        assertEquals("gt6ce.configuration.client.flag", translatedSpec.getTranslationKey());
*///?} else {
        ForgeConfigSpec nativeSpec = built.nativeSpec();
        assertNotNull(nativeSpec);
        ForgeConfigSpec.ValueSpec restartSpec =
                (ForgeConfigSpec.ValueSpec) nativeSpec.getSpec().get(List.of("general", "requires_restart"));
        assertNotNull(restartSpec);
        assertTrue(restartSpec.needsWorldRestart());
        ForgeConfigSpec.ValueSpec translatedSpec =
                (ForgeConfigSpec.ValueSpec) nativeSpec.getSpec().get(List.of("client", "flag"));
        assertNotNull(translatedSpec);
        assertEquals("gt6ce.configuration.client.flag", translatedSpec.getTranslationKey());
//?}
    }

    @Test
    void gregTechConfigPreservesGameRestartAndClientTranslationKeys() {
        ConfigSpecBridge.EntryMetadata u235Meta = GregTechConfig.SPEC.metadata("general.EasyU235Extraction");
        assertNotNull(u235Meta);
        assertEquals(Boolean.FALSE, u235Meta.defaultValue());
        assertNotNull(u235Meta.comment());
        assertTrue(u235Meta.comment().contains("Uranium-238"));

        ConfigSpecBridge.EntryMetadata formulasMeta =
                GregTechConfig.CLIENT_SPEC.metadata("tooltips.chemical_formulas");
        assertNotNull(formulasMeta);
        assertEquals(Boolean.TRUE, formulasMeta.defaultValue());

        ConfigSpecBridge.EntryMetadata emiFocusMeta =
                GregTechConfig.CLIENT_SPEC.metadata("compat.emi_focus_lookup");
        assertNotNull(emiFocusMeta);
        assertEquals(Boolean.TRUE, emiFocusMeta.defaultValue());
        assertNotNull(emiFocusMeta.comment());
        assertTrue(emiFocusMeta.comment().contains("EMI"));

//? if >=1.21.1 {
        /*ModConfigSpec.ValueSpec u235Spec = (ModConfigSpec.ValueSpec)
                GregTechConfig.SPEC.nativeSpec().getSpec().get(List.of("general", "EasyU235Extraction"));
        assertNotNull(u235Spec);
        assertEquals(ModConfigSpec.RestartType.GAME, u235Spec.restartType());

        ModConfigSpec.ValueSpec formulasSpec = (ModConfigSpec.ValueSpec)
                GregTechConfig.CLIENT_SPEC.nativeSpec().getSpec().get(List.of("tooltips", "chemical_formulas"));
        assertNotNull(formulasSpec);
        assertEquals("gt6ce.configuration.tooltips.chemical_formulas", formulasSpec.getTranslationKey());

        ModConfigSpec.ValueSpec emiFocusSpec = (ModConfigSpec.ValueSpec)
                GregTechConfig.CLIENT_SPEC.nativeSpec().getSpec().get(List.of("compat", "emi_focus_lookup"));
        assertNotNull(emiFocusSpec);
        assertEquals("gt6ce.configuration.compat.emi_focus_lookup", emiFocusSpec.getTranslationKey());
*///?} else {
        ForgeConfigSpec.ValueSpec u235Spec = (ForgeConfigSpec.ValueSpec)
                GregTechConfig.SPEC.nativeSpec().getSpec().get(List.of("general", "EasyU235Extraction"));
        assertNotNull(u235Spec);
        assertTrue(u235Spec.needsWorldRestart());

        ForgeConfigSpec.ValueSpec formulasSpec = (ForgeConfigSpec.ValueSpec)
                GregTechConfig.CLIENT_SPEC.nativeSpec().getSpec().get(List.of("tooltips", "chemical_formulas"));
        assertNotNull(formulasSpec);
        assertEquals("gt6ce.configuration.tooltips.chemical_formulas", formulasSpec.getTranslationKey());

        ForgeConfigSpec.ValueSpec emiFocusSpec = (ForgeConfigSpec.ValueSpec)
                GregTechConfig.CLIENT_SPEC.nativeSpec().getSpec().get(List.of("compat", "emi_focus_lookup"));
        assertNotNull(emiFocusSpec);
        assertEquals("gt6ce.configuration.compat.emi_focus_lookup", emiFocusSpec.getTranslationKey());
//?}
    }
}
