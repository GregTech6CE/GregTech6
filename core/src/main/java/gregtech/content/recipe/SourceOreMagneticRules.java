package gregtech.content.recipe;

import gregtech.content.data.MaterialPrefix;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/** GT6 Magnetic Separator ore processing rules. */
public final class SourceOreMagneticRules {
    private SourceOreMagneticRules() {}

    public static final int POWER = 16;
    public static final boolean OPTIMIZE = true;
    public static final List<Long> CHANCES = List.of(10000L, 600L, 600L, 600L, 600L, 600L);

    public enum Size {
        WHOLE(MaterialPrefix.crushedPurified, MaterialPrefix.crushedCentrifuged, MaterialPrefix.dust, 18, 144),
        TINY(MaterialPrefix.crushedPurifiedTiny, MaterialPrefix.crushedCentrifugedTiny, MaterialPrefix.dustTiny, 2, 16);
        private final MaterialPrefix input, refined, dust;
        private final int byproductCount, ticks;

        Size(MaterialPrefix input, MaterialPrefix refined, MaterialPrefix dust, int byproductCount, int ticks) {
            this.input = input;
            this.refined = refined;
            this.dust = dust;
            this.byproductCount = byproductCount;
            this.ticks = ticks;
        }

        public MaterialPrefix input() {
            return input;
        }

        public MaterialPrefix refined() {
            return refined;
        }

        public MaterialPrefix dust() {
            return dust;
        }

        public int byproductCount() {
            return byproductCount;
        }

        public int ticks() {
            return ticks;
        }
    }

    public static boolean eligible(
            boolean valid,
            boolean antimatter,
            boolean bedrock,
            boolean hasDust,
            boolean hasWholePurified,
            boolean hasTinyPurified) {
        return valid && !antimatter && !bedrock && hasDust && hasWholePurified && hasTinyPurified;
    }

    public static MaterialPrefix refinedPrefix(Size size, Predicate<MaterialPrefix> hasForm) {
        Objects.requireNonNull(size);
        Objects.requireNonNull(hasForm);
        if (hasForm.test(size.refined())) return size.refined();
        if (hasForm.test(size.dust())) return size.dust();
        return null;
    }

    public static <M> List<M> byproducts(M self, List<M> orderedOppositeCandidates) {
        Objects.requireNonNull(self);
        Objects.requireNonNull(orderedOppositeCandidates);
        if (orderedOppositeCandidates.isEmpty()) return List.of();
        var selected = new ArrayList<M>(5);
        for (int index = 0; index < 5; index++)
            selected.add(index < orderedOppositeCandidates.size() ? orderedOppositeCandidates.get(index) : self);
        return List.copyOf(selected);
    }

    public record Output(String material, MaterialPrefix prefix, int count) {}

    public record BlockRow(String input, int ticks, int power, List<Output> outputs, List<Long> chances) {
        public BlockRow {
            Objects.requireNonNull(input);
            outputs = List.copyOf(outputs);
            chances = List.copyOf(chances);
        }

        public int inputCount() {
            return 1;
        }

        public boolean optimize() {
            return OPTIMIZE;
        }
    }

    private static final List<BlockRow> BLOCK_ROWS = List.of(
            new BlockRow(
                    "SluiceSand",
                    1296,
                    16,
                    List.of(
                            new Output("Stone", MaterialPrefix.dust, 9),
                            new Output("Iron", MaterialPrefix.dustTiny, 2),
                            new Output("Neodymium", MaterialPrefix.dustTiny, 1),
                            new Output("Nickel", MaterialPrefix.dustTiny, 1),
                            new Output("Cobalt", MaterialPrefix.dustTiny, 1),
                            new Output("Manganese", MaterialPrefix.dustTiny, 1)),
                    List.of(9640L, 5832L, 5832L, 5832L, 5832L, 5832L)),
            // Original GT6 Loader_Recipes_Ores bedrock blockDust row (retired Metallurgy Atlarus omitted).
            new BlockRow(
                    "Bedrock",
                    1296,
                    64,
                    List.of(
                            new Output("Deepslate", MaterialPrefix.dust, 9),
                            new Output("Adamantine", MaterialPrefix.dustTiny, 9),
                            new Output("RareEarth", MaterialPrefix.dustTiny, 18),
                            new Output("Neodymium", MaterialPrefix.dustTiny, 27),
                            new Output("VanadiumPentoxide", MaterialPrefix.dustTiny, 27)),
                    List.of(7000L, 3000L, 3000L, 3000L, 3000L)));

    public static List<BlockRow> blockRows() {
        return BLOCK_ROWS;
    }
}
