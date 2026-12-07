package gregtech.content.tool;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.material.GTMaterialRegistry;
import org.junit.jupiter.api.Test;

class OriginalToolMaterialsTest {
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
