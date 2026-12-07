package gregtech.content.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.BasicMachineCraftingRecipes.Circuit;
import gregtech.content.data.BasicMachineCraftingRecipes.Component;
import gregtech.content.data.BasicMachineCraftingRecipes.ComponentType;
import gregtech.content.data.BasicMachineCraftingRecipes.FluidContainer;
import gregtech.content.data.BasicMachineCraftingRecipes.RegistryTag;
import gregtech.content.data.BasicMachineCraftingRecipes.TagRef;
import gregtech.content.data.BasicMachineCraftingRecipes.TierWire;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link MachineRecipeIngredients} spec parsing and fail-fast guards. */
class MachineRecipeIngredientsTest {
    private static GTMaterial validMockMaterial(String name) {
        GTMaterial material = mock(GTMaterial.class);
        when(material.isValid()).thenReturn(true);
        when(material.getName()).thenReturn(name);
        return material;
    }

    @Test
    void rejectsMalformedBlankAndRemovedSpecKinds() {
        GTMaterial steel = validMockMaterial("Steel");
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve(null, steel, 1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("", steel, 1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("   ", steel, 1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("no_colon", steel, 1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve(":missing_kind", steel, 1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("item:", steel, 1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("tag:   ", steel, 1));

        // Dead legacy spec kinds removed in #488 must fail fast instead of falling back to casings.
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("part:18002", steel, 1));
        assertThrows(
                IllegalArgumentException.class,
                () -> MachineRecipeIngredients.resolve("oredict:gt:re-battery1", steel, 1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("wiretier:2", steel, 1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("unknown:foo", steel, 1));
    }

    @Test
    void resolvesTagContainerCircuitAndCopperTierWireSpecs() {
        GTMaterial steel = validMockMaterial("Steel");
        assertEquals(
                Map.of("tag", "forge:ingots/iron"),
                MachineRecipeIngredients.resolve("tag:forge:ingots/iron", steel, 1));
        assertEquals(
                Map.of("type", "gt6ce:finite_fluid_container_1000", "fluid", "Water"),
                MachineRecipeIngredients.resolve("container1000:Water", steel, 1));
        assertEquals(
                Map.of("tag", "gt6ce:circuits_tier_3_plus"), MachineRecipeIngredients.resolve("circuit:3", steel, 1));
        assertEquals(
                Map.of("tag", "gt6ce:cable_01/any_copper"), MachineRecipeIngredients.resolve("cabletier:2", steel, 1));

        assertEquals(
                Map.of("tag", "gt6ce:glass_colorless"),
                MachineRecipeIngredients.resolve(TagRef.GLASS_COLORLESS, steel));
        assertEquals(
                Map.of("tag", "gt6ce:custom_tag"),
                MachineRecipeIngredients.resolve(new RegistryTag("gt6ce:custom_tag"), steel));
        assertEquals(
                Map.of("type", "gt6ce:finite_fluid_container_1000", "fluid", "Honey"),
                MachineRecipeIngredients.resolve(FluidContainer.HONEY, steel));
        assertEquals(
                Map.of("tag", "gt6ce:circuits_tier_4_plus"), MachineRecipeIngredients.resolve(new Circuit(4), steel));
        assertEquals(
                Map.of("tag", "gt6ce:cable_01/any_copper"),
                MachineRecipeIngredients.resolve(new TierWire(2, true), steel));
        assertEquals(
                Map.of("tag", "gt6ce:wire_04/any_copper"),
                MachineRecipeIngredients.resolve(new TierWire(2, false), steel));
    }

    @Test
    void rejectsUnknownPrefixMaterialAndInvalidComponentTier() {
        GTMaterial steel = validMockMaterial("Steel");
        assertThrows(
                IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("mat:not_a_prefix", steel, 1));
        assertThrows(
                IllegalArgumentException.class,
                () -> MachineRecipeIngredients.resolve("block:not_a_block_prefix", steel, 1));
        assertThrows(
                IllegalStateException.class,
                () -> MachineRecipeIngredients.resolve("mat:plate@NoSuchMaterial999", steel, 1));
        assertThrows(
                IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("il:UNKNOWN_ARRAY", steel, 1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("il:MOTORS", steel, -1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("il:MOTORS", steel, 99));
        assertThrows(
                IllegalArgumentException.class,
                () -> MachineRecipeIngredients.resolve(new Component(ComponentType.MOTORS, 99), steel));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("mat:plate", null, 1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("pipe:small", null, 1));
        assertThrows(IllegalArgumentException.class, () -> MachineRecipeIngredients.resolve("wire:1", null, 1));
    }
}
