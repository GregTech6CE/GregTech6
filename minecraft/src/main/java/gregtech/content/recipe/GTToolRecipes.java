package gregtech.content.recipe;

import gregtech.content.data.MaterialPrefix;
import gregtech.content.tool.ManualToolRecipeCatalog;
import gregtech.engine.tool.GTToolType;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** Stack/item boundary for the shared, complete original shaped tool and head recipes. */
public final class GTToolRecipes {
    private GTToolRecipes() {}

    public record Gate(
            Map<Character, Item> items,
            @Nullable String toolMaterial,
            @Nullable String onlyMaterial,
            boolean onlyStone,
            boolean skipHeadGate) {
        public static final Gate NONE = new Gate(Map.of(), null, null, false, false);
    }

    public record Pattern(
            String[] rows,
            Map<Character, MaterialPrefix> forms,
            Map<Character, GTToolType> tools,
            boolean mirror,
            boolean normalHandle,
            Gate gate) {
        public Pattern(
                String[] rows,
                Map<Character, MaterialPrefix> forms,
                Map<Character, GTToolType> tools,
                boolean mirror,
                boolean normalHandle) {
            this(rows, forms, tools, mirror, normalHandle, Gate.NONE);
        }

        public int width() {
            return rows[0].length();
        }

        public int height() {
            return rows.length;
        }

        public char at(int x, int y) {
            return rows[y].charAt(x);
        }

        public List<Character> letters() {
            return ManualToolRecipeCatalog.Pattern.letters(rows);
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Pattern other)) return false;
            return mirror == other.mirror
                    && normalHandle == other.normalHandle
                    && Arrays.equals(rows, other.rows)
                    && Objects.equals(forms, other.forms)
                    && Objects.equals(tools, other.tools)
                    && Objects.equals(gate, other.gate);
        }

        @Override
        public int hashCode() {
            int result = Objects.hash(forms, tools, mirror, normalHandle, gate);
            return 31 * result + Arrays.hashCode(rows);
        }

        @Override
        public String toString() {
            return "Pattern[rows=" + Arrays.toString(rows)
                    + ", forms=" + forms
                    + ", tools=" + tools
                    + ", mirror=" + mirror
                    + ", normalHandle=" + normalHandle
                    + ", gate=" + gate
                    + ']';
        }
    }

    private static Pattern adapt(ManualToolRecipeCatalog.Pattern source) {
        Map<Character, GTToolType> tools = new LinkedHashMap<>();
        source.tools().forEach((key, value) -> tools.put(key, GTToolType.valueOf(value.name())));
        Map<Character, Item> items = new LinkedHashMap<>();
        source.gate().items().forEach((key, value) -> items.put(key, item(value)));
        var gate = source.gate();
        return new Pattern(
                source.rows(),
                source.forms(),
                Map.copyOf(tools),
                source.mirror(),
                source.normalHandle(),
                new Gate(
                        Map.copyOf(items),
                        gate.toolMaterial(),
                        gate.onlyMaterial(),
                        gate.onlyStone(),
                        gate.skipHeadGate()));
    }

    private static Item item(String id) {
        return id == null ? null : BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }

    public static List<Pattern> shaped(GTToolType type) {
        return ManualToolRecipeCatalog.shaped(type.definition()).stream()
                .map(GTToolRecipes::adapt)
                .toList();
    }

    public static List<Pattern> heads(GTToolType type) {
        return ManualToolRecipeCatalog.heads(type.definition()).stream()
                .map(GTToolRecipes::adapt)
                .toList();
    }

    public static MaterialPrefix headPrefix(GTToolType type) {
        return ManualToolRecipeCatalog.headPrefix(type.definition());
    }

    public static Map<GTToolType, List<Pattern>> allShaped() {
        return adapt(ManualToolRecipeCatalog.allShaped());
    }

    public static Map<GTToolType, List<Pattern>> allHeads() {
        return adapt(ManualToolRecipeCatalog.allHeads());
    }

    private static Map<GTToolType, List<Pattern>> adapt(
            Map<gregtech.engine.tool.ToolDefinition, List<ManualToolRecipeCatalog.Pattern>> source) {
        Map<GTToolType, List<Pattern>> out = new LinkedHashMap<>();
        source.forEach((key, value) -> out.put(
                GTToolType.valueOf(key.name()),
                value.stream().map(GTToolRecipes::adapt).toList()));
        return Map.copyOf(out);
    }

    public static boolean isHeadAssembly(GTToolType type) {
        return ManualToolRecipeCatalog.isHeadAssembly(type.definition());
    }

    public static boolean isWoodenRollingPin(GTToolType type, Pattern pattern) {
        return type == GTToolType.ROLLING_PIN && pattern.forms().get('P') == MaterialPrefix.plate;
    }

    @Nullable
    public static Item vanilla(char letter) {
        return item(ManualToolRecipeCatalog.vanilla(letter));
    }
}
