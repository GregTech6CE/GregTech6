package gregtech.content.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.machine.ManualToolRules;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.ToolDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

class OriginalToolMaterialsTest {
    @Test
    void leafAlloysRemainHardToolHeadsAndCannotReplaceWoodenHandles() {
        MaterialTestFixture.ensureInitialized();
        var iron = GTMaterialRegistry.get("Iron");
        var thaumium = GTMaterialRegistry.get("Thaumium");
        assertTrue(OriginalToolMaterials.acceptsHandle(iron, GTMaterialRegistry.get("Wood")));
        assertTrue(OriginalToolMaterials.acceptsHandle(thaumium, GTMaterialRegistry.get("Rainbowood")));
        for (String name : List.of("Steeleaf")) {
            var alloy = GTMaterialRegistry.get(name);
            assertFalse(OriginalToolMaterials.acceptsHandle(iron, alloy), name);
            assertFalse(OriginalToolMaterials.acceptsHandle(thaumium, alloy), name);
            assertTrue(OriginalToolMaterials.acceptsHead(ToolDefinition.HARD_HAMMER, alloy), name);
            assertFalse(OriginalToolMaterials.acceptsHead(ToolDefinition.SOFT_HAMMER, alloy), name);
            assertTrue(OriginalToolMaterials.acceptsHead(ToolDefinition.HAND_DRILL, alloy), name);
        }
        assertTrue(OriginalToolMaterials.acceptsHandle(
                GTMaterialRegistry.get("FierySteel"), GTMaterialRegistry.get("Blaze")));
    }

    @Test
    void fierySteelDefaultsToABlazeHandle() {
        MaterialTestFixture.ensureInitialized();
        assertEquals(
                GTMaterialRegistry.get("Blaze"),
                OriginalToolMaterials.defaultHandle(GTMaterialRegistry.get("FierySteel")));
        assertEquals(
                GTMaterialRegistry.get("Wood"), OriginalToolMaterials.defaultHandle(GTMaterialRegistry.get("Iron")));
    }

    @Test
    void singleUseStrikersDoNotInheritTheStoneToolDurabilityFallback() {
        MaterialTestFixture.ensureInitialized();
        var tinder = ToolDefinition.FLINT_AND_TINDER;
        for (String name : List.of(
                "Phosphorus",
                "BluePhosphorus",
                "RedPhosphorus",
                "WhitePhosphorus",
                "Phosphorite",
                "Phosphate",
                "Phosphor",
                "Apatite",
                "Arsenic",
                "Fluix")) {
            var material = GTMaterialRegistry.get(name);
            assertFalse(OriginalToolMaterials.flintAndTinderPrefixes(material).isEmpty(), name);
            assertEquals(0, material.getToolDurability(), name);
            assertEquals(1, ManualToolRules.maximumDurability(material, tinder), name);
        }
        assertEquals(25, ManualToolRules.maximumDurability(GTMaterialRegistry.get("Pyrite"), tinder));
        assertEquals(12800, ManualToolRules.maximumDurability(GTMaterialRegistry.get("Steel"), tinder));
        var bluestone = GTMaterialRegistry.get("Bluestone");
        assertTrue(OriginalToolMaterials.earlyStone(bluestone));
        assertEquals(6400, ManualToolRules.maximumDurability(bluestone, ToolDefinition.PICKAXE));
    }

    @Test
    void earlyStoneUsesOnlyTheOriginalStoneFamily() {
        MaterialTestFixture.ensureInitialized();
        assertTrue(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("Stone")));
        assertTrue(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("Granite")));
        assertFalse(OriginalToolMaterials.earlyStone(GTMaterialRegistry.get("Prismarine")));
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
