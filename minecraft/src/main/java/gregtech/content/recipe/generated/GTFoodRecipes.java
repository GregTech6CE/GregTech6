package gregtech.content.recipe.generated;

import static gregtech.content.recipe.generated.GeneratedRows.*;
import static gregtech.engine.recipe.chem.Rounding.CEIL;
import static gregtech.engine.recipe.chem.Rounding.FLOOR;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialGroups;
import gregtech.engine.recipe.chem.ChemRecipe;
import java.util.ArrayList;
import java.util.List;

/** Industrial rows from Loader_Recipes_Food. Source ordinals are also recipe identities. */
public final class GTFoodRecipes {
    private static final String SOURCE = "gt6@3703e403/Loader_Recipes_Food:row/";

    private record Form(String prefix, int count, int ticks) {}

    private static final Form[] MEAT_FORMS = {
        new Form("dustTiny", 1, 16), new Form("dustSmall", 1, 36), new Form("dust", 1, 144),
        new Form("nugget", 1, 16), new Form("chunkGt", 1, 36), new Form("billet", 1, 96),
        new Form("ingot", 1, 144),
    };

    private GTFoodRecipes() {}

    public static void register() {
        List<ChemRecipe> rows = new ArrayList<>();
        meatRows(rows);
        waterRows(rows);
        flourGrainsRows(rows);
        compressorRows(rows);
        sourceRows(rows);
        publish("food recipes", rows);
    }

    private static void meatRows(List<ChemRecipe> rows) {
        for (String[] meat : new String[][] {
            {"MeatRaw", "MeatRotten"}, {"MeatCooked", "MeatRotten"},
            {"FishRaw", "FishRotten"}, {"FishCooked", "FishRotten"}
        }) {
            for (Form form : MEAT_FORMS)
                row(SOURCE + "1-28/" + meat[0] + "/" + form.prefix, "Fermenter", 16, form.ticks)
                        .item(form(form.prefix, meat[0], form.count))
                        .out(form(form.prefix, meat[1], form.count))
                        .add(rows);
        }
    }

    private static void waterRows(List<ChemRecipe> rows) {
        String source = SOURCE + "581";
        milk(rows, source, "Milk", "Milk");
        milk(rows, source, "Honey", "Honey");
        milk(rows, source, "Honeydew", "Honeydew");
    }

    private static void milk(List<ChemRecipe> rows, String source, String material, String fluidKey) {
        row(source, "Mixer", 16, 16)
                .item(dust(material, U(1)))
                .fluid(waters(500))
                .out(nativeFluid(fluidKey, 1000))
                .add(rows);
    }

    /** Loader_Recipes_Food:719-724: flour grain turns raw and rotten meat into the ingot form. */
    private static void flourGrainsRows(List<ChemRecipe> rows) {
        for (GTMaterial grain : group(MaterialGroups.FlourGrains)) {
            String name = grain.getName();
            if (!hasForm("dust", name)) continue;
            for (String meat : new String[] {"MeatRaw", "FishRaw", "MeatRotten", "FishRotten"}) {
                if (!hasForm("ingot", meat)) continue;
                row(SOURCE + "719/" + name + "/" + meat, "Mixer", 16, 16)
                        .item(dust(name, U(1)))
                        .item(dust(meat, U(1)))
                        .out(ingot(meat, U(1)))
                        .add(rows);
            }
        }
    }

    private static boolean hasForm(String prefixName, String materialName) {
        var material = gregtech.engine.material.GTMaterialRegistry.get(materialName);
        if (material == null || !material.resolve().isValid()) return false;
        var entry = gregtech.content.data.MaterialPrefixes.all().get(prefixName);
        if (entry == null) return false;
        var prefix = entry.getDelegate();
        if (prefix != null)
            return !gregtech.content.registry.GTItems.getStack(prefix, material.resolve(), 1)
                    .isEmpty();
        var block = entry.getBlockDelegate();
        return block != null
                && !gregtech.content.registry.GTBlocks.getStack(block, material.resolve())
                        .isEmpty();
    }

