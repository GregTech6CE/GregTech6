package gregtech.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import gregtech.api.energy.EnergyType;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.bridge.platform.LoaderHooks;
import gregtech.compat.guideme.GuideMeBridge;
import gregtech.content.multiblock.OriginalAdvancedControllerData;
import gregtech.content.multiblock.OriginalControllerTooltipData.Family;
import gregtech.content.multiblock.OriginalGeneratorTooltipData;
import gregtech.content.multiblock.OriginalLargeRecipeMachineData;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.machine.BasicMachineParameters;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.CrucibleSpec;
import gregtech.engine.machine.MachineControllerKind;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** Verifies built-in multiblock structure tooltips hide when GuideME is loaded while keeping all other lines. */
class MultiblockStructureTooltipTest {
    private static final String STRUCTURE_KEY = "gt.lang.structure";

    @Test
    void loaderHooksModCheckIsSafeWithoutModList() {
        assertFalse(LoaderHooks.isModLoaded(GuideMeBridge.MOD_ID));
    }

    @Test
    void builtInMultiblockTooltipsHideStructureOnlyWhenGuideMeIsLoaded() {
        var crucible = new CrucibleSpec(
                "crucible_steel", validMaterial(), 17100, 1811, 3134, 7.87D, 6.0F, 6.0F, false, 100L * GTValues.U);
        var generator = OriginalGeneratorTooltipData.ALL.get(0);
        String sluiceKey = "test.structure.tooltip.sluice";
        String fusionKey = "test.structure.tooltip.fusion";
        RecipeMap sluiceMap = new RecipeMap(RecipeMapSpec.builder(sluiceKey, "Sluice", "gui/test")
                .items(1, 2, 1)
                .fluids(1, 1, 1)
                .build());
        RecipeMap fusionMap = new RecipeMap(RecipeMapSpec.builder(fusionKey, "Fusion", "gui/test")
                .items(2, 6, 1)
                .fluids(2, 6, 0)
                .build());
        try {
            var sluice = machineSpec(
                    "largesluice_titanium",
                    "largesluice",
                    sluiceMap,
                    MachineControllerKind.LARGE_RECIPE,
                    OriginalLargeRecipeMachineData.structureKeys("largesluice"));
            var fusion = machineSpec(
                    "fusion_reactor_main",
                    "fusionreactor",
                    fusionMap,
                    MachineControllerKind.BASIC,
                    OriginalAdvancedControllerData.structureKeys("fusionreactor"));

            assertToggleAndDedupe(lines -> LargeRecipeMachineTooltips.append(sluice, lines), "gt.lang.recipes", false);
            assertToggleAndDedupe(lines -> AdvancedControllerTooltips.append(fusion, lines), "gt.lang.recipes", true);
            assertToggleAndDedupe(UtilityControllerTooltips::heat, "gt.lang.recipes", true);
            assertToggleAndDedupe(UtilityControllerTooltips::lightning, "gt.lang.energy.output", true);
            assertToggleAndDedupe(UtilityControllerTooltips::vonDaGraagg, "gt.lang.energy.input", true);
            assertToggleAndDedupe(
                    lines -> GeneratorSourceTooltips.append(generator, lines), "gt.lang.energy.output", true);
            assertToggleAndDedupe(
                    lines -> FunctionalBlockTooltips.appendLargeBoiler(17201, 10000, 6.0F, lines),
                    "gt.lang.energy.output",
                    false);
            assertToggleAndDedupe(
                    lines -> CrucibleTooltips.appendLargeCrucible(crucible, lines),
                    "gt.tooltip.multiblock.crucible.5",
                    false);
            assertToggleAndDedupe(
                    lines -> OriginalControllerTooltips.standalone(Family.BEDROCK_DRILL, lines),
                    "gt.lang.energy.input",
                    false);

            try (MockedStatic<GuideMeBridge> bridge = mockStatic(GuideMeBridge.class)) {
                bridge.when(GuideMeBridge::isLoaded).thenReturn(false);
                List<Component> withoutGuide = new ArrayList<>();
                OriginalControllerTooltips.structure(Family.COKE_OVEN, withoutGuide);
                assertTrue(CommonBlockTooltips.containsKey(withoutGuide, STRUCTURE_KEY));

                bridge.when(GuideMeBridge::isLoaded).thenReturn(true);
                List<Component> withGuide = new ArrayList<>();
                OriginalControllerTooltips.structure(Family.COKE_OVEN, withGuide);
                assertTrue(withGuide.isEmpty());
            }
        } finally {
            RecipeMap.unregister(sluiceKey);
            RecipeMap.unregister(fusionKey);
        }
    }

