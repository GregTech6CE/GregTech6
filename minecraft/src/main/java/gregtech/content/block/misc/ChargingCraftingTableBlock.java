package gregtech.content.block.misc;

import gregtech.api.material.GTMaterial;
import gregtech.content.registry.GTBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Same crafting/inventory behavior as the advanced table, with direct item charging. */
public final class ChargingCraftingTableBlock extends AdvancedCraftingTableBlock {

    public ChargingCraftingTableBlock(GTMaterial material, Properties properties) {
        super(material, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.CHARGING_CRAFTING_TABLE.get().create(pos, state);
    }

    @Override
    public void appendTooltip(
            net.minecraft.world.item.ItemStack stack,
            @javax.annotation.Nullable net.minecraft.world.level.BlockGetter level,
            java.util.List<net.minecraft.network.chat.Component> tooltip,
            net.minecraft.world.item.TooltipFlag flag) {
        super.appendTooltip(stack, level, tooltip, flag);
        tooltip.add(net.minecraft.network.chat.Component.translatable("gt.tooltip.charging_crafting.packets"));
    }
}
