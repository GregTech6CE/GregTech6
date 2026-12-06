package gregtech.content.block;

import java.util.function.IntUnaryOperator;
import org.jetbrains.annotations.Nullable;

/** Pure drop-kind, count, and experience rules for {@link OreBlock}. */
public final class OreDropPolicy {
    public enum DropKind {
        NONE,
        SMALL_ORE,
        SELF_BLOCK,
        RAW_ORE
    }

    private OreDropPolicy() {}

    /**
     * Resolves what an {@link OreBlock} drops when broken.
     *
     * <p>Invariant: {@code small} is checked before {@link OreHostStone#isSediment()} so small ores
     * hosted in loose sediments keep {@link SmallOreDrops} behavior instead of dropping themselves.</p>
     */
    public static DropKind dropKind(boolean small, @Nullable OreHostStone host, boolean silkTouch) {
        OreHostStone stone = host == null ? OreHostStone.STONE : host;
        if (stone.isBedrock()) return DropKind.NONE;
        if (small) return DropKind.SMALL_ORE;
        if (stone.isSediment() || silkTouch) return DropKind.SELF_BLOCK;
        return DropKind.RAW_ORE;
    }

    /** Raw ore count for a rock-hosted normal ore broken without Silk Touch. */
    public static int rawOreCount(int fortune, IntUnaryOperator nextInt) {
        return 1 + nextInt.applyAsInt(Math.max(0, fortune) + 1);
    }

    /** Experience dropped when breaking an {@link OreBlock}; sediment hosts always drop 0 XP. */
    public static int expDrop(boolean small, @Nullable OreHostStone host, boolean silkTouch, IntUnaryOperator nextInt) {
        OreHostStone stone = host == null ? OreHostStone.STONE : host;
        if (silkTouch || stone.isBedrock()) return 0;
        if (small) return 1 + nextInt.applyAsInt(3);
        if (stone.isSediment()) return 0;
        return stone == OreHostStone.END_STONE ? 2 + nextInt.applyAsInt(4) : nextInt.applyAsInt(2);
    }
}
