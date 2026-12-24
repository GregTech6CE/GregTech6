package gregtech.content.recipe;

import java.util.List;

/** Beet processing supplies the industrial sugar distillery. */
public final class CropProcessingCatalog {
    private CropProcessingCatalog() {}

    public record Row(String input, String fluid, int amount, long chance, String residue) {}

    public static final List<Row> ROWS = List.of(
            new Row("minecraft:beetroot", "Juice_Beet", 200, 7000, "vegetable_remains"));

    public static int pressed(int amount) {
        return amount - (amount < 100 ? amount / 3 : 1 + amount / 250) * 25;
    }
}
