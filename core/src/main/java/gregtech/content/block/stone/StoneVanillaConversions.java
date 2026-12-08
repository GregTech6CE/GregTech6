package gregtech.content.block.stone;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 1:1 conversions and common-tag membership for GT6 stones that overlap vanilla blocks.
 *
 * <p>Granite, diorite, and andesite share 9U rock value with their vanilla counterparts, so both
 * plain stone and smooth/polished blocks convert losslessly in both directions. Basalt is one-way
 * only (GT basalt to vanilla basalt) so cheap Nether basalt generators cannot bypass tier-2 GT
 * basalt.</p>
 */
public final class StoneVanillaConversions {
    private StoneVanillaConversions() {}

    /** A 1:1 conversion mapping between a GT stone block and its vanilla counterpart. */
    public record Entry(StoneType stoneType, StoneVariant variant, String vanillaItemPath, boolean bidirectional) {
        /** Registry path of the GT block under {@code gt6ce:}, e.g. {@code stone_granite_stone}. */
        public String gtBlockPath() {
            return stoneType.registryId() + "_" + variant.registrySuffix();
        }
    }

    /** Recipe mechanism used to expose a 1:1 stone conversion. */
    public enum RecipeKind {
        SHAPELESS,
        STONECUTTING
    }

    /** One concrete 1:1 conversion recipe row emitted into the runtime recipe manager. */
    public record ConversionRecipe(
            String path,
            String inputNamespace,
            String inputPath,
            String outputNamespace,
            String outputPath,
            RecipeKind kind) {}

    private static final List<Entry> ALL = List.of(
            new Entry(StoneType.GRANITE, StoneVariant.STONE, "granite", true),
            new Entry(StoneType.GRANITE, StoneVariant.SMOOTH, "polished_granite", true),
            new Entry(StoneType.DIORITE, StoneVariant.STONE, "diorite", true),
            new Entry(StoneType.DIORITE, StoneVariant.SMOOTH, "polished_diorite", true),
            new Entry(StoneType.ANDESITE, StoneVariant.STONE, "andesite", true),
            new Entry(StoneType.ANDESITE, StoneVariant.SMOOTH, "polished_andesite", true),
            new Entry(StoneType.BASALT, StoneVariant.STONE, "basalt", false));

    private static final List<ConversionRecipe> CONVERSION_RECIPES = buildConversionRecipes();

    private static final Set<StoneType> COMMON_STONE_TAG_TYPES =
            Set.of(StoneType.GRANITE, StoneType.DIORITE, StoneType.ANDESITE);

    private static final List<String> VANILLA_COMMON_STONES =
            List.of("minecraft:stone", "minecraft:granite", "minecraft:diorite", "minecraft:andesite");

    public static List<Entry> all() {
        return ALL;
    }

    /** All 1:1 crafting and stonecutter conversion rows in deterministic registration order. */
    public static List<ConversionRecipe> conversionRecipes() {
        return CONVERSION_RECIPES;
    }

    /**
     * Vanilla item path (under {@code minecraft:}) that the Generifier produces for one stone
     * block, or {@code null} when that variant is not generified (reinforced/redstone bricks).
     */
    public static String generifierTarget(StoneType type, StoneVariant variant) {
        for (Entry entry : ALL) {
            if (entry.stoneType() == type && entry.variant() == variant) {
                return entry.vanillaItemPath();
            }
        }
        return switch (variant) {
            case STONE -> "stone";
            case COBBLE -> "cobblestone";
            case COBBLE_MOSSY -> "mossy_cobblestone";
            case BRICKS -> "stone_bricks";
            case BRICKS_CRACKED -> "cracked_stone_bricks";
            case BRICKS_MOSSY -> "mossy_stone_bricks";
            case BRICKS_CHISELED -> "chiseled_stone_bricks";
            case SMOOTH -> "smooth_stone_slab";
            case BRICKS_REINFORCED, BRICKS_REDSTONE -> null;
            default -> "stone_bricks";
        };
    }

    /** Whether a GT stone block joins common stone tags ({@code forge:stone}, {@code forge:stones}, {@code c:stones}). */
    public static boolean joinsCommonStoneTags(StoneType type, StoneVariant variant) {
        return variant == StoneVariant.STONE && COMMON_STONE_TAG_TYPES.contains(type);
    }

    /** Vanilla plain stone blocks published alongside GT granite/diorite/andesite in common stone tags. */
    public static List<String> vanillaCommonStones() {
        return VANILLA_COMMON_STONES;
    }

    private static List<ConversionRecipe> buildConversionRecipes() {
        List<ConversionRecipe> rows = new ArrayList<>();
        for (Entry entry : ALL) {
            String gt = entry.gtBlockPath();
            String vanilla = entry.vanillaItemPath();
            String forwardBase = "vanilla_conversion/" + gt + "_to_" + vanilla;
            rows.add(new ConversionRecipe(forwardBase, "gt6ce", gt, "minecraft", vanilla, RecipeKind.SHAPELESS));
            rows.add(new ConversionRecipe(
                    forwardBase + "_stonecutting", "gt6ce", gt, "minecraft", vanilla, RecipeKind.STONECUTTING));
            if (entry.bidirectional()) {
                String reverseBase = "vanilla_conversion/" + vanilla + "_to_" + gt;
                rows.add(new ConversionRecipe(reverseBase, "minecraft", vanilla, "gt6ce", gt, RecipeKind.SHAPELESS));
                rows.add(new ConversionRecipe(
                        reverseBase + "_stonecutting", "minecraft", vanilla, "gt6ce", gt, RecipeKind.STONECUTTING));
            }
        }
        return List.copyOf(rows);
    }
}
