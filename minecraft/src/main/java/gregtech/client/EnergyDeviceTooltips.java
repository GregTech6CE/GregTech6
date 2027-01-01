/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * Adapted from LH.addEnergyToolTips, TE_Behavior_Energy_Stats.addToolTips
 * and the battery box / solar / bidirectional converter tooltip chains. */
package gregtech.client;

import gregtech.api.energy.EnergyType;
import gregtech.content.data.GregTechTags;
import gregtech.content.energy.OriginalEnergyDeviceTooltipData;
import gregtech.content.machine.OriginalFunctionalTooltipData;
import gregtech.engine.energy.EnergyNodeSpec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public final class EnergyDeviceTooltips {
    private EnergyDeviceTooltips() {}

    public static void append(EnergyNodeSpec spec, boolean reversed, float resistance, List<Component> lines) {
        var source = OriginalEnergyDeviceTooltipData.profile(spec, reversed);
        if (source.input() != null) {
            lines.add(
                    energyLine(source.input(), spec.inType(), source.inputFaceKey(), false, source.alwaysShowRange()));
            if (spec.inType() == GregTechTags.Energy.RF)
                lines.add(Component.translatable("gt.lang.accepts.redstoneflux.lossless")
                        .withStyle(ChatFormatting.GOLD));
        }
        lines.add(energyLine(source.output(), spec.outType(), source.outputFaceKey(), true, source.alwaysShowRange()));
        if (spec.outType() == GregTechTags.Energy.RF)
            lines.add(Component.translatable("gt.lang.emits.redstoneflux.lossless")
                    .withStyle(ChatFormatting.GOLD));
        boolean thermal = gregtech.content.energy.OriginalThermalConverter.handles(spec);
        boolean cooler = thermal && gregtech.content.energy.OriginalThermalConverter.cooler(spec);
        if (cooler) lines.add(energyLine(source.output(), GregTechTags.Energy.HU, "gt.lang.face.back", true, true));
        for (int index = 0; index < (cooler ? 2 : 1); index++)
            if (source.efficiency() >= 0)
                lines.add(Component.translatable("gt.lang.efficiency")
                        .withStyle(ChatFormatting.YELLOW)
                        .append(Component.literal(": "
                                        + OriginalFunctionalTooltipData.efficiencyPercent(source.efficiency()) + "%")
                                .withStyle(ChatFormatting.WHITE)));
        if (source.batteryModes())
            for (String key :
                    List.of("gt.tooltip.energybattery.1", "gt.tooltip.energybattery.2", "gt.tooltip.energybattery.3"))
                lines.add(Component.translatable(key).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("gt.lang.use.x.to.toggle.facing.pre")
                .withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.translatable("gt.lang.tool.name.wrench"))
                .append(Component.translatable("gt.lang.use.x.to.toggle.facing.post")));
        if (source.monkeyWrench())
            lines.add(Component.translatable("gt.lang.use.monkey.wrench.to.toggle.direction")
                    .withStyle(ChatFormatting.DARK_GRAY));
        TooltipHelper.appendBlastResistance(resistance, lines);
        if (gregtech.content.energy.MagnetMachineDefinitions.handles(spec))
            lines.add(Component.translatable("gt.lang.reminder.extenders").withStyle(ChatFormatting.GRAY));
        if (gregtech.content.energy.OriginalSteamTurbines.handles(spec))
            lines.add(Component.translatable("gt.lang.emits.used.steam")
                    .withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(" ("))
                    .append(Component.translatable("gt.lang.face.sides"))
                    .append(Component.literal(", 80%)")));
        if (thermal) {
            if (cooler)
                lines.add(Component.translatable("gt.lang.reminder.extenders").withStyle(ChatFormatting.GRAY));
            else
                lines.add(Component.translatable("gt.lang.hazard.contact")
                        .withStyle(ChatFormatting.DARK_RED)
                        .append(Component.literal(" ("))
                        .append(Component.translatable("gt.lang.face.front"))
                        .append(Component.literal(")")));
        }
    }

    /** Original converter statistics, face names, efficiency and facing-tool hint. */
    public static void appendLaser(gregtech.content.energy.LaserSpec spec, float resistance, List<Component> lines) {
        lines.add(energyLine(
                new OriginalEnergyDeviceTooltipData.Stats(
                        spec.input() <= 16 ? 1 : spec.input() / 2, spec.input(), spec.input() * 2),
                spec.inputType(),
                spec.backInputOnly() ? "gt.lang.face.back" : "gt.lang.face.any.but.front",
                false,
                true));
        lines.add(energyLine(
                new OriginalEnergyDeviceTooltipData.Stats(spec.output() / 2, spec.output(), spec.output() * 2),
                spec.outputType(),
                "gt.lang.face.front",
                true,
                true));
        long normalizedInput =
                spec.kind() == gregtech.content.energy.LaserSpec.Kind.FLUX ? spec.input() / 4 : spec.input();
        lines.add(Component.translatable("gt.lang.efficiency")
                .withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(": "
                                + OriginalFunctionalTooltipData.efficiencyPercent(
                                        (int) (10000 * spec.output() / normalizedInput))
                                + "%")
                        .withStyle(ChatFormatting.WHITE)));
        StorageBlockTooltips.facing(lines);
        TooltipHelper.appendBlastResistance(resistance, lines);
    }

    public static Component energyLine(
            OriginalEnergyDeviceTooltipData.Stats stats,
            EnergyType type,
            String faceKey,
            boolean emitting,
            boolean alwaysShowRange) {
        var unit = Component.translatable(energyUnitKey(type)).withStyle(energyUnitColor(type));
        var line = Component.translatable(emitting ? "gt.lang.energy.output" : "gt.lang.energy.input")
                .withStyle(emitting ? ChatFormatting.RED : ChatFormatting.GREEN)
                .append(Component.literal(": ").withStyle(ChatFormatting.WHITE));
        // LH omits both the range and face on fixed packets; the converter stats always include them.
        if (alwaysShowRange || stats.minimum() != stats.recommended() || stats.maximum() != stats.recommended()) {
            line.append(Component.translatable(
                            "tooltip.gt6ce.ui.value_unit_per_tick_range_face",
                            stats.recommended(),
                            unit,
                            TooltipHelper.range(stats.minimum(), stats.maximum()),
                            Component.translatable(faceKey))
                    .withStyle(ChatFormatting.WHITE));
        } else {
            line.append(Component.translatable("tooltip.gt6ce.ui.value_unit_per_tick", stats.recommended(), unit)
                    .withStyle(ChatFormatting.WHITE));
        }
        return line;
    }

    private static String energyUnitKey(EnergyType type) {
        if (type == GregTechTags.Energy.RU) return "gt.td.short.energy.kinetic_rotation";
        if (type == GregTechTags.Energy.RF) return "gt.td.short.energy.redstone_flux";
        if (type == GregTechTags.Energy.HU) return "gt.td.short.energy.heat";
        if (type == GregTechTags.Energy.STEAM) return "gt.td.short.energy.steam";
        if (type == GregTechTags.Energy.MU) return "gt.td.short.energy.magnetic";
        if (type == GregTechTags.Energy.CU) return "gt.td.short.energy.cryo";
        if (type == GregTechTags.Energy.LU) return "gt.td.short.energy.light";
        if (type == GregTechTags.Energy.QU) return "gt.td.short.energy.quantum";
        return "gt.td.short.energy.electricity";
    }

    private static ChatFormatting energyUnitColor(EnergyType type) {
        if (type == GregTechTags.Energy.RU) return ChatFormatting.GREEN;
        if (type == GregTechTags.Energy.RF) return ChatFormatting.DARK_RED;
        if (type == GregTechTags.Energy.HU) return ChatFormatting.RED;
        if (type == GregTechTags.Energy.STEAM) return ChatFormatting.GRAY;
        if (type == GregTechTags.Energy.MU) return ChatFormatting.DARK_GRAY;
        if (type == GregTechTags.Energy.CU) return ChatFormatting.AQUA;
        if (type == GregTechTags.Energy.LU) return ChatFormatting.YELLOW;
        if (type == GregTechTags.Energy.QU) return ChatFormatting.LIGHT_PURPLE;
        return ChatFormatting.BLUE;
    }
}
