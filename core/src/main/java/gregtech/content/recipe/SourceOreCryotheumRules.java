package gregtech.content.recipe;

import gregtech.content.data.MaterialPrefix;
import java.util.List;

/** GT6 Cryotheum crystal-growing ore rows (Loader_Recipes_Ores 174-187). */
public final class SourceOreCryotheumRules {
    private SourceOreCryotheumRules() {}

    public static final int POWER = 0, TICKS = 256;
    public static final boolean OPTIMIZE = true;

    public enum Input {
        BLOCK_DUST,
        CRUSHED,
        CRUSHED_TINY
    }

    public record Shape(Input input, int inputCount, MaterialPrefix output, int outputCount, int cryotheumMb) {}

    private static final List<String> MATERIALS = List.of("Glowstone", "Carminite", "Nikolite", "Redstone", "Cinnabar");
    // Cryotheum U = 250 mB. Source liquid(U20,true) rounds 12.5 mB up to 13.
    private static final List<Shape> SHAPES = List.of(
            new Shape(Input.BLOCK_DUST, 1, MaterialPrefix.gemExquisite, 1, 25),
            new Shape(Input.CRUSHED, 1, MaterialPrefix.gemFlawless, 1, 13),
            new Shape(Input.CRUSHED_TINY, 9, MaterialPrefix.gemFlawless, 1, 13));

    public static List<String> materials() {
        return MATERIALS;
    }

    public static List<Shape> shapes() {
        return SHAPES;
    }
}
