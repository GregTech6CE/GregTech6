/* SPDX-License-Identifier: LGPL-3.0-or-later */

package gregtech.api.addon.worldgen;

import org.jspecify.annotations.Nullable;

/**
 * One natural bedrock ore deposit, appended after the built-in bedrock ores of the same dimension.
 * {@code dimension} accepts any resource location. The host's bedrock-ore feature
 * ({@code gt6ce:gt_bedrock_ores}) must be registered for that dimension; the built-in biome
 * modifiers cover the overworld and the nether.
 *
 * <p>{@code chanceDivisor} is the baseline per-chunk chance divisor ({@code 1 / chanceDivisor} at
 * 100% density). In the overworld, built-in depth balancing still adjusts the divisor when geology
 * is active; in other dimensions (including custom addon dimensions), {@code chanceDivisor} is
 * used directly before applying {@code worldgen.bedrock.ChanceOverrides} and
 * {@code worldgen.bedrock.DensityPercent}.
 *
 * <p>{@code indicatorFlower} is optional ({@code null} means raw ore pebbles only). It accepts
 * either a full {@code namespace:path} block ID (for example {@code "gt6ce:flower_orechid"} or
 * {@code "myaddon:mars_flower"}) or a bare GT6CE flower path (for example {@code "flower_orechid"},
 * which is normalized to {@code "gt6ce:flower_orechid"}). If the referenced block is not
 * registered at runtime, surface placement safely falls back to raw ore pebbles.
 */
public record BedrockOreDeclaration(
        String name,
        String dimension,
        String material,
        int chanceDivisor,
        @Nullable String indicatorFlower
) {
    public static final String OVERWORLD = OreVeinDeclaration.OVERWORLD;
    public static final String NETHER = OreVeinDeclaration.NETHER;
    public static final String END = OreVeinDeclaration.END;

    public BedrockOreDeclaration(String name, String dimension, String material, int chanceDivisor) {
        this(name, dimension, material, chanceDivisor, null);
    }

    public BedrockOreDeclaration {
        name = WorldgenNames.check(name, "Bedrock ore");
        dimension = WorldgenNames.dimension(name, dimension);
        material = WorldgenNames.material(name, material);
        if (chanceDivisor <= 0)
            throw new IllegalArgumentException("Bedrock ore '" + name + "' chanceDivisor must be positive");
        indicatorFlower = indicatorFlower == null ? null : WorldgenNames.indicatorFlower(name, indicatorFlower);
    }
}
