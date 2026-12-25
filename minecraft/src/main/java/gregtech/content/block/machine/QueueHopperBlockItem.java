package gregtech.content.block.machine;

import gregtech.client.HopperTooltips;
import gregtech.content.item.TooltipItem;
import gregtech.engine.machine.HopperSpec;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Block item for GT6 queuehoppers with detailed material/block tooltips. */
public class QueueHopperBlockItem extends BlockItem implements TooltipItem {
    private final HopperSpec spec;

    public QueueHopperBlockItem(QueueHopperBlock block, Properties properties, HopperSpec spec) {
        super(block, properties);
        this.spec = spec;
    }

    public HopperSpec spec() {
        return spec;
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        HopperTooltips.appendQueueHopper(spec, stack, tooltip);
    }
}
