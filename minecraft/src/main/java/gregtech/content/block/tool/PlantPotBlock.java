package gregtech.content.block.tool;

import gregtech.content.block.TooltipBlock;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

/**
 * Universal plant pot with top-only plant support, independent of the plant's normal soil type.
 * {@link ShapedToolBlock} also uses the original two render bounds for this port's collision and
 * outline; the original plant pot instead inherits a full-cube collision and selection box.
 */
public final class PlantPotBlock extends ShapedToolBlock implements TooltipBlock {

    public PlantPotBlock(Properties properties) {
        super("plant_pot", properties);
    }

    @Override
    protected gregtech.content.block.PlantSustain.Result onCanSustainPlant(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            Direction facing,
            gregtech.content.block.PlantSustain.Query plant) {
        return facing == Direction.UP
                ? gregtech.content.block.PlantSustain.Result.ALLOW
                : gregtech.content.block.PlantSustain.Result.DENY;
    }

    /** GT6's pot has no inventory: breaking it returns the pot itself. */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return List.of(new ItemStack(this));
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("gt.multitileentity.plantpot.tooltip.1")
                .withStyle(net.minecraft.ChatFormatting.AQUA));
    }
}
