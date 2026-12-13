package gregtech.api.material;

import gregtech.api.internal.material.MaterialBridge;
import gregtech.api.material.process.FuelRule;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialTarget;
import gregtech.api.material.process.OreProcessingRule;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SuppressWarnings("deprecation")
class MaterialProcessHelperTest {
    @Test
    void helpersReadTheRegisteredAuxiliaryData() {
        var iron = new GTMaterial(1, "Iron", "Fe", 0xFFFFFF);
        var ash = new GTMaterial(2, "Ashes", "Ashes", 0xFFFFFF);
        MaterialInfoTestHost.reset(iron, ash);
        var ironKey = new MaterialKey("Iron");
        var ashKey = new MaterialKey("Ashes");
        var ironUnit = new MaterialTarget(ironKey, GTValues.U);
        MaterialInfoTestHost.setProcess(iron, MaterialProcessKeys.SMELTING, ironUnit);
        MaterialInfoTestHost.setProcess(iron, MaterialProcessKeys.CRUSHING, new MaterialTarget(ironKey, GTValues.U2));
        MaterialInfoTestHost.setProcess(iron, MaterialProcessKeys.PULVERIZING, ironUnit);
        MaterialInfoTestHost.setProcess(iron, MaterialProcessKeys.FUEL,
                new FuelRule(100, java.util.Optional.of(new MaterialTarget(ashKey, GTValues.U9))));
        MaterialInfoTestHost.setProcess(iron, MaterialProcessKeys.ORE_PROCESSING,
                new OreProcessingRule(java.util.List.of(ashKey), 2, 3));
        MaterialInfoTestHost.setTool(ironKey, new MaterialToolProfile(3, 8F, 128, 2));

        assertEquals(
                new MaterialTarget(new MaterialKey("Iron"), GTValues.U),
                MaterialBridge.currentSmelting(iron).orElseThrow());
        assertEquals(
                new FuelRule(100, java.util.Optional.of(new MaterialTarget(new MaterialKey("Ashes"), GTValues.U9))),
                MaterialBridge.currentFuel(iron).orElseThrow());
        assertEquals(new MaterialToolProfile(3, 8F, 128, 2), MaterialBridge.legacyProfile(iron));
        assertSame(iron, iron.getTargetSmeltingMaterial());
        assertEquals(GTValues.U, iron.getTargetSmeltingAmount());
        assertSame(iron, iron.getTargetCrushingMaterial());
        assertEquals(GTValues.U2, iron.getTargetCrushingAmount());
        assertSame(iron, iron.getTargetPulverMaterial());
        assertEquals(GTValues.U, iron.getTargetPulverAmount());
        assertEquals(java.util.List.of(ash), iron.getByProducts());
        assertEquals(2, iron.getOreMultiplier());
        assertEquals(3, iron.getOreProcessingMultiplier());
        assertEquals(3, iron.getToolTypes());
        assertEquals(8F, iron.getToolSpeed());
        assertEquals(128, iron.getToolDurability());
        assertEquals(2, iron.getToolQuality());
    }

    @Test
    void clearedSmeltingTargetDoesNotRestoreTheDefaultUnit() {
        var iron = new GTMaterial(1, "Iron", "Fe", 0xFFFFFF);
        MaterialInfoTestHost.reset(iron);

        var ironKey = new MaterialKey("Iron");
        var first = new MaterialTarget(ironKey, GTValues.U);
        var replacement = new MaterialTarget(ironKey, GTValues.U2);
        MaterialInfoTestHost.setProcess(iron, MaterialProcessKeys.SMELTING, first);
        assertEquals(first, MaterialBridge.currentSmelting(iron).orElseThrow());
        MaterialInfoTestHost.setProcess(iron, MaterialProcessKeys.SMELTING, replacement);
        assertEquals(replacement, MaterialBridge.currentSmelting(iron).orElseThrow());
        MaterialBridge.updateProcess(ironKey, MaterialProcessKeys.SMELTING, java.util.Optional.empty());

        assertTrue(MaterialBridge.currentSmelting(iron).isEmpty());
        assertEquals(0L, iron.getTargetSmeltingAmount());
    }

    @Test
    void legacyQueriesValidateTheResolvedIdentity() {
        var valid = new GTMaterial(1, "Iron", "Iron", 0);
        var alias = new GTMaterial(2, "legacy:iron", "Alias", 0);
        alias.setRegistration(valid);
        MaterialInfoTestHost.reset(valid);
        var profile = new MaterialToolProfile(1, 3, 10, 2);
        MaterialInfoTestHost.setTool(new MaterialKey("Iron"), profile);
        assertEquals(profile, MaterialBridge.legacyProfile(alias));

        var invalid = new GTMaterial(3, "legacy:bad", "Bad", 0);
        var indirect = new GTMaterial(4, "Alias", "Alias", 0);
        indirect.setRegistration(invalid);
        for (var material : new GTMaterial[] {null, invalid, indirect, new GTMaterial(5, "a/b", "Bad", 0)}) {
            assertTrue(MaterialBridge.currentFuel(material).isEmpty());
            assertTrue(MaterialBridge.currentSmelting(material).isEmpty());
            assertEquals(new MaterialToolProfile(0, 1F, 0, 0), MaterialBridge.legacyProfile(material));
        }
    }
}
