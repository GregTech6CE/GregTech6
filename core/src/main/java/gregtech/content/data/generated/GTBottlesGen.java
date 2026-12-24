package gregtech.content.data.generated;

/**
 * Imported bottle mappings; the historical tools/extract_gt6_bottles.py is absent from this repository.
 *
 * <p>GT6's {@code MultiItemBottles} drink table: the selected bottle item id, its display name and the
 * GT6 fluid expression the bottle holds ({@code FL.Beer} -> {@code Beer}, {@code FL.make("potion.x",
 * 250)} -> {@code potion.x}, {@code MT.HolyWater.liquid(...)} -> {@code HolyWater}), in GT6 file
 * order. A bottle is 250&nbsp;mB of that fluid. The key is resolved on the Java side through the port's
 * own lookups ({@code GTDrinks.fluidForField} / {@code GTFluids.still}), so a renamed port fluid
 * needs no change here.
 */
public final class GTBottlesGen {
    private GTBottlesGen() {}

    /** {@code id, display, GT6 fluid key} triples, in GT6 file order. */
    public static final String[] ENTRIES = {
        "olive_oil", "Olive Oil", "Oil_Olive",
        "sunflower_oil", "Sunflower Oil", "Oil_Sunflower",
        "nut_oil", "Nut Oil", "Oil_Nut",
        "seed_oil", "Seed Oil", "Oil_Seed",
        "hemp_oil", "Hemp Oil", "Oil_Hemp",
        "lin_oil", "Lin Oil", "Oil_Lin",
        "fish_oil", "Fish Oil", "Oil_Fish",
        "minecraft:honey_bottle", "Honey", "Honey",
        "green_slime_bottle", "Green Slime Bottle", "Slime_Green",
        "medicine", "Medicine", "Med_Heal",
        "laxative", "Laxative", "Med_Laxative",
        "ink_bottle", "Ink Bottle", "squidink",
        "lubricant_bottle", "Lubricant Bottle", "Lubricant",
        "mercury_bottle", "Mercury Bottle", "Hg",
        "glue_bottle", "Glue Bottle", "Glue",
    };
    // clouded_bottle (meta 32761) has no fluid binding in GT6.
}
