/* Copyright (c) 2025 GregTech-6 Team; Gregorius Techneticies; LGPL-3.0-or-later.
 * Adapted from the twelve original processing controllers and MultiTileEntityBasicMachine.addToolTips. */
package gregtech.client;

import gregtech.compat.guideme.GuideMeBridge;
import gregtech.content.multiblock.OriginalLargeRecipeMachineData;
import gregtech.engine.machine.BasicMachineSpec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class LargeRecipeMachineTooltips {
    private LargeRecipeMachineTooltips() {}

    public static void append(BasicMachineSpec spec, List<Component> lines) {
        if (!GuideMeBridge.isLoaded() || !OriginalLargeRecipeMachineData.handles(spec.machineName())) {
            lines.add(TooltipHelper.sectionHeader("gt.lang.structure", ChatFormatting.AQUA));
            for (var key : spec.structureKeys()) add(lines, key, ChatFormatting.WHITE);
        }
        var recipeName = OriginalLargeRecipeMachineData.handles(spec.machineName())
                ? Component.translatable(OriginalLargeRecipeMachineData.recipeKey(spec.machineName()))
                : Component.translatableWithFallback(spec.recipeMap().internalName, spec.recipeMap().displayName);
        addLabel(lines, "gt.lang.recipes", ChatFormatting.AQUA)
                .append(recipeName.withStyle(ChatFormatting.WHITE))
                .append(TooltipHelper.parallel(spec.parallelLimit()).withStyle(ChatFormatting.WHITE));
        boolean timed = spec.energyType().equals("TU");
        boolean cheap = spec.cheapOverclocking();
        if (cheap) add(lines, "gt.lang.cheap.overclocking", ChatFormatting.YELLOW);
        if (spec.minimumLightAbove() > 0)
            lines.add(Component.translatable("gt.lang.requirement.light.above", spec.minimumLightAbove())
                    .withStyle(ChatFormatting.GOLD));
        int efficiency = spec.processingEfficiency();
        if (efficiency != 10000)
            addLabel(lines, "gt.lang.efficiency", ChatFormatting.YELLOW)
                    .append(Component.literal(efficiency / 100 + "."
                                    + String.format(java.util.Locale.ROOT, "%02d", efficiency % 100) + "%")
                            .withStyle(ChatFormatting.WHITE));
        if (!timed) {
            String unit = switch (spec.energyType()) {
                case "RU" -> "gt.td.short.energy.kinetic_rotation";
                case "HU" -> "gt.td.short.energy.heat";
                default -> "gt.td.short.energy.electricity";
            };
            var color = switch (spec.energyType()) {
                case "RU" -> ChatFormatting.GREEN;
                case "HU" -> ChatFormatting.RED;
                default -> ChatFormatting.BLUE;
            };
            addLabel(lines, "gt.lang.energy.input", ChatFormatting.GREEN)
                    .append(Component.translatable(
                                    "tooltip.gt6ce.ui.value_unit_per_tick_detail",
                                    spec.energyIn(),
                                    Component.translatable(unit).withStyle(color),
                                    TooltipHelper.range(spec.energyInMin(), spec.energyInMax()))
                            .withStyle(ChatFormatting.WHITE));
        }
        add(lines, "gt.lang.use.screwdriver.to.toggle", ChatFormatting.DARK_GRAY);
        add(lines, "gt.lang.use.monkey.wrench.to.toggle.auto.outputs", ChatFormatting.DARK_GRAY);
        add(lines, "gt.lang.use.soft.hammer.to.reset", ChatFormatting.DARK_GRAY);
        add(lines, "gt.lang.use.builder.wand.to.ease.building", ChatFormatting.DARK_GRAY);
        add(lines, "gt.lang.use.magnifyingglass.to.detail", ChatFormatting.DARK_GRAY);
        StorageBlockTooltips.facing(lines);
    }

    private static MutableComponent addLabel(List<Component> lines, String key, ChatFormatting color) {
        var line = TooltipHelper.label(key, color);
        lines.add(line);
        return line;
    }

    private static MutableComponent add(List<Component> lines, String key, ChatFormatting color) {
        var line = gregtech.engine.fluid.FluidUnits.text(key).withStyle(color);
        lines.add(line);
        return line;
    }
}
