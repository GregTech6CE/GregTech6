package gregtech.engine.material;

import static gregtech.api.material.GTValues.*;
import static gregtech.api.material.MaterialComponent.of;
import static gregtech.engine.material.MaterialChemistry.prefixMaterialWeights;
import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.Materials;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MaterialPrefixCompositionTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void simplePrefixesDoNotInventFixedComponentsOrAnEmptyComposition() {
        assertFalse(MaterialChemistry.hasCompositeComponents(null));
        for (var prefix : List.of(MaterialPrefix.stick, MaterialPrefix.ingot, MaterialPrefix.toolHeadPickaxe)) {
            assertFalse(MaterialChemistry.hasCompositeComponents(prefix));
            assertTrue(prefixMaterialWeights(Materials.Empty, prefix).isEmpty());
            assertEquals(
                    List.of(of(Materials.Iron, prefix.getMaterialWeight())),
                    prefixMaterialWeights(Materials.Iron, prefix));
        }
    }

    @Test
    void gemHeadHasAnIronBaseButItsEmptyPlaceholderHasNoRecoverableMaterial() {
        var prefix = MaterialPrefix.toolHeadPickaxeGem;
        assertTrue(prefix.hasEmptyForm());
        assertFalse(prefix.hasEmptyAmmunitionForm());
        assertTrue(prefix.fixedComponents(Materials.Empty).isEmpty());
        assertTrue(prefixMaterialWeights(Materials.Empty, prefix).isEmpty());
        assertEquals(
                List.of(of(Materials.Jade, U), of(Materials.Iron, 26 * U9)),
                prefixMaterialWeights(Materials.Jade, prefix));
        assertSlot(prefix, 0, "base", Materials.Iron, 26 * U9);
    }

    @Test
    void electricHeadsKeepTheirBaseRoleWhenBothMaterialsAreSteel() {
        record Head(MaterialPrefix prefix, long primary, long base) {}
        for (var head : List.of(
                new Head(MaterialPrefix.toolHeadWrench, 4 * U, U4 + 2 * U9),
                new Head(MaterialPrefix.toolHeadChainsaw, 2 * U, 9 * U / 2),
                new Head(MaterialPrefix.toolHeadDrill, 4 * U, 4 * U))) {
            var prefix = head.prefix();
            assertFalse(prefix.hasEmptyForm());
            assertEquals(head.primary(), prefix.getMaterialWeight());
            assertEquals(
                    List.of(of(Materials.Bronze, head.primary()), of(Materials.Steel, head.base())),
                    prefixMaterialWeights(Materials.Bronze, prefix));
            assertEquals(
                    List.of(of(Materials.Steel, head.primary() + head.base())),
                    prefixMaterialWeights(Materials.Steel, prefix));
            assertSlot(prefix, 0, "base", Materials.Steel, head.base());
        }
    }

    @Test
    void arrowsKeepTheShaftOnEmptyAndMergeSameMaterialTips() {
        Map.of(
                        MaterialPrefix.arrowGtWood,
                        GTMaterialRegistry.get("Wood"),
                        MaterialPrefix.arrowGtPlastic,
                        Materials.Plastic)
                .forEach((prefix, shaft) -> {
                    assertTrue(prefix.hasEmptyAmmunitionForm());
                    assertEquals(prefix.fixedComponents(), prefix.fixedComponents(Materials.Empty));
                    assertEquals(List.of(of(shaft, U2)), prefixMaterialWeights(Materials.Empty, prefix));
                    assertEquals(List.of(of(shaft, U2 + U9)), prefixMaterialWeights(shaft, prefix));
                    assertEquals(
                            List.of(of(Materials.Ruby, U9), of(shaft, U2)),
                            prefixMaterialWeights(Materials.Ruby, prefix));
                    assertSlot(prefix, 0, "shaft", shaft, U2);
                });
    }

    @Test
    void bulletsKeepCasingAndPropellantWithoutAnEmptyPrimary() {
        Map.of(
                        MaterialPrefix.bulletGtSmall,
                        U9,
                        MaterialPrefix.bulletGtMedium,
                        2 * U9,
                        MaterialPrefix.bulletGtLarge,
                        U3)
                .forEach((prefix, amount) -> {
                    assertTrue(prefix.hasEmptyAmmunitionForm());
                    assertEquals(prefix.fixedComponents(), prefix.fixedComponents(Materials.Empty));
                    var casing = of(Materials.Brass, amount);
                    var propellant = of(Materials.Gunpowder, amount);
                    var empty = prefixMaterialWeights(Materials.Empty, prefix);
                    assertEquals(Set.of(casing, propellant), Set.copyOf(empty));
                    var bullet = prefixMaterialWeights(Materials.Ruby, prefix);
                    assertEquals(of(Materials.Ruby, amount), bullet.get(0));
                    assertEquals(empty, bullet.subList(1, bullet.size()));
                    assertEquals(
                            List.of(of(Materials.Brass, 2 * amount), propellant),
                            prefixMaterialWeights(Materials.Brass, prefix));
                    assertSlot(prefix, 0, "casing", Materials.Brass, amount);
                    assertSlot(prefix, 1, "propellant", Materials.Gunpowder, amount);
                });
    }

    private static void assertSlot(MaterialPrefix prefix, int index, String role, GTMaterial material, long amount) {
        assertTrue(MaterialChemistry.hasCompositeComponents(prefix));
        var slot = prefix.fixedComponents().get(index);
        assertEquals(role, slot.role());
        assertSame(material.resolve(), slot.material());
        assertEquals(amount, slot.amount());
    }
}