    /** Loader_Recipes_Food:56-60: compressed meat forms, without the IC2-only extra rows. */
    private static void compressorRows(List<ChemRecipe> rows) {
        for (String material : new String[] {
            "MeatRotten", "MeatRaw", "MeatCooked", "FishRotten", "FishRaw", "FishCooked", "SoylentGreen", "Tofu"
        }) {
            compressed(rows, material, "dustTiny", "nugget");
            compressed(rows, material, "dustSmall", "chunkGt");
            compressed(rows, material, "dust", "ingot");
        }
    }

    private static void compressed(List<ChemRecipe> rows, String material, String inputPrefix, String outputPrefix) {
        if (!hasForm(inputPrefix, material) || !hasForm(outputPrefix, material)) return;
        row(SOURCE + "56/" + material + "/" + inputPrefix, "Compressor", 16, 16)
                .item(form(inputPrefix, material, 1))
                .out(form(outputPrefix, material, 1))
                .add(rows);
    }

    private static void sourceRows(List<ChemRecipe> rows) {
        row(SOURCE, "Mixer", 16, 16, 29)
                .fluid(nativeFluid("RoyalJelly", 100))
                .fluid(nativeFluid("Honeydew", 200))
                .out(nativeFluid("Ambrosia", 400))
                .add(rows);
        row(SOURCE, "Mixer", 16, 16, 30)
                .item(dust("Milk", thousandths(1000)))
                .fluid(nativeFluid("Soda", 500))
                .out(nativeFluid("Milk_Spoiled", 1000))
                .add(rows);
        row(SOURCE, "Distillery", 16, 16, 31)
                .kept(selector(0))
                .fluid(nativeFluid("RoyalJelly", 10))
                .out(dust("Sugar", thousandths(1000)))
                .out(nativeFluid("DistW", 1))
                .add(rows);
        row(SOURCE, "Distillery", 16, 16, 32)
                .kept(selector(0))
                .fluid(nativeFluid("Honey", 100))
                .out(dust("Sugar", thousandths(500)))
                .out(nativeFluid("DistW", 10))
                .add(rows);
        row(SOURCE, "Distillery", 16, 16, 33)
                .kept(selector(0))
                .fluid(nativeFluid("Honeydew", 100))
                .out(dust("Sugar", thousandths(1000)))
                .out(nativeFluid("DistW", 10))
                .add(rows);
        row(SOURCE, "Distillery", 16, 80, 34)
                .kept(selector(0))
                .fluid(nativeFluid("Juice_Reed", 100))
                .out(dust("Sugar", thousandths(1000)))
                .out(nativeFluid("DistW", 50))
                .add(rows);
        row(SOURCE, "Distillery", 16, 80, 35)
                .kept(selector(0))
                .fluid(nativeFluid("Juice_Beet", 100))
                .out(dust("Sugar", thousandths(1000)))
                .out(nativeFluid("DistW", 50))
                .add(rows);
        row(SOURCE, "Distillery", 16, 80, 36)
                .kept(selector(0))
                .fluid(nativeFluid("Juice_Cactus", 100))
                .out(nativeFluid("DistW", 50))
                .add(rows);
        row(SOURCE, "Distillery", 16, 80, 37)
                .kept(selector(0))
                .fluid(nativeFluid("Sap_Maple", 125))
                .out(nativeFluid("Syrup_Maple", 50))
                .out(nativeFluid("DistW", 50))
                .add(rows);
        row(SOURCE, "Injector", 16, 16, 58)
                .item(dust("Mg", thousandths(1000)))
                .fluid(water(waterUnits(1000), FLOOR))
                .out(nativeFluid("MnWtr", 1000))
                .add(rows);
        row(SOURCE, "Injector", 16, 16, 59)
                .item(dust("Ca", thousandths(1000)))
                .fluid(water(waterUnits(1000), FLOOR))
                .out(nativeFluid("MnWtr", 1000))
                .add(rows);
        row(SOURCE, "Injector", 16, 16, 60)
                .fluid(water(waterUnits(250), FLOOR))
                .fluid(gas("CO2", thousandths(250), CEIL))
                .out(nativeFluid("Soda", 250))
                .add(rows);
        row(SOURCE, "Injector", 16, 16, 61)
                .fluid(nativeFluid("MnWtr", 250))
                .fluid(gas("CO2", thousandths(250), CEIL))
                .out(nativeFluid("Mineralsoda", 250))
                .add(rows);
        row(SOURCE, "Fermenter", 16, 64, 62)
                .kept(selector(0))
                .fluid(nativeFluid("Milk", 50))
                .out(nativeFluid("Milk_Spoiled", 50))
                .add(rows);
        row(SOURCE, "Drying", 16, 200, 79)
                .fluid(nativeFluid("Sap_Maple", 250))
                .out(dust("Sugar", thousandths(1000)))
                .out(nativeFluid("DistW", 100))
                .add(rows);
        row(SOURCE, "Drying", 16, 100, 80)
                .fluid(nativeFluid("Juice_Reed", 200))
                .out(dust("Sugar", thousandths(1000)))
                .out(nativeFluid("DistW", 50))
                .add(rows);
        row(SOURCE, "Drying", 16, 100, 81)
                .fluid(nativeFluid("Juice_Cactus", 200))
                .out(nativeFluid("DistW", 50))
                .add(rows);
        row(SOURCE, "Coagulator", 0, 256, 90)
                .fluid(nativeFluid("Slime_Green", 250))
                .out(vanilla("slime_ball", 1))
                .add(rows);
        row(SOURCE, "Melter", 16, 1, 92)
                .fluid(nativeFluid("Oil_Sunflower", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Melter", 16, 1, 93)
                .fluid(nativeFluid("Oil_Olive", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Melter", 16, 1, 94)
                .fluid(nativeFluid("Oil_Nut", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Melter", 16, 1, 95)
                .fluid(nativeFluid("Oil_Hemp", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Melter", 16, 1, 96)
                .fluid(nativeFluid("Oil_Lin", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Melter", 16, 1, 97)
                .fluid(nativeFluid("Oil_Seed", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Melter", 16, 1, 98)
                .fluid(nativeFluid("Oil_Fish", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Melter", 16, 1, 99)
                .fluid(nativeFluid("Ice", 1))
                .out(water(waterUnits(1), FLOOR))
                .add(rows);
        row(SOURCE, "Smelter", 16, 1, 100)
                .fluid(nativeFluid("Oil_Sunflower", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Smelter", 16, 1, 101)
                .fluid(nativeFluid("Oil_Olive", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Smelter", 16, 1, 102)
                .fluid(nativeFluid("Oil_Nut", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Smelter", 16, 1, 103)
                .fluid(nativeFluid("Oil_Hemp", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Smelter", 16, 1, 104)
                .fluid(nativeFluid("Oil_Lin", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Smelter", 16, 1, 105)
                .fluid(nativeFluid("Oil_Seed", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Smelter", 16, 1, 106)
                .fluid(nativeFluid("Oil_Fish", 1))
                .out(nativeFluid("Oil_Frying", 1))
                .add(rows);
        row(SOURCE, "Smelter", 16, 1, 107)
                .fluid(nativeFluid("Ice", 1))
                .out(water(waterUnits(1), FLOOR))
                .add(rows);
        row(SOURCE, "Mixer", 16, 16, 111)
                .item(dust("Sugar", thousandths(1000)))
                .item(dust("Cocoa", thousandths(1000)))
                .out(dust("Chocolate", thousandths(2000)))
                .add(rows);
        row(SOURCE, "Mixer", 16, 16, 112)
                .item(form("gemChipped", "Sugar", 4))
                .item(dust("Cocoa", thousandths(1000)))
                .out(dust("Chocolate", thousandths(2000)))
                .add(rows);
        row(SOURCE, "Mixer", 16, 16, 113)
                .item(dust("Sugar", thousandths(250)))
                .item(dust("Cocoa", thousandths(250)))
                .out(dust("Chocolate", thousandths(500)))
                .add(rows);
        row(SOURCE, "Mixer", 16, 16, 114)
                .item(form("gemChipped", "Sugar", 1))
                .item(dust("Cocoa", thousandths(250)))
                .out(dust("Chocolate", thousandths(500)))
                .add(rows);
        row(SOURCE, "Mixer", 16, 16, 115)
                .item(dust("Sugar", U(1, 9)))
                .item(dust("Cocoa", U(1, 9)))
                .out(dust("Chocolate", U(2, 9)))
                .add(rows);
    }
}
