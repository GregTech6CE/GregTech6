package gregtech.content.block.machine;

import gregtech.bridge.block.TooltipBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.engine.machine.BasicMachineSpec;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;

/** Distillation Tower controller block — basic machine wiring + structure gate. */
public class MultiblockControllerBlock extends BasicMachineBlock implements TooltipBlock {

    public MultiblockControllerBlock(
            MachineDefinition<BasicMachineSpec, ? extends BasicMachineBlockEntity> definition, Properties properties) {
        super(definition, properties);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        gregtech.client.OriginalControllerTooltips.structure(
                gregtech.content.multiblock.OriginalControllerTooltipData.Family.DISTILLATION_TOWER, tooltip);
        gregtech.client.OriginalControllerTooltips.basic(basicSpec(), tooltip);
    }
}
