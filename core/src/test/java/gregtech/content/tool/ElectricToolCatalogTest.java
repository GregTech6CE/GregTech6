package gregtech.content.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.engine.recipe.data.JsonMaps;
import gregtech.engine.tool.ElectricToolWearRules;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class ElectricToolCatalogTest {
    @Test
    void allFifteenDefinitionsKeepValidChassisAndOriginalFlags() {
        assertEquals(15, ElectricToolCatalog.ALL.size());
        Map<String, Integer> expectedHeadCounts =
                Map.of("electric_mixer", 3, "electric_trimmer", 2, ElectricToolCatalog.JACKHAMMER_HV_ID, 3);

        for (var def : ElectricToolCatalog.ALL) {
            List<String> rows = def.rows();
            assertEquals(3, rows.size(), def.id() + " must have 3 rows");
            int headSlots = 0;
            int batterySlots = 0;
            boolean[] rowHasFixed = new boolean[3];
            boolean[] colHasFixed = new boolean[3];
            for (int y = 0; y < 3; y++) {
                assertEquals(3, rows.get(y).length(), def.id() + " row " + y + " must have width 3");
                for (int x = 0; x < 3; x++) {
                    char symbol = rows.get(y).charAt(x);
                    if (symbol == 'A' || symbol == 'S') {
                        headSlots++;
                    } else if (symbol == 'V') {
                        batterySlots++;
                    } else if (symbol != ' ') {
                        rowHasFixed[y] = true;
                        colHasFixed[x] = true;
                    }
                }
            }
            assertEquals(expectedHeadCounts.getOrDefault(def.id(), 1), headSlots, def.id() + " head slot count");
            assertEquals(1, batterySlots, def.id() + " must have exactly 1 battery slot");
            int nonEmptyRows = (rowHasFixed[0] ? 1 : 0) + (rowHasFixed[1] ? 1 : 0) + (rowHasFixed[2] ? 1 : 0);
            int expectedRows = def.isJackHammer() ? 2 : 3;
            assertEquals(expectedRows, nonEmptyRows, def.id() + " non-empty chassis row count");
            for (int x = 0; x < 3; x++) {
                assertTrue(colHasFixed[x], def.id() + " chassis col " + x + " must remain non-empty");
            }
            assertFalse(def.chassisMaterial().isEmpty(), def.id() + " must define chassisMaterial");
            assertNotNull(OriginalToolFlags.of(def.original()), def.id() + " must resolve OriginalToolFlags");
            assertTrue(ElectricToolWearRules.scrapRandomBound(def.name()) > 0, def.id() + " scrap bound");
        }
    }

    @Test
    void jackHammerMatchesOriginalGt6HvSpecsAndWearRules() {
        var jack = ElectricToolCatalog.get(ElectricToolCatalog.JACKHAMMER_HV_ID);
        assertTrue(jack.isJackHammer());
        assertEquals(ElectricToolCatalog.JACKHAMMER_NAME, jack.name());
        assertEquals(3, jack.tier());
        assertEquals(512L, jack.voltage());
        assertEquals(512_000L, jack.capacity());
        assertEquals("toolHeadDrill", jack.headPrefix());
        assertEquals(List.of("SVS", "XWX", "YSY"), jack.rows());
        assertEquals(12.0F, jack.speed());
        assertEquals(1, jack.quality());
        assertEquals(200, jack.blockCost());
        assertEquals(800, jack.attackCost());
        assertEquals(3.0F, jack.damage());
        assertEquals(2, jack.durabilityMultiplier());
        assertEquals("Blue", jack.handleMaterial());
        assertEquals("StainlessSteel", jack.chassisMaterial());
        assertEquals("JACKHAMMER_HV_Normal", jack.original());

        var normalFlags = OriginalToolFlags.of("JACKHAMMER_HV_Normal");
        var noOresFlags = OriginalToolFlags.of("JACKHAMMER_HV_NoOres");
        assertTrue(normalFlags.mining() && !normalFlags.weapon() && !normalFlags.ranged());
        assertEquals(normalFlags, noOresFlags);
        assertEquals(7, ElectricToolWearRules.scrapRandomBound(ElectricToolCatalog.JACKHAMMER_NAME));
        assertEquals(500L, ElectricToolWearRules.jackHammerBreakConversionCost(1.5F, 200, 1));
        assertEquals(80L, ElectricToolWearRules.jackHammerBreakConversionCost(0.4F, 200, 0));
    }

    @Test
    void jackHammerLocalizationKeysExistInEnglishAndChinese() throws IOException {
        Path langDir = Path.of(System.getProperty("gt6ce.coreAssets", "src/main/resources/assets/gt6ce"))
                .resolve("lang");
        List<String> keys = List.of(
                "item.gt6ce.electric_jackhammer_hv",
                "tooltip.gt6ce.electric_tool.use.jackhammer",
                "tooltip.gt6ce.electric_jackhammer.mode.normal",
                "tooltip.gt6ce.electric_jackhammer.mode.no_ores",
                "tooltip.gt6ce.electric_jackhammer.switch");
        for (String locale : List.of("en_us.json", "zh_cn.json")) {
            Map<String, Object> entries =
                    JsonMaps.object(Files.readString(langDir.resolve(locale), StandardCharsets.UTF_8));
            for (String key : keys) {
                Object value = entries.get(key);
                assertTrue(value instanceof String text && !text.isBlank(), locale + " missing " + key);
            }
        }
    }

    @Test
    void chassisMaterialsAndBatteryTiersMatchExpectedCatalog() {
        assertEquals(
                "SteelGalvanized", ElectricToolCatalog.get("electric_drill").chassisMaterial());
        assertEquals(
                "Aluminium", ElectricToolCatalog.get("electric_mining_drill_mv").chassisMaterial());
        assertEquals(
                "StainlessSteel",
                ElectricToolCatalog.get("electric_chainsaw_hv").chassisMaterial());
        assertEquals(
                "StainlessSteel",
                ElectricToolCatalog.get(ElectricToolCatalog.JACKHAMMER_HV_ID).chassisMaterial());

        for (int tier = 1; tier <= 3; tier++) {
            int currentTier = tier;
            long count = ChemicalBatterySpec.all().stream()
                    .filter(spec -> spec.tier() == currentTier)
                    .count();
            assertEquals(5, count, "tier " + tier + " must have 5 EU chemical batteries");
        }
    }
}
