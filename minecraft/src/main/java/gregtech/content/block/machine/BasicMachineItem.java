package gregtech.content.block.machine;

import gregtech.content.item.TooltipItem;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Item for the original basic machines; adds the shared machine tooltip. */
public final class BasicMachineItem extends BlockItem implements TooltipItem {
    public BasicMachineItem(BasicMachineBlock block, Properties props) {
        super(block, props);
    }

    @Override
    public void appendTooltip(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        gregtech.client.MachineTooltips.appendBasicMachine(((BasicMachineBlock) getBlock()).basicSpec(), lines);
    }
}
