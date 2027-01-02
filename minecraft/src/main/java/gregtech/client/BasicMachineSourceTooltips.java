/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * Original BasicMachine.addToolTips/addToolTipsSided and LH.addEnergyToolTips. */
package gregtech.client;

import gregtech.content.machine.OriginalBasicMachineRules;
import gregtech.engine.machine.BasicMachineSpec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class BasicMachineSourceTooltips {
    private BasicMachineSourceTooltips() {}

    public static void append(BasicMachineSpec spec, List<Component> lines) {
        appendDefaults(spec, lines, spec.cheapOverclocking(), spec.processingEfficiency(), false, "TU");
    }

    public static void appendDefaults(
            BasicMachineSpec spec,
            List<Component> lines,
            boolean cheap,
            int efficiency,
            boolean multiblock,
            String chargedEnergy) {
        if (CommonBlockTooltips.containsKey(lines, "gt.lang.recipes")) return;
        var map = spec.recipeMap();
        var fc = spec.faceConfig();
        addLabel(lines, "gt.lang.recipes", ChatFormatting.AQUA)
                .append(Component.translatable(map.internalName).withStyle(ChatFormatting.WHITE))
                .append(TooltipHelper.parallel(spec.parallelLimit()).withStyle(ChatFormatting.WHITE));
        if (cheap) add(lines, "gt.lang.cheap.overclocking", ChatFormatting.YELLOW);
        if (efficiency != 10000)
            addLabel(lines, "gt.lang.efficiency", ChatFormatting.YELLOW)
                    .append(Component.literal(MachineTooltips.formatEfficiencyPercent(efficiency) + "%")
                            .withStyle(ChatFormatting.WHITE));
        String energy = spec.energyType().equals("TU") ? chargedEnergy : spec.energyType();
        if (!energy.equals("TU")) {
            var unit = Component.translatable(OriginalBasicMachineRules.unitKey(energy))
                    .withStyle(energyColor(energy));
            var line = addLabel(lines, "gt.lang.energy.input", ChatFormatting.GREEN);
            if (spec.energyIn() != spec.energyInMin() || spec.energyIn() != spec.energyInMax()) {
                var detail = TooltipHelper.range(spec.energyInMin(), spec.energyInMax());
                if ((fc.energyInputs() & 63) != 63)
                    for (int side : OriginalBasicMachineRules.FACE_ORDER)
                        if ((fc.energyInputs() & (1 << side)) != 0)
                            detail.append(", ").append(Component.translatable(OriginalBasicMachineRules.faceKey(side)));
                line.append(Component.translatable(
                                "tooltip.gt6ce.ui.value_unit_per_tick_detail", spec.energyIn(), unit, detail)
                        .withStyle(ChatFormatting.WHITE));
            } else {
                line.append(Component.translatable("tooltip.gt6ce.ui.value_unit_per_tick", spec.energyIn(), unit)
                        .withStyle(ChatFormatting.WHITE));
            }
        }
        if (!multiblock) {
            io(
                    lines,
                    "gt.lang.item.input",
                    map.itemInputSlots,
                    fc.itemInputs(),
                    fc.itemAutoInput(),
                    ChatFormatting.GREEN);
            io(
                    lines,
                    "gt.lang.item.output",
                    map.itemOutputSlots,
                    fc.itemOutputs(),
                    fc.itemAutoOutput(),
                    ChatFormatting.RED);
            io(
                    lines,
                    "gt.lang.fluid.input",
                    map.fluidInputTanks,
                    fc.fluidInputs(),
                    fc.fluidAutoInput(),
                    ChatFormatting.GREEN);
            io(
                    lines,
                    "gt.lang.fluid.output",
                    map.fluidOutputTanks,
                    fc.fluidOutputs(),
                    fc.fluidAutoOutput(),
                    ChatFormatting.RED);
        }
        if (OriginalBasicMachineRules.requiresIgnition(spec.machineName(), spec.tier()))
            add(lines, "gt.lang.requirement.ignite.fire", ChatFormatting.GOLD);
        add(lines, "gt.lang.use.screwdriver.to.toggle", ChatFormatting.DARK_GRAY);
        if (validAuto(fc.itemAutoInput()) || validAuto(fc.fluidAutoInput()))
            add(lines, "gt.lang.use.monkey.wrench.to.toggle.auto.inputs", ChatFormatting.DARK_GRAY);
        if (validAuto(fc.itemAutoOutput()) || validAuto(fc.fluidAutoOutput()))
            add(lines, "gt.lang.use.monkey.wrench.to.toggle.auto.outputs", ChatFormatting.DARK_GRAY);
        add(lines, "gt.lang.use.soft.hammer.to.reset", ChatFormatting.DARK_GRAY);
        if (multiblock) add(lines, "gt.lang.use.builder.wand.to.ease.building", ChatFormatting.DARK_GRAY);
        add(lines, "gt.lang.use.magnifyingglass.to.detail", ChatFormatting.DARK_GRAY);
        StorageBlockTooltips.facing(lines);
        // CommonBlockTooltips and MaterialTooltipHandler own harvest/blast and exact composition once.
    }

    private static boolean validAuto(int side) {
        return side >= 0 && side < 6;
    }

    private static ChatFormatting energyColor(String unit) {
        return EnergyText.color(unit);
    }

    private static void io(List<Component> lines, String key, int slots, int mask, int auto, ChatFormatting color) {
        var row = OriginalBasicMachineRules.io(slots, mask, auto);
        if (row == null) return;
        var line = addLabel(lines, key, color);
        if (row.any()) {
            if (row.faces().isEmpty()) {
                line.append(Component.translatable("gt.lang.face.any").withStyle(ChatFormatting.WHITE));
            } else {
                line.append(Component.translatable(OriginalBasicMachineRules.faceKey(
                                        row.faces().get(0).side()))
                                .withStyle(ChatFormatting.WHITE))
                        .append(Component.translatable("tooltip.gt6ce.ui.auto_any")
                                .withStyle(ChatFormatting.WHITE));
            }
        } else
            for (int i = 0; i < row.faces().size(); i++) {
                if (i > 0) line.append(Component.literal(", ").withStyle(ChatFormatting.WHITE));
                var face = row.faces().get(i);
                line.append(Component.translatable(OriginalBasicMachineRules.faceKey(face.side()))
                        .withStyle(ChatFormatting.WHITE));
                if (face.automatic())
                    line.append(Component.translatable("tooltip.gt6ce.ui.auto").withStyle(ChatFormatting.WHITE));
            }
    }

    private static MutableComponent addLabel(List<Component> lines, String key, ChatFormatting color) {
        var line = TooltipHelper.label(key, color);
        lines.add(line);
        return line;
    }

    private static MutableComponent add(List<Component> lines, String key, ChatFormatting color) {
        var line = Component.translatable(key).withStyle(color);
        lines.add(line);
        return line;
    }
}
