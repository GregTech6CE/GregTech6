package gregtech.content.worldgen;

import gregtech.content.block.wood.WoodSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;

/**
 * Sapling and worldgen tree grower delegating canopy generation to {@link GTTreeShapes}.
 */
public final class GTTreeGrower {
    private final WoodSpecies species;

    public GTTreeGrower(WoodSpecies species) {
        this.species = species;
    }

    public WoodSpecies species() {
        return species;
    }

    /** Growth entry point shared by saplings and worldgen. */
    public boolean grow(LevelAccessor level, BlockPos pos, RandomSource random) {
        return GTTreeShapes.grow(level, pos, species, random);
    }
}
