package gregtech.content.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Thin {@link FallingBlock} adapter that centralizes the 1.21.1 {@code MapCodec} stub as well as
 * 1.20.1 / 1.21.1 tooltip and plant-support signatures without holding gameplay fields or state.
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
*///?}

//? if >=1.21.1 {
    /*@Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
            List<Component> tooltip, TooltipFlag flag) {
        appendTooltip(stack, context.level(), context.registries(), tooltip, flag);
    }
*///?} else {
    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level,
            List<Component> tooltip, TooltipFlag flag) {
        appendTooltip(stack, level, null, tooltip, flag);
    }
//?}

    /** Appends block tooltip lines when registry lookup access may also be required on 1.21.1. */
    protected void appendTooltip(ItemStack stack, @Nullable BlockGetter level,
            @Nullable HolderLookup.Provider registries, List<Component> tooltip, TooltipFlag flag) {
        appendTooltip(stack, level, tooltip, flag);
    }

    /** Appends block tooltip lines across 1.20.1 / 1.21.1. */
    protected void appendTooltip(ItemStack stack, @Nullable BlockGetter level,
            List<Component> tooltip, TooltipFlag flag) {
    }

//? if >=1.21.1 {
    /*@Override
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
