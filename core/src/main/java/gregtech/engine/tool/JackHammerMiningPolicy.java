package gregtech.engine.tool;

import gregtech.content.block.stone.StoneVariant;

/**
 * Pure GT6 JackHammer mining and ore-protection rules shared independently of Minecraft block types.
 *
 * <p>Mirrors {@code GT_Tool_JackHammer_HV} (Normal mode) and {@code GT_Tool_JackHammer_HV_No_Ores}
 * (No Ores mode): Normal mode mines pickaxe-class blocks, rocks, glass, ice, and rock-hosted ores;
 * No Ores mode mines only natural/cobbled rock, infested rock, and massive layer ores
 * ({@code BlockRockOres}) while refusing to mine or break regular, small, crystal, or tagged ores.</p>
 */
public final class JackHammerMiningPolicy {
    public enum BlockKind {
        /** Massive strata layer ores ({@code BlockRockOres} — allowed in both modes). */
        ROCK_ORE_LAYER,
        /** Rock-hosted regular or small ore block ({@code OreBlock}). */
        REGULAR_ORE,
        /** Loose sediment-hosted or non-pickaxe ore block (never mined by JackHammer; protected in No Ores mode). */
        SEDIMENT_ORE,
        /** Nether dense crystal ore ({@code CrystalOreBlock}). */
        CRYSTAL_ORE,
        /** Vanilla or modded pickaxe-mineable ore block ({@code #forge:ores} / {@code #c:ores} / ancient debris). */
        TAGGED_ORE,
        /** Natural/cobbled GT stone variant ({@code StoneVariant.meta() < 3}). */
        GT_STONE_NATURAL,
        /** Processed GT stone variant such as bricks or tiles ({@code StoneVariant.meta() >= 3}). */
        GT_STONE_PROCESSED,
        /** Natural vanilla/modded rock, terracotta, sandstone, or obsidian. */
        NATURAL_ROCK,
        /** Infested rock ({@code BlockSilverfish}). */
        INFESTED_ROCK,
        /** Glass, ice, or packed ice. */
        GLASS_OR_ICE,
        /** Other pickaxe-mineable blocks (masonry, metal blocks, etc.). */
        PICKAXE_OTHER,
        /** Unbreakable or non-pickaxe blocks (dirt, sand, wood, bedrock). */
        OTHER
    }

    private JackHammerMiningPolicy() {}

    /** GT6 {@code BlockStones} check in {@code GT_Tool_JackHammer_HV_No_Ores}: stone/cobble/mossy cobble only. */
    public static boolean isNaturalGtStone(StoneVariant variant) {
        return variant != null && variant.meta() < 3;
    }

    public static boolean canMine(boolean noOresMode, BlockKind kind) {
        if (kind == null) return false;
        if (noOresMode) {
            return switch (kind) {
                case ROCK_ORE_LAYER, GT_STONE_NATURAL, NATURAL_ROCK, INFESTED_ROCK -> true;
                default -> false;
            };
        }
        return switch (kind) {
            case ROCK_ORE_LAYER,
                    REGULAR_ORE,
                    CRYSTAL_ORE,
                    TAGGED_ORE,
                    GT_STONE_NATURAL,
                    GT_STONE_PROCESSED,
                    NATURAL_ROCK,
                    INFESTED_ROCK,
                    GLASS_OR_ICE,
                    PICKAXE_OTHER -> true;
            case SEDIMENT_ORE, OTHER -> false;
        };
    }

    /** Ores explicitly protected from breaking while the JackHammer is in No Ores mode. */
    public static boolean isProtectedOre(BlockKind kind) {
        return kind == BlockKind.REGULAR_ORE
                || kind == BlockKind.SEDIMENT_ORE
                || kind == BlockKind.CRYSTAL_ORE
                || kind == BlockKind.TAGGED_ORE;
    }
}
