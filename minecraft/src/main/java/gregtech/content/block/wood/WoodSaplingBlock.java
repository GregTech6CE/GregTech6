package gregtech.content.block.wood;

import gregtech.content.block.GTSaplingBlock;
import gregtech.content.worldgen.GTTreeGrower;
import gregtech.content.worldgen.TreeSpeciesRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 tree sapling with two-stage growth and shared canopy generation. */
public class WoodSaplingBlock extends GTSaplingBlock {
    private final WoodSpecies species;
    private final GTTreeGrower grower;

    public WoodSaplingBlock(WoodSpecies species, GTTreeGrower grower, BlockBehaviour.Properties properties) {
        super("gregtech_" + species.id(), properties);
        this.species = species;
        this.grower = grower;
    }

    public WoodSpecies species() {
        return species;
    }

    @Override
    protected void growTree(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
        grower.grow(level, pos, random);
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return super.mayPlaceOn(state, level, pos)
                || (TreeSpeciesRules.allowsSand(species) && state.is(BlockTags.SAND));
    }
}
