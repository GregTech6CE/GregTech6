package gregtech.content.block;

import gregtech.bridge.block.PlantSustain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The six coloured GT6 BlockGrass variants. They keep their colour and do not spread. */
public final class GTGrassBlock extends IconSetBlock {
    public GTGrassBlock(Properties properties, String iconName) {
        super(properties, iconName);
    }

    @Override
    protected PlantSustain.Result onCanSustainPlant(
            BlockState state, BlockGetter level, BlockPos pos, Direction side, PlantSustain.Query plant) {
        if (side != Direction.UP) return PlantSustain.Result.DENY;
        if (plant.plantState().is(Blocks.SUGAR_CANE) || plant.isLegacyType(PlantSustain.LegacyType.BEACH)) {
            for (Direction horizontal : Direction.Plane.HORIZONTAL) {
                if (level.getFluidState(pos.relative(horizontal)).is(FluidTags.WATER)) {
                    return PlantSustain.Result.ALLOW;
                }
            }
            return PlantSustain.Result.DENY;
        }
        if (plant.hasLegacyType()) {
            return (plant.plantBlock() instanceof gregtech.content.block.plant.BushBlock
                            || plant.isLegacyType(PlantSustain.LegacyType.PLAINS))
                    ? PlantSustain.Result.ALLOW
                    : PlantSustain.Result.DENY;
        }
        return gregtech.content.block.plant.GTPlantSign.isPlant(plant.plantBlock())
                ? PlantSustain.Result.ALLOW
                : PlantSustain.Result.DEFAULT;
    }
}
