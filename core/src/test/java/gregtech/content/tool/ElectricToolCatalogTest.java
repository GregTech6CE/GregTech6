package gregtech.content.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.recipe.data.JsonMaps;
import gregtech.engine.tool.ElectricToolWearRules;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ElectricToolCatalogTest {

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void allDefinitionsKeepValidGridGeometryMaterialsAndRules() {
        assertFalse(ElectricToolCatalog.ALL.isEmpty(), "ElectricToolCatalog must not be empty");
        Set<String> ids = new HashSet<>();
        Set<String> nameTiers = new HashSet<>();
        Map<Integer, String> chassisByTier = new HashMap<>();
        Map<Integer, String> handleByTier = new HashMap<>();
        Map<Integer, Long> voltageByTier = new HashMap<>();

        for (var def : ElectricToolCatalog.ALL) {
            assertTrue(ids.add(def.id()), "Duplicate electric tool id: " + def.id());
            assertTrue(nameTiers.add(def.name() + "#" + def.tier()), "Duplicate (name, tier): " + def.id());
            assertSame(def, ElectricToolCatalog.get(def.id()), "get(id) lookup mismatch: " + def.id());
            assertSame(def, ElectricToolCatalog.of(def.name(), def.tier()), "of(name, tier) mismatch: " + def.id());

            assertTrue(def.tier() >= 1 && def.tier() <= 3, def.id() + " tier out of LV..HV range");
            assertTrue(def.voltage() > 0, def.id() + " must have positive voltage");
            assertEquals(def.voltage() * 1000L, def.capacity(), def.id() + " capacity scaling");
            assertTrue(def.speed() > 0.0F, def.id() + " must have positive speed");
            assertTrue(def.quality() >= 0, def.id() + " quality must be non-negative");
            assertTrue(def.blockCost() > 0 && def.attackCost() > 0, def.id() + " costs must be positive");
            assertTrue(def.damage() > 0.0F, def.id() + " must have positive attack damage");
            assertTrue(def.durabilityMultiplier() > 0, def.id() + " durabilityMultiplier must be positive");

            List<String> rows = def.rows();
            assertEquals(3, rows.size(), def.id() + " must have 3 crafting grid rows");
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
            int requiredHeads = switch (def.id()) {
                case "electric_mixer", ElectricToolCatalog.JACKHAMMER_HV_ID -> 3;
                case "electric_trimmer" -> 2;
                default -> 1;
            };
            assertEquals(requiredHeads, headSlots, def.id() + " head inputs for installation and replacement");
            assertEquals(1, batterySlots, def.id() + " must have exactly 1 battery slot");
            int nonEmptyRows = (rowHasFixed[0] ? 1 : 0) + (rowHasFixed[1] ? 1 : 0) + (rowHasFixed[2] ? 1 : 0);
            int expectedRows = def.isJackHammer() ? 2 : 3;
            assertEquals(expectedRows, nonEmptyRows, def.id() + " non-empty chassis row count");
            for (int x = 0; x < 3; x++) {
                assertTrue(colHasFixed[x], def.id() + " chassis col " + x + " must remain non-empty");
            }

            assertNotNull(PrefixRegistry.byName(def.headPrefix()), def.id() + " references unknown headPrefix");
            assertFalse(def.handleMaterial().isBlank(), def.id() + " must define handleMaterial");
            assertTrue(
                    GTMaterialRegistry.get(def.chassisMaterial()).isValid(),
                    def.id() + " references unknown chassisMaterial " + def.chassisMaterial());
            String existingChassis = chassisByTier.putIfAbsent(def.tier(), def.chassisMaterial());
            if (existingChassis != null) {
                assertEquals(existingChassis, def.chassisMaterial(), def.id() + " tier chassis mismatch");
            }
            String existingHandle = handleByTier.putIfAbsent(def.tier(), def.handleMaterial());
            if (existingHandle != null) {
                assertEquals(existingHandle, def.handleMaterial(), def.id() + " tier handle mismatch");
            }
            voltageByTier.put(def.tier(), def.voltage());

            assertNotNull(OriginalToolFlags.of(def.original()), def.id() + " must resolve OriginalToolFlags");
            assertTrue(ElectricToolWearRules.scrapRandomBound(def.name()) > 0, def.id() + " scrap bound");
        }

        long previousVoltage = 0;
        for (int tier : new TreeSet<>(voltageByTier.keySet())) {
            long voltage = voltageByTier.get(tier);
            assertTrue(voltage > previousVoltage, "Electric tool voltage must increase strictly with tier " + tier);
            previousVoltage = voltage;
        }
    }

    @Test
    void jackHammerFlagsWearRulesAndMaterialEligibilityHold() {
        var jack = ElectricToolCatalog.get(ElectricToolCatalog.JACKHAMMER_HV_ID);
        assertTrue(jack.isJackHammer());
        assertEquals("JACKHAMMER_HV_Normal", jack.original());

        var normalFlags = OriginalToolFlags.of("JACKHAMMER_HV_Normal");
        var noOresFlags = OriginalToolFlags.of("JACKHAMMER_HV_NoOres");
        assertTrue(normalFlags.mining() && !normalFlags.weapon() && !normalFlags.ranged());
        assertEquals(normalFlags, noOresFlags);

        assertEquals(500L, ElectricToolWearRules.jackHammerBreakConversionCost(1.5F, 200, 1));
        assertEquals(80L, ElectricToolWearRules.jackHammerBreakConversionCost(0.4F, 200, 0));
        assertEquals(400L, ElectricToolWearRules.jackHammerBreakConversionCost(0.0F, 200, 2));
        assertEquals(200L, ElectricToolWearRules.jackHammerBreakConversionCost(1.0F, 200, -1));
        assertEquals(Long.MAX_VALUE, ElectricToolWearRules.addDamage(Long.MAX_VALUE - 5, 10));

        assertTrue(ElectricToolCatalog.validMaterial(GTMaterialRegistry.get("Steel")));
        assertFalse(ElectricToolCatalog.validMaterial(GTMaterialRegistry.get("Wood")));
        assertFalse(ElectricToolCatalog.validMaterial(GTMaterialRegistry.get("Rubber")));
        assertFalse(ElectricToolCatalog.validMaterial(null));
    }

    @Test
    void allElectricToolsAndJackHammerModesHaveEnglishAndChineseLocalization() throws IOException {
        Path langDir = Path.of(System.getProperty("gt6ce.coreAssets", "src/main/resources/assets/gt6ce"))
                .resolve("lang");
        List<String> keys = new ArrayList<>();
        Set<String> tierNames = new HashSet<>();
        for (var def : ElectricToolCatalog.ALL) {
            keys.add("item.gt6ce." + def.id());
            tierNames.add(def.tierName());
        }
        for (String tierName : tierNames) {
            keys.add("item.gt6ce.electric_tool_power_unit_" + tierName);
        }
        keys.add("tooltip.gt6ce.electric_tool.use.jackhammer");
        keys.add("tooltip.gt6ce.electric_jackhammer.mode.normal");
        keys.add("tooltip.gt6ce.electric_jackhammer.mode.no_ores");
        keys.add("tooltip.gt6ce.electric_jackhammer.switch");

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
    void chemicalBatteriesCoverEveryChemistryAcrossElectricToolTiers() {
        List<ChemicalBatterySpec> allBatteries = ChemicalBatterySpec.all();
        assertFalse(allBatteries.isEmpty(), "ChemicalBatterySpec catalog must not be empty");
        Set<String> batteryIds = new HashSet<>();
        for (var spec : allBatteries) {
            assertTrue(batteryIds.add(spec.id()), "Duplicate battery id: " + spec.id());
            assertTrue(spec.capacity() > 0 && spec.voltage() > 0, "Invalid battery ratings: " + spec.id());
            assertTrue(
                    spec.minimumPacket() <= spec.voltage() && spec.voltage() <= spec.maximumPacket(),
                    "Battery packet bounds out of order: " + spec.id());
            assertEquals(0, spec.display(0), "Empty battery display must be 0: " + spec.id());
            assertEquals(
                    spec.scale(), spec.display(spec.capacity()), "Full battery display must equal scale: " + spec.id());
            assertTrue(spec.display(1) >= 1, "Non-empty battery display must be at least 1: " + spec.id());
        }

        Set<Integer> toolTiers = new TreeSet<>();
        for (var def : ElectricToolCatalog.ALL) {
            toolTiers.add(def.tier());
        }
        Set<ChemicalBatterySpec.Chemistry> expectedChemistries = EnumSet.allOf(ChemicalBatterySpec.Chemistry.class);
        for (int tier : toolTiers) {
            Set<ChemicalBatterySpec.Chemistry> present = EnumSet.noneOf(ChemicalBatterySpec.Chemistry.class);
            for (var spec : allBatteries) {
                if (spec.tier() == tier) {
                    present.add(spec.chemistry());
                }
            }
            assertEquals(expectedChemistries, present, "Tier " + tier + " must provide every battery chemistry");
        }
    }
}