    @Test
    void addonLargeRecipeControllerKeepsStructureWhenGuideMeIsLoaded() {
        String mapKey = "test.structure.tooltip.addon";
        RecipeMap map = new RecipeMap(RecipeMapSpec.builder(mapKey, "Addon Mill", "gui/test")
                .items(1, 1, 0)
                .build());
        try (MockedStatic<GuideMeBridge> bridge = mockStatic(GuideMeBridge.class)) {
            bridge.when(GuideMeBridge::isLoaded).thenReturn(true);
            var addonSpec = machineSpec(
                    "addon_mill",
                    "addon_mill",
                    map,
                    MachineControllerKind.LARGE_RECIPE,
                    List.of("addon.tooltip.structure.1"));
            List<Component> lines = new ArrayList<>();
            LargeRecipeMachineTooltips.append(addonSpec, lines);
            assertTrue(CommonBlockTooltips.containsKey(lines, STRUCTURE_KEY));
            assertTrue(CommonBlockTooltips.containsKey(lines, "addon.tooltip.structure.1"));
            assertTrue(CommonBlockTooltips.containsKey(lines, "gt.lang.recipes"));
        } finally {
            RecipeMap.unregister(mapKey);
        }
    }

    private static void assertToggleAndDedupe(Consumer<List<Component>> appender, String keptKey, boolean checkDedupe) {
        try (MockedStatic<GuideMeBridge> bridge = mockStatic(GuideMeBridge.class)) {
            bridge.when(GuideMeBridge::isLoaded).thenReturn(false);
            List<Component> withoutGuide = new ArrayList<>();
            appender.accept(withoutGuide);
            assertTrue(CommonBlockTooltips.containsKey(withoutGuide, STRUCTURE_KEY));
            assertTrue(CommonBlockTooltips.containsKey(withoutGuide, keptKey));

            bridge.when(GuideMeBridge::isLoaded).thenReturn(true);
            List<Component> withGuide = new ArrayList<>();
            appender.accept(withGuide);
            assertFalse(CommonBlockTooltips.containsKey(withGuide, STRUCTURE_KEY));
            assertTrue(CommonBlockTooltips.containsKey(withGuide, keptKey));
            if (checkDedupe) {
                int count = withGuide.size();
                appender.accept(withGuide);
                assertEquals(count, withGuide.size());
            }
        }
    }

    private static GTMaterial validMaterial() {
        GTMaterial mat = mock(GTMaterial.class);
        when(mat.isValid()).thenReturn(true);
        return mat;
    }

    private static BasicMachineSpec machineSpec(
            String id, String name, RecipeMap map, MachineControllerKind kind, List<String> structureKeys) {
        return new BasicMachineSpec(
                id,
                "gt6ce",
                name,
                new BasicMachineSpec.Casing(validMaterial(), 6.0F, 6.0F),
                map,
                new BasicMachineSpec.Energy(EnergyType.RU, 1, 64, 0, new BasicMachineSpec.InputRange(64, 64, false)),
                new BasicMachineSpec.Processing(1, 10000, true, false, false, true, 0, false, false),
                new BasicMachineSpec.Layout(
                        kind,
                        FaceConfig.ALL_SIDES,
                        structureKeys,
                        BasicMachineParameters.IoPorts.NONE,
                        List.of(),
                        false,
                        false),
                null);
    }
}
