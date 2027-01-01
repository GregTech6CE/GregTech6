package gregtech.content.recipe.generated;

import static gregtech.content.recipe.generated.GeneratedRows.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.engine.recipe.chem.ChemIngredient;
import gregtech.engine.recipe.chem.ChemRecipe;
import gregtech.engine.recipe.chem.ChemRecipe.ChemOutput;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GTOreRecipesTest {
    @Test
    void siftingAndMagneticSeparatorRowsHaveUniqueItemInputs() {
        Set<String> seen = new HashSet<>();
        for (ChemRecipe row : GTOreRecipes.definitions()) {
            if (!"Sifting".equals(row.map()) && !"MagneticSeparator".equals(row.map())) continue;
            String key = row.map() + ":" + row.inputs();
            assertTrue(seen.add(key), () -> "Duplicate recipe input in GTOreRecipes: " + key + " (" + row.source() + ")");
        }
    }

    @Test
    void ordinaryLavaDoesNotInheritVolcanicLavaYields() {
        List<ChemRecipe> rows = GTOreRecipes.definitions();
        var lava = new ChemRecipe.ChemFluidInput(nativeFluid("Lava", 100), ChemRecipe.Role.CONSUMED);
        var ordinary = rows.stream()
                .filter(row -> row.map().equals("Centrifuge") && row.inputs().isEmpty()
                        && row.fluidInputs().equals(List.of(lava)))
                .toList();
        assertEquals(1, ordinary.size());
        assertEquals(288L, ordinary.get(0).ticks());
        assertEquals(new ChemOutput(form("dustTiny", "Basalt", 1), 8000), ordinary.get(0).outputs().get(0));
    }

    @Test
    void restoresVanillaAndDiggableSiftingRowsFromOriginalLoader() {
        List<ChemRecipe> rows = GTOreRecipes.definitions();

        ChemRecipe grass = find(rows, "Sifting", vanilla("grass_block", 1));
        assertEquals(16L, grass.eut());
        assertEquals(144L, grass.ticks());
        assertEquals(
                List.of(
                        new ChemOutput(vanilla("coarse_dirt", 1), 8000),
                        new ChemOutput(vanilla("wheat_seeds", 1), 2000),
                        new ChemOutput(vanilla("melon_seeds", 1), 1000),
                        new ChemOutput(vanilla("pumpkin_seeds", 1), 1000),
                        new ChemOutput(vanilla("beetroot_seeds", 1), 1000)),
                grass.outputs());

        ChemRecipe dirt = find(rows, "Sifting", vanilla("dirt", 1));
        assertEquals(
                List.of(
                        new ChemOutput(vanilla("coarse_dirt", 1), 8000),
                        new ChemOutput(vanilla("wheat_seeds", 1), 500),
                        new ChemOutput(vanilla("melon_seeds", 1), 250),
                        new ChemOutput(vanilla("pumpkin_seeds", 1), 250),
                        new ChemOutput(vanilla("beetroot_seeds", 1), 250)),
                dirt.outputs());

        ChemRecipe coarseDirt = find(rows, "Sifting", vanilla("coarse_dirt", 1));
        assertEquals(
                List.of(
                        new ChemOutput(dust("Sand", thousandths(1000)), 4500),
                        new ChemOutput(dust("Stone", thousandths(1000)), 3000),
                        new ChemOutput(dust("ClayBrown", thousandths(1000)), 250),
                        new ChemOutput(tech("clay_ball_brown", 1), 100)),
                coarseDirt.outputs());

        ChemRecipe gravel = find(rows, "Sifting", vanilla("gravel", 1));
        assertEquals(
                List.of(
                        new ChemOutput(dust("Sand", thousandths(1000)), 9000),
                        new ChemOutput(dust("Deepslate", thousandths(1000)), 5000),
                        new ChemOutput(form("rockGt", "Stone", 1), 2500),
                        new ChemOutput(dust("Clay", thousandths(1000)), 500),
                        new ChemOutput(vanilla("clay_ball", 1), 200),
                        new ChemOutput(vanilla("flint", 1), 5000),
                        new ChemOutput(dust("MilkyQuartz", thousandths(250)), 500),
                        new ChemOutput(gem("MilkyQuartz", thousandths(1000)), 100)),
                gravel.outputs());

        assertEquals(
                List.of(new ChemOutput(vanilla("dirt", 1), 9000)),
                find(rows, "Sifting", tech("mud", 1)).outputs());
        assertEquals(
                List.of(new ChemOutput(vanilla("dirt", 1), 9000)),
                find(rows, "Sifting", vanilla("mud", 1)).outputs());

        assertEquals(
                List.of(
                        new ChemOutput(vanilla("coarse_dirt", 1), 8000),
                        new ChemOutput(dust("Ash", thousandths(250)), 1000)),
                find(rows, "Sifting", vanilla("podzol", 1)).outputs());

        assertEquals(
                new ChemOutput(vanilla("coarse_dirt", 1), 8000),
                find(rows, "Sifting", vanilla("mycelium", 1)).outputs().get(0));

        assertEquals(
                find(rows, "Sifting", vanilla("soul_sand", 1)).outputs(),
                find(rows, "Sifting", vanilla("soul_soil", 1)).outputs());
        assertEquals(
                find(rows, "Centrifuge", vanilla("soul_sand", 1)).outputs(),
                find(rows, "Centrifuge", vanilla("soul_soil", 1)).outputs());
    }

    @Test
    void restoresBedrockDustMagneticSeparatorRow() {
        ChemRecipe bedrock = find(GTOreRecipes.definitions(), "MagneticSeparator", form("dust", "Bedrock", 1));
        assertTrue(bedrock.optimize());
        assertEquals(64L, bedrock.eut());
        assertEquals(144L, bedrock.ticks());
        assertEquals(
                List.of(
                        new ChemOutput(form("dust", "Deepslate", 1), 7000),
                        new ChemOutput(form("dustTiny", "Adamantine", 1), 3000),
                        new ChemOutput(form("dustTiny", "RareEarth", 2), 3000),
                        new ChemOutput(form("dustTiny", "Nd", 3), 3000),
                        new ChemOutput(form("dustTiny", "V2O5", 3), 3000)),
                bedrock.outputs());
        assertFalse(bedrock.outputs().stream()
                .map(ChemOutput::ingredient)
                .filter(ChemIngredient.ItemForm.class::isInstance)
                .map(ChemIngredient.ItemForm.class::cast)
                .anyMatch(item -> "Atlarus".equals(item.material()) || "Atl".equals(item.material())));
    }

    @Test
    void restoresBlackSandSiftingAndMagneticSeparatorRows() {
        List<ChemRecipe> rows = GTOreRecipes.definitions();

        assertBlackSand(rows, "sand_magnetite", "Deepslate", "Mn", "Sn", "Zn");
        assertBlackSand(rows, "sand_basalt_magnetite", "Basalt", "Au", "Cu", "Ni");
        assertBlackSand(rows, "sand_granite_magnetite", "GraniteBlack", "Ag", "Pb", "Co");
    }

    private static void assertBlackSand(
            List<ChemRecipe> rows, String sandId, String rock, String first, String second, String third) {
        ChemRecipe sifting = find(rows, "Sifting", tech(sandId, 1));
        assertEquals(16L, sifting.eut());
        assertEquals(144L, sifting.ticks());
        assertEquals(
                List.of(
                        new ChemOutput(form("dust", rock, 3), 7500),
                        new ChemOutput(form("dust", "RedSand", 3), 5000),
                        new ChemOutput(form("nugget", first, 6), 2500),
                        new ChemOutput(form("nugget", second, 12), 2500),
                        new ChemOutput(form("nugget", third, 3), 2500)),
                sifting.outputs());

        ChemRecipe magnetic = find(rows, "MagneticSeparator", tech(sandId, 1));
        assertEquals(16L, magnetic.eut());
        assertEquals(144L, magnetic.ticks());
        assertEquals(
                List.of(
                        new ChemOutput(form("dust", rock, 3), 7500),
                        new ChemOutput(form("dust", "RedSand", 6), 5000),
                        new ChemOutput(form("dustTiny", first, 12), 2500),
                        new ChemOutput(form("dustTiny", second, 6), 2500),
                        new ChemOutput(form("dustTiny", third, 6), 2500)),
                magnetic.outputs());

        assertNotNull(find(rows, "Centrifuge", tech(sandId, 1)));
    }

    private static ChemRecipe find(List<ChemRecipe> rows, String map, ChemIngredient input) {
        ChemRecipe match = rows.stream()
                .filter(row -> map.equals(row.map())
                        && row.inputs().size() == 1
                        && input.equals(row.inputs().get(0).ingredient()))
                .findFirst()
                .orElse(null);
        assertNotNull(match, () -> "Missing row for map=" + map + ", input=" + input);
        return match;
    }
}
