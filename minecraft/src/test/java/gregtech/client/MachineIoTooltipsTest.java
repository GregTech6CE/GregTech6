package gregtech.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.energy.EnergyType;
import gregtech.api.material.GTMaterial;
import gregtech.api.mod.ModData;
import gregtech.content.multiblock.OriginalAdvancedControllerData;
import gregtech.content.multiblock.OriginalLargeRecipeMachineData;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.machine.BasicMachineParameters;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.DieselEngineSpec;
import gregtech.engine.machine.MachineControllerKind;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.RecipeMap;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for machine and engine IO tooltip alignment with original GT6 auto rules. */
class MachineIoTooltipsTest {
    private static final List<String> IO_ROW_KEYS =
            List.of("gt.lang.item.input", "gt.lang.item.output", "gt.lang.fluid.input", "gt.lang.fluid.output");

    @BeforeAll
    static void initMaterials() {
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this JVM already bound loader presence.
        }
        gregtech.content.data.MaterialPrefixes.bootstrap();
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
    }

    @Test
    void tooltipHelperAutoLabelOmitsNonAutoSuffix() {
        assertEquals("", TooltipHelper.autoLabel(-1, FaceConfig.LEFT));
        assertEquals("", TooltipHelper.autoLabel(FaceConfig.RIGHT, FaceConfig.LEFT));
        assertFalse(TooltipHelper.autoLabel(FaceConfig.LEFT, FaceConfig.LEFT).isEmpty());
    }

    @Test
    void tooltipHelperIoLineMarksOnlyAutoSideAndCollapsesAllSixFaces() {
        int mask = (1 << FaceConfig.LEFT) | (1 << FaceConfig.TOP);
        Component sided = TooltipHelper.ioLine("items_in", mask, FaceConfig.LEFT, ChatFormatting.GREEN);
        assertNotNull(sided);
        List<String> sidedKeys = translationKeys(sided);
        assertTrue(sidedKeys.contains("gt.lang.face.top"));
        assertTrue(sidedKeys.contains("gt.lang.face.left"));
        assertEquals(
                1, sidedKeys.stream().filter("tooltip.gt6ce.ui.auto"::equals).count());
        assertFalse(sidedKeys.contains("tooltip.gt6ce.ui.no_auto"));

        Component allNoAuto = TooltipHelper.ioLine("fluids_in", 63, -1, ChatFormatting.GREEN);
        assertNotNull(allNoAuto);
        List<String> allNoAutoKeys = translationKeys(allNoAuto);
        assertTrue(allNoAutoKeys.contains("gt.lang.face.any"));
        assertFalse(allNoAutoKeys.contains("tooltip.gt6ce.ui.no_auto"));
        assertFalse(allNoAutoKeys.contains("tooltip.gt6ce.ui.auto"));

        Component allWithAuto = TooltipHelper.ioLine("fluids_out", 63, FaceConfig.BACK, ChatFormatting.RED);
        assertNotNull(allWithAuto);
        List<String> allWithAutoKeys = translationKeys(allWithAuto);
        assertTrue(allWithAutoKeys.contains("gt.lang.face.back"));
        assertTrue(allWithAutoKeys.contains("tooltip.gt6ce.ui.auto_any"));
        assertFalse(allWithAutoKeys.contains("tooltip.gt6ce.ui.no_auto"));
    }

    @Test
    void dieselEngineTooltipOmitsRedundantFluidIoLines() {
        GTMaterial invar = validMaterial();
        var spec = new DieselEngineSpec("engine_diesel_invar", invar, 1, 64, 64, 6.0F, 6.0F);

        List<Component> lines = new ArrayList<>();
        EngineTooltips.appendDiesel(spec, lines);

        for (String ioKey : IO_ROW_KEYS) {
            assertFalse(containsKey(lines, ioKey), "Diesel engine should not emit " + ioKey);
        }
        assertTrue(containsKey(lines, "tooltip.gt6ce.engine.diesel.faces"));
        assertFalse(containsKey(lines, "tooltip.gt6ce.ui.no_auto"));
    }

    @Test
    void largeRecipeMachineTooltipOmitsRedundantIoLines() {
        String mapKey = "test.tooltip.large_sluice";
        RecipeMap map = new RecipeMap(RecipeMapSpec.builder(mapKey, "Large Sluice", "gui/test")
                .items(1, 2, 1)
                .fluids(1, 1, 1)
                .build());
        try {
            BasicMachineSpec spec = machineSpec(
                    "largesluice_titanium",
                    "largesluice",
                    map,
                    MachineControllerKind.LARGE_RECIPE,
                    FaceConfig.from(OriginalLargeRecipeMachineData.faces("largesluice")),
                    OriginalLargeRecipeMachineData.structureKeys("largesluice"));
            List<Component> lines = new ArrayList<>();
            LargeRecipeMachineTooltips.append(spec, lines);

            for (String ioKey : IO_ROW_KEYS) {
                assertFalse(containsKey(lines, ioKey), "Large recipe controller should not emit " + ioKey);
            }
            assertFalse(containsKey(lines, "tooltip.gt6ce.ui.no_auto"));
            assertFalse(containsKey(lines, "tooltip.gt6ce.ui.auto_any"));
        } finally {
            RecipeMap.unregister(mapKey);
        }
    }

    @Test
    void advancedControllerTooltipOmitsRedundantIoLines() {
        String mapKey = "test.tooltip.fusion_reactor";
        RecipeMap map = new RecipeMap(RecipeMapSpec.builder(mapKey, "Fusion", "gui/test")
                .items(2, 6, 1)
                .fluids(2, 6, 0)
                .build());
        try {
            BasicMachineSpec spec = machineSpec(
                    "fusion_reactor_main",
                    "fusionreactor",
                    map,
                    MachineControllerKind.BASIC,
                    FaceConfig.from(OriginalAdvancedControllerData.faces("fusionreactor")),
                    OriginalAdvancedControllerData.structureKeys("fusionreactor"));
            List<Component> lines = new ArrayList<>();
            AdvancedControllerTooltips.append(spec, lines);

            for (String ioKey : IO_ROW_KEYS) {
                assertFalse(containsKey(lines, ioKey), "Advanced controller should not emit " + ioKey);
            }
            assertFalse(containsKey(lines, "tooltip.gt6ce.ui.no_auto"));
            assertFalse(containsKey(lines, "tooltip.gt6ce.ui.auto_any"));
        } finally {
            RecipeMap.unregister(mapKey);
        }
    }

    @Test
    void singleBlockAllFacesWithoutAutoOmitsNoAutoSuffix() {
        String mapKey = "test.tooltip.oven";
        RecipeMap map = new RecipeMap(RecipeMapSpec.builder(mapKey, "Furnace", "gui/test")
                .items(1, 1, 1)
                .fluids(1, 1, 0)
                .build());
        try {
            FaceConfig faces = new FaceConfig(
                    1 << FaceConfig.LEFT,
                    1 << FaceConfig.RIGHT,
                    63,
                    63,
                    1 << FaceConfig.BOTTOM,
                    0,
                    FaceConfig.LEFT,
                    FaceConfig.RIGHT,
                    -1,
                    -1);
            BasicMachineSpec spec =
                    machineSpec("oven_steel", "oven", map, MachineControllerKind.BASIC, faces, List.of());
            List<Component> lines = new ArrayList<>();
            BasicMachineSourceTooltips.append(spec, lines);

            assertTrue(containsKey(lines, "gt.lang.fluid.input"));
            assertTrue(containsKey(lines, "gt.lang.fluid.output"));
            assertTrue(containsKey(lines, "gt.lang.face.any"));
            assertFalse(containsKey(lines, "tooltip.gt6ce.ui.no_auto"));
        } finally {
            RecipeMap.unregister(mapKey);
        }
    }

    @Test
    void energyInputParenthesesAndCommasStayWhite() {
        String mapKey = "test.tooltip.oven_energy_style";
        RecipeMap map = new RecipeMap(RecipeMapSpec.builder(mapKey, "Furnace", "gui/test")
                .items(1, 1, 1)
                .fluids(1, 1, 0)
                .build());
        try {
            FaceConfig faces = new FaceConfig(
                    1 << FaceConfig.LEFT,
                    1 << FaceConfig.RIGHT,
                    63,
                    63,
                    1 << FaceConfig.BOTTOM,
                    0,
                    FaceConfig.LEFT,
                    FaceConfig.RIGHT,
                    -1,
                    -1);
            var spec = new BasicMachineSpec(
                    "oven_steel",
                    "gt6ce",
                    "oven",
                    new BasicMachineSpec.Casing(validMaterial(), 6.0F, 6.0F),
                    map,
                    new BasicMachineSpec.Energy(
                            EnergyType.HU, 1, 32, 0, new BasicMachineSpec.InputRange(16, 64, false)),
                    new BasicMachineSpec.Processing(1, 10000, true, false, false, true, 0, false, false),
                    new BasicMachineSpec.Layout(
                            MachineControllerKind.BASIC,
                            faces,
                            List.of(),
                            BasicMachineParameters.IoPorts.NONE,
                            List.of(),
                            false,
                            false),
                    null);
            List<Component> lines = new ArrayList<>();
            BasicMachineSourceTooltips.append(spec, lines);

            Component energyLine = lines.stream()
                    .filter(line -> translationKeys(line).contains("gt.lang.energy.input"))
                    .findFirst()
                    .orElseThrow();
            assertEquals(
                    ChatFormatting.WHITE.getColor(),
                    energyLine
                            .getSiblings()
                            .get(energyLine.getSiblings().size() - 1)
                            .getStyle()
                            .getColor()
                            .getValue());
        } finally {
            RecipeMap.unregister(mapKey);
        }
    }

    @Test
    void labelAndSectionHeaderHelpersPreserveKeyDetectionAndDirectionFallback() {
        Component label = TooltipHelper.label("gt.lang.recipes", ChatFormatting.AQUA);
        Component header = TooltipHelper.sectionHeader("gt.lang.structure", ChatFormatting.AQUA);
        assertEquals(List.of("tooltip.gt6ce.ui.label_colon", "gt.lang.recipes"), translationKeys(label));
        assertEquals(List.of("tooltip.gt6ce.ui.section_header", "gt.lang.structure"), translationKeys(header));
        assertTrue(CommonBlockTooltips.containsKey(List.of(label), "gt.lang.recipes"));
        assertTrue(CommonBlockTooltips.containsKey(List.of(header), "gt.lang.structure"));

        assertEquals(List.of("tooltip.gt6ce.ui.direction.unknown"), translationKeys(TooltipHelper.dirComponent(-1)));

        String meta = new String(
                gregtech.bridge.resource.BuiltInPackResources.packMcmetaBytes(15, "pack.gt6ce.block_loot.description"),
                java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(meta.contains("\"pack_format\":15"));
        assertTrue(meta.contains("\"description\":{\"translate\":\"pack.gt6ce.block_loot.description\"}"));
    }

    @Test
    void noAutoTranslationKeyIsRemovedFromBothLocales() throws IOException {
        for (String resource : new String[] {"/assets/gt6ce/lang/en_us.json", "/assets/gt6ce/lang/zh_cn.json"}) {
            var entries = new HashMap<String, String>();
            try (InputStream in = MachineIoTooltipsTest.class.getResourceAsStream(resource)) {
                assertNotNull(in, resource);
                Language.loadFromJson(in, entries::put);
            }
            assertFalse(entries.containsKey("tooltip.gt6ce.ui.no_auto"), resource);
        }
    }

    private static GTMaterial validMaterial() {
        GTMaterial mat = mock(GTMaterial.class);
        when(mat.isValid()).thenReturn(true);
        return mat;
    }

    private static BasicMachineSpec machineSpec(
            String id,
            String name,
            RecipeMap map,
            MachineControllerKind kind,
            FaceConfig faces,
            List<String> structureKeys) {
        return new BasicMachineSpec(
                id,
                "gt6ce",
                name,
                new BasicMachineSpec.Casing(validMaterial(), 6.0F, 6.0F),
                map,
                new BasicMachineSpec.Energy(EnergyType.RU, 1, 64, 0, new BasicMachineSpec.InputRange(64, 64, false)),
                new BasicMachineSpec.Processing(1, 10000, true, false, false, true, 0, false, false),
                new BasicMachineSpec.Layout(
                        kind, faces, structureKeys, BasicMachineParameters.IoPorts.NONE, List.of(), false, false),
                null);
    }

    private static boolean containsKey(List<Component> lines, String key) {
        for (Component line : lines) {
            if (translationKeys(line).contains(key)) return true;
        }
        return false;
    }

    private static List<String> translationKeys(Component component) {
        List<String> keys = new ArrayList<>();
        collectKeys(component, keys);
        return keys;
    }

    private static void collectKeys(Component component, List<String> keys) {
        if (component.getContents() instanceof TranslatableContents translatable) {
            keys.add(translatable.getKey());
            for (Object arg : translatable.getArgs()) {
                if (arg instanceof Component child) collectKeys(child, keys);
            }
        }
        for (Component sibling : component.getSiblings()) {
            collectKeys(sibling, keys);
        }
    }
}
