/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * LargeTurbineSteam/Gas/LargeDynamo.addToolTips and original converter parent. */
package gregtech.client;

import gregtech.compat.guideme.GuideMeBridge;
import gregtech.content.multiblock.OriginalGeneratorTooltipData.Converter;
import gregtech.content.multiblock.OriginalGeneratorTooltipData.Kind;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public final class GeneratorSourceTooltips {
    private GeneratorSourceTooltips() {}

    public static void append(Converter data, List<Component> lines) {
        if (CommonBlockTooltips.containsKey(lines, "gt.lang.energy.output")) return;
        if (!GuideMeBridge.isLoaded()) {
            lines.add(Component.translatable("gt.lang.structure")
                    .withStyle(ChatFormatting.AQUA)
                    .append(":"));
            var keys = data.structureKeys();
            for (int i = 0; i < keys.size(); i++) {
                var line = Component.translatable(keys.get(i))
                        .withStyle(data.kind() == Kind.GAS && i == 3 ? ChatFormatting.GOLD : ChatFormatting.WHITE);
                if (i == 0 && data.kind() != Kind.DYNAMO)
                    line.append(Component.translatable("gt.multitileentity." + data.wallId()));
                lines.add(line);
            }
        }
        var ratings = data.ratings();
        if (data.showsInput())
            energy(
                    lines,
                    "gt.lang.energy.input",
                    ratings.input(),
                    ratings.inputMinimum(),
                    ratings.inputMaximum(),
                    data.inputUnitKey(),
                    ChatFormatting.GREEN,
                    data.kind() == Kind.STEAM ? ChatFormatting.GRAY : ChatFormatting.GREEN);
        energy(
                lines,
                "gt.lang.energy.output",
                ratings.output(),
                ratings.outputMinimum(),
                ratings.outputMaximum(),
                data.outputUnitKey(),
                ChatFormatting.RED,
                data.kind() == Kind.DYNAMO ? ChatFormatting.YELLOW : ChatFormatting.GREEN);
        if (data.kind() == Kind.STEAM)
            lines.add(Component.translatable("gt.lang.emits.used.steam")
                    .withStyle(ChatFormatting.GOLD)
                    .append(" (")
                    .append(Component.translatable("gt.lang.face.sides"))
                    .append(", 95%)"));
        lines.add(Component.translatable("gt.lang.efficiency")
                .withStyle(ChatFormatting.YELLOW)
                .append(": ")
                .append(Component.literal(MachineTooltips.formatEfficiencyPercent(ratings.efficiency()) + "%")
                        .withStyle(ChatFormatting.WHITE)));
        lines.add(Component.translatable("gt.lang.use.builder.wand.to.ease.building")
                .withStyle(ChatFormatting.DARK_GRAY));
        lines.add(
                Component.translatable("gt.lang.use.magnifyingglass.to.detail").withStyle(ChatFormatting.DARK_GRAY));
        StorageBlockTooltips.facing(lines);
        // CommonBlockTooltips / material event append source harvest, blast and exact quantities once.
    }

    private static void energy(
            List<Component> lines,
            String key,
            long rec,
            long min,
            long max,
            String unit,
            ChatFormatting labelColor,
            ChatFormatting unitColor) {
        lines.add(gregtech.engine.fluid.FluidUnits.text(key)
                .withStyle(labelColor)
                .append(": ")
                .append(Component.literal(rec + " ").withStyle(ChatFormatting.WHITE))
                .append(Component.translatable(unit).withStyle(unitColor))
                .append(Component.literal("/t (")
                        .append(TooltipHelper.range(min, max))
                        .append(")")
                        .withStyle(ChatFormatting.WHITE)));
    }
}
