package gregtech.content.block;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Thin {@link FallingBlock} adapter that centralizes the 1.21.1 {@code MapCodec} stub and
 * plant-support signature differences without holding gameplay fields or state.
 */
public abstract class GTFallingBlock extends FallingBlock {

    protected GTFallingBlock(Properties properties) {
        super(properties);
    }

//? if >=1.21.1 {
    /*@Override
    protected com.mojang.serialization.MapCodec<? extends FallingBlock> codec() {
        return com.mojang.serialization.MapCodec.unit(this);
    }

    @Override
    public net.neoforged.neoforge.common.util.TriState canSustainPlant(
            BlockState state, BlockGetter level, BlockPos pos, Direction facing, BlockState plant) {
        PlantSustain.Result result = onCanSustainPlant(state, level, pos, facing, PlantSustain.query(plant));
        return result == null ? super.canSustainPlant(state, level, pos, facing, plant)
                : PlantSustain.toTriState(result);
    }
*///?} else {
    @Override
    public boolean canSustainPlant(
            BlockState state, BlockGetter level, BlockPos pos, Direction facing,
            net.minecraftforge.common.IPlantable plant) {
        PlantSustain.Result result = onCanSustainPlant(
                state, level, pos, facing, PlantSustain.query(level, pos, facing, plant));
        if (result == null) {
            return super.canSustainPlant(state, level, pos, facing, plant);
        }
        return result == PlantSustain.Result.ALLOW
                || (result == PlantSustain.Result.DEFAULT
                        && super.canSustainPlant(state, level, pos, facing, plant));
    }
//?}

    /** Returning non-null overrides plant sustain checks across 1.20.1 / 1.21.1. */
    @Nullable
    protected PlantSustain.Result onCanSustainPlant(
            BlockState state, BlockGetter level, BlockPos pos, Direction facing, PlantSustain.Query plant) {
        return null;
    }
}
