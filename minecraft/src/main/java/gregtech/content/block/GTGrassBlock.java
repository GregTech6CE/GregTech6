package gregtech.content.block;

import gregtech.bridge.block.PlantSustain;
import gregtech.content.worldgen.OreHarvest;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

/** The six coloured GT6 BlockGrass variants. They keep their colour and do not spread. */
public final class GTGrassBlock extends IconSetBlock {
    public GTGrassBlock(Properties properties, String iconName) {
        super(properties, iconName);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        if (OreHarvest.from(builder).silkTouch()) return List.of(new ItemStack(this));
        return List.of(new ItemStack(Blocks.DIRT));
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
