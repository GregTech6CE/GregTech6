package gregtech.content.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTValues;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.ToolDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

class OriginalToolMaterialsTest {
    @Test
    void leafAlloysRemainHardToolHeadsAndCannotReplaceWoodenHandles() {
        MaterialTestFixture.ensureInitialized();
        var iron = GTMaterialRegistry.get("Iron");
        var manasteel = GTMaterialRegistry.get("Manasteel");
        assertTrue(OriginalToolMaterials.acceptsHandle(iron, GTMaterialRegistry.get("Wood")));
        assertTrue(OriginalToolMaterials.acceptsHandle(manasteel, GTMaterialRegistry.get("Greatwood")));
        for (String name : List.of("Steeleaf", "Fireleaf")) {
            var alloy = GTMaterialRegistry.get(name);
            assertFalse(OriginalToolMaterials.acceptsHandle(iron, alloy), name);
            assertFalse(OriginalToolMaterials.acceptsHandle(manasteel, alloy), name);
            assertTrue(OriginalToolMaterials.acceptsHead(ToolDefinition.HARD_HAMMER, alloy), name);
            assertFalse(OriginalToolMaterials.acceptsHead(ToolDefinition.SOFT_HAMMER, alloy), name);
            assertTrue(OriginalToolMaterials.acceptsHead(ToolDefinition.HAND_DRILL, alloy), name);
        }
        assertTrue(OriginalToolMaterials.acceptsHandle(
                GTMaterialRegistry.get("Fireleaf"), GTMaterialRegistry.get("Blaze")));
    }

    @Test
    void handDrillUsesOneScrewAndTwoBoltsWithoutAddingIritanium() {
        MaterialTestFixture.ensureInitialized();
        var drill = ToolDefinition.HAND_DRILL;
        var rows = ManualToolRecipeCatalog.shaped(drill);
        assertEquals(1, rows.size());
        var row = rows.get(0);
        assertEquals("  X/HYH/YH ", String.join("/", row.rows()));
        assertEquals(MaterialPrefix.screw, row.forms().get('X'));
        assertEquals(MaterialPrefix.bolt, row.forms().get('Y'));
        assertEquals(GTValues.U9, row.forms().get('X').getMaterialWeight());
        assertTrue(row.normalHandle());
        assertTrue(OriginalToolMaterials.acceptsHead(drill, GTMaterialRegistry.get("Steel")));
        var iritanium = GTMaterialRegistry.get("TitaniumIridium");
        assertTrue(MaterialPrefix.screw.isValidFor(iritanium));
        assertFalse(OriginalToolMaterials.acceptsHead(drill, iritanium));
    }

    @Test
    void earlyStoneUsesOnlyTheOriginalStoneFamily() {
        MaterialTestFixture.ensureInitialized();
        assertTrue(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("Stone")));
        assertTrue(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("Granite")));
        assertTrue(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("Prismarine")));
        // Blackstone is a source ANY.Stone member, but not in the narrower clay-mold family.
        assertTrue(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("Blackstone")));
        assertFalse(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("Obsidian")));
        assertFalse(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("Bedrock")));
        assertFalse(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("OilShale")));
        assertFalse(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("PetrifiedWood")));
        // These carry STONE for their placed blocks but are not rock materials.
        assertFalse(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("Gypsum")));
        assertFalse(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("Salt")));
    }
}
