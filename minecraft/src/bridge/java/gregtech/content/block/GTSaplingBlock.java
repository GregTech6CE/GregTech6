package gregtech.content.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Thin {@link SaplingBlock} adapter absorbing 1.20.1 {@code AbstractTreeGrower} vs 1.21.1
 * {@code TreeGrower} and {@code codec()} differences without holding gameplay state.
 */
public abstract class GTSaplingBlock extends SaplingBlock {

//? if >=1.21.1 {
    /*protected GTSaplingBlock(String growerId, Properties properties) {
        super(
                new net.minecraft.world.level.block.grower.TreeGrower(
                        growerId,
                        java.util.Optional.empty(),
                        java.util.Optional.empty(),
                        java.util.Optional.empty()),
                properties);
    }

    @Override
    public com.mojang.serialization.MapCodec<? extends SaplingBlock> codec() {
        return com.mojang.serialization.MapCodec.unit(this);
    }
*///?} else {
    private static final net.minecraft.world.level.block.grower.AbstractTreeGrower NOOP_GROWER =
            new net.minecraft.world.level.block.grower.AbstractTreeGrower() {
                @Override
                protected net.minecraft.resources.ResourceKey<
                                net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>>
                        getConfiguredFeature(RandomSource random, boolean hasFlowers) {
                    return null;
                }
            };

    protected GTSaplingBlock(String growerId, Properties properties) {
        super(NOOP_GROWER, properties);
    }
//?}

    @Override
    public final void advanceTree(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
        if (state.getValue(STAGE) == 0) {
            level.setBlock(pos, state.cycle(STAGE), 4);
        } else {
            growTree(level, pos, state, random);
        }
    }

    protected abstract void growTree(ServerLevel level, BlockPos pos, BlockState state, RandomSource random);
}
