package gregtech.content.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.energy.ChemicalBatterySpec;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class ElectricToolCatalogTest {
    @Test
    void allFourteenDefinitionsKeepCompactThreeByThreeChassisAfterStrippingVariables() {
        assertEquals(14, ElectricToolCatalog.ALL.size());
        Map<String, Integer> expectedHeadCounts = Map.of(
                "electric_mixer", 3,
                "electric_trimmer", 2);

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
            for (int i = 0; i < 3; i++) {
                assertTrue(rowHasFixed[i], def.id() + " chassis row " + i + " must remain non-empty");
                assertTrue(colHasFixed[i], def.id() + " chassis col " + i + " must remain non-empty");
            }
            assertFalse(def.chassisMaterial().isEmpty(), def.id() + " must define chassisMaterial");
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

        for (int tier = 1; tier <= 3; tier++) {
            int currentTier = tier;
            long count = ChemicalBatterySpec.all().stream()
                    .filter(spec -> spec.tier() == currentTier)
                    .count();
            assertEquals(5, count, "tier " + tier + " must have 5 EU chemical batteries");
        }
    }
}
