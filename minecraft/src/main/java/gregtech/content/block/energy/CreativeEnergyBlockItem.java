package gregtech.content.block.energy;

import gregtech.bridge.item.GTBlockItem;
import gregtech.bridge.item.TooltipItem;
import gregtech.engine.energy.CreativeEnergyData;
import gregtech.engine.energy.CreativeEnergyMath;
import gregtech.engine.energy.CreativeEnergySpec;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** BlockItem for Creative Infinite Energy Producers, displaying saved rate/packet configuration. */
public final class CreativeEnergyBlockItem extends GTBlockItem implements TooltipItem {
    private final CreativeEnergySpec spec;

    public CreativeEnergyBlockItem(CreativeEnergyBlock block, Properties properties) {
        super(block, properties);
        this.spec = block.spec();
    }

    public CreativeEnergySpec spec() {
        return spec;
    }

    @Override
    public void appendTooltip(
            ItemStack stack,
            @Nullable Level level,
            @Nullable HolderLookup.Provider registries,
            List<Component> tooltip,
            TooltipFlag flag) {
        CreativeEnergyData.Config cfg = CreativeEnergyData.read(stack, spec);
        if (spec.dualParam()) {
            tooltip.add(Component.translatable(
                            "tooltip.gt6ce.creative_energy.output_dual",
                            CreativeEnergyMath.formatWithCommas(cfg.rate()),
                            spec.rateUnit(),
                            cfg.packets(),
                            spec.packetUnit(),
                            CreativeEnergyMath.formatWithCommas(
                                    CreativeEnergyMath.safeTotal(cfg.rate(), cfg.packets())),
                            spec.totalUnit())
                    .withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.translatable(
                            "tooltip.gt6ce.creative_energy.output_single",
                            CreativeEnergyMath.formatWithCommas(cfg.rate()),
                            spec.rateUnit())
                    .withStyle(ChatFormatting.AQUA));
        }
        if (!cfg.enabled()) {
            tooltip.add(Component.translatable("message.gt6ce.creative_energy.disabled")
                    .withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.gt6ce.creative_energy.configure")
                .withStyle(ChatFormatting.GRAY));
    }
}
