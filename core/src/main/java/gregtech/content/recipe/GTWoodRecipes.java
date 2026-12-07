package gregtech.content.recipe;

import static gregtech.content.recipe.WoodCraftingRow.Source.woods;
import static gregtech.content.recipe.WoodCraftingRow.Tool.FILE;
import static gregtech.content.recipe.WoodCraftingRow.Tool.SAW;
import static gregtech.content.recipe.WoodCraftingRow.shaped;
import static gregtech.content.recipe.WoodCraftingRow.shapeless;

import gregtech.content.data.MaterialPrefix;
import gregtech.content.recipe.WoodCraftingRow.Key;
import gregtech.content.recipe.WoodCraftingRow.MaterialForm;
import gregtech.content.recipe.WoodCraftingRow.Source;
import gregtech.content.recipe.WoodCraftingRow.WoodBlock;
import gregtech.content.recipe.WoodCraftingRow.WoodForm;
import java.util.List;
import java.util.stream.Stream;

/**
 * GT6 tree-species crafting-table wood recipes (logs, stripped logs, planks, sticks) for the nine
 * registered GT wood species.
 */
public final class GTWoodRecipes {
    private GTWoodRecipes() {}

    public record Species(String id, String log, String planks, String strippedLog, String material, Source source) {}

    public static final List<Species> SPECIES = List.of(
            new Species(
                    "rubber",
                    "log_rubber",
                    "planks_rubber",
                    "stripped_log_rubber",
                    "WoodRubber",
                    new Source("LoaderWoodDictionary.java", 69)),
            new Species(
                    "maple",
                    "log_maple",
                    "planks_maple",
                    "stripped_log_maple",
                    "Maple",
                    new Source("LoaderWoodDictionary.java", 71)),
            new Species(
                    "willow",
                    "log_willow",
                    "planks_willow",
                    "stripped_log_willow",
                    "Willow",
                    new Source("LoaderWoodDictionary.java", 73)),
            new Species(
                    "blue_mahoe",
                    "log_blue_mahoe",
                    "planks_blue_mahoe",
                    "stripped_log_blue_mahoe",
                    "BlueMahoe",
                    new Source("LoaderWoodDictionary.java", 75)),
            new Species(
                    "hazel",
                    "log_hazel",
                    "planks_hazel",
                    "stripped_log_hazel",
                    "Hazel",
                    new Source("LoaderWoodDictionary.java", 91)),
            new Species(
                    "cinnamon",
                    "log_cinnamon",
                    "planks_cinnamon",
                    "stripped_log_cinnamon",
                    "Cinnamonwood",
                    new Source("LoaderWoodDictionary.java", 93)),
            new Species(
                    "coconut",
                    "log_coconut",
                    "planks_coconut",
                    "stripped_log_coconut",
                    "Coconutwood",
                    new Source("LoaderWoodDictionary.java", 95)),
            new Species(
                    "rainbowood",
                    "log_rainbowood",
                    "planks_rainbowood",
                    "stripped_log_rainbowood",
                    "Rainbowood",
                    new Source("LoaderWoodDictionary.java", 97)),
            new Species(
                    "bluespruce",
                    "log_bluespruce",
                    "planks_bluespruce",
                    "stripped_log_bluespruce",
                    "BlueSpruce",
                    new Source("LoaderWoodDictionary.java", 113)));

    /** Crafting rows in GT6's own order per species. */
    public static final List<WoodCraftingRow> CRAFT_ROWS =
            SPECIES.stream().flatMap(species -> recipes(species).stream()).toList();

    /** Registered building-category rows, in publication order. */
    public static List<WoodCraftingRow> buildingRows() {
        return Stream.of(CRAFT_ROWS, NaturalWoodCraftingRows.ROWS, VanillaWoodCraftingRows.ROWS)
                .flatMap(List::stream)
                .toList();
    }

    private static List<WoodCraftingRow> recipes(Species species) {
        String path = species.id() + "/";
        var log = new WoodBlock(WoodForm.LOG, species.id());
        var planks = new WoodBlock(WoodForm.PLANKS, species.id());
        var stripped = new WoodBlock(WoodForm.STRIPPED, species.id());
        var rod = new MaterialForm(MaterialPrefix.stick, species.material());
        var longRod = new MaterialForm(MaterialPrefix.stickLong, species.material());
        var saw = new Key('s', SAW);
        var file = new Key('f', FILE);
        var logKey = new Key('L', log);
        var strippedKey = new Key('B', stripped);
        var plankKey = new Key('P', planks);
        return List.of(
                shaped(path + "log_to_sticks", woods(183), longRod, 2, List.of("sLf"), saw, logKey, file),
                shaped(path + "log_to_planks_saw", woods(184), planks, 4, List.of("s", "L"), saw, logKey),
                shapeless(path + "log_to_planks_hand", woods(185), planks, 2, log),
                shaped(path + "stripped_to_sticks", woods(203), longRod, 3, List.of("sBf"), saw, strippedKey, file),
                shaped(path + "stripped_to_planks_saw", woods(204), planks, 5, List.of("s", "B"), saw, strippedKey),
                shapeless(path + "stripped_to_planks_hand", woods(205), planks, 3, stripped),
                shaped(path + "planks_to_sticks_hand", woods(243), rod, 2, List.of("P", "P"), plankKey),
                shaped(path + "planks_to_sticks_saw", woods(244), rod, 2, List.of("s", "P"), saw, plankKey));
    }
}
