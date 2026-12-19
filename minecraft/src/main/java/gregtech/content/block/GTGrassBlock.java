package gregtech.content.block;

import gregtech.content.worldgen.OreHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;


//? if <1.21.1 {
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.PlantType;
//?}

import java.util.List;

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

//? if >=1.21.1 {
    /*@Override
    public net.neoforged.neoforge.common.util.TriState canSustainPlant(BlockState state,BlockGetter level,BlockPos pos,Direction side,BlockState plant){
        if (side!=Direction.UP)return net.neoforged.neoforge.common.util.TriState.FALSE;
        if (plant.is(Blocks.SUGAR_CANE)){for (Direction horizontal:Direction.Plane.HORIZONTAL)if (level.getFluidState(pos.relative(horizontal)).is(FluidTags.WATER))return net.neoforged.neoforge.common.util.TriState.TRUE;return net.neoforged.neoforge.common.util.TriState.FALSE;}
        if (gregtech.content.block.plant.GTPlantSign.isPlant(plant.getBlock()))return net.neoforged.neoforge.common.util.TriState.TRUE;
        return net.neoforged.neoforge.common.util.TriState.DEFAULT;
    }
*///?} else {
    @Override
    public boolean canSustainPlant(BlockState state, BlockGetter level, BlockPos pos,
                                   Direction side, IPlantable plant) {
        if (side != Direction.UP) return false;
        // GT6 BlockBush covered every plant; the modern plant-type list does not know GT's own bush.
        if (plant instanceof gregtech.content.block.plant.BushBlock) return true;
        PlantType type = plant.getPlantType(level, pos.above());
        if (type == PlantType.PLAINS) return true;
        if (type != PlantType.BEACH) return false;
        for (Direction horizontal : Direction.Plane.HORIZONTAL) {
            if (level.getFluidState(pos.relative(horizontal)).is(FluidTags.WATER)) return true;
        }
        return false;
    }
//?}
}
