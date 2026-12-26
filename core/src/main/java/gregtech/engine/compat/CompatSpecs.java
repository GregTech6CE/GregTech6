package gregtech.engine.compat;

import java.util.List;

/**
 * Loader-neutral compat rows. Platforms resolve registry names, tags and GT forms;
 * this package does not reference Minecraft or a third-party mod API.
 */
public final class CompatSpecs {
    private CompatSpecs() {}

    public enum Op {
        SAW,
        ONE,
        TWO,
        THREE,
        GENERIFY,
        BATH
    }

    public sealed interface Stack permits Stack.Item, Stack.Tag, Stack.Form {
        int count();

        record Item(String id, int count) implements Stack {}
        /** Forge {@code forge:} tag and NeoForge {@code c:} tag for the same ingredient. */
        record Tag(String forgeTag, String neoTag, int count) implements Stack {}

        record Form(String prefix, String material, int count) implements Stack {}
    }

    public record MachineRow(
            String id,
            String map,
            Op op,
            List<Stack> inputs,
            List<Stack> outputs,
            String fluid,
            int fluidAmount,
            long eut,
            long duration,
            boolean food,
            long lubricant,
            boolean optimize,
            String source,
            List<Integer> catalysts) {
        public MachineRow {
            catalysts = List.copyOf(catalysts);
            for (int index : catalysts)
                if (index < 0 || index >= inputs.size())
                    throw new IllegalArgumentException("Catalyst outside inputs: " + id);
        }

        public MachineRow(
                String id,
                String map,
                Op op,
                List<Stack> inputs,
                List<Stack> outputs,
                String fluid,
                int fluidAmount,
                long eut,
                long duration,
                boolean food,
                long lubricant,
                boolean optimize,
                String source) {
            this(
                    id,
                    map,
                    op,
                    inputs,
                    outputs,
                    fluid,
                    fluidAmount,
                    eut,
                    duration,
                    food,
                    lubricant,
                    optimize,
                    source,
                    List.of());
        }
    }

    public record CraftingRow(String id, Stack output, List<Stack> inputs, String source) {}

    /** One-character pattern symbols. The platform writes a shaped crafting recipe. */
    public record ShapedKey(String symbol, Stack stack) {}

    public record ShapedRow(
            String id, Stack output, List<String> pattern, List<ShapedKey> keys, String source, boolean toolRecipe) {
        public ShapedRow(String id, Stack output, List<String> pattern, List<ShapedKey> keys, String source) {
            this(id, output, pattern, keys, source, false);
        }
    }

    public record Removal(String recipeId, String source) {}

    public record Module(
            String modernId,
            boolean forge,
            boolean neo,
            String originalClass,
            List<MachineRow> machines,
            List<CraftingRow> crafting,
            List<ShapedRow> shaped,
            List<Removal> removals,
            List<String> deferred) {}

    public static List<Module> modules() {
        return List.of(
                ImmersiveEngineeringCompat.module(),
                AppliedEnergisticsCompat.module(),
                ProjectRedCompat.module(),
                HarvestCraftCompat.module());
    }
}
