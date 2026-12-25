package gregtech.compat.guideme;

import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.PortChannel;
import gregtech.api.multiblock.PortRule;
import gregtech.api.multiblock.StructurePorts;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.content.multiblock.MultiblockSceneFilter;
import gregtech.content.multiblock.MultiblockSceneFilter.OptionalGroup;
import gregtech.content.multiblock.SpecialStructures;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import gregtech.engine.multiblock.tracking.Aggregate;
import gregtech.engine.multiblock.tracking.StructureDisplayNames;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/** Formats hover tooltips, repeat-section notes, optional slot groups, and aggregate constraints for {@link LytMultiblockScene}. */
final class MultiblockSceneTooltip {
    private MultiblockSceneTooltip() {}

    static List<Component> buildCellTooltip(
            Block block,
            BlockPos offset,
            boolean controller,
            @Nullable LargeMachineLayouts.Cell spec,
            @Nullable LytMultiblockScene.RepeatNote repeatNote,
            List<Aggregate> aggregates) {
        return buildCellTooltip(
                block.getName(), offset, controller, spec, repeatNote, aggregates, StructureDisplayNames::blockName);
    }

    static List<Component> buildCellTooltip(
            @Nullable Component fallbackBlockName,
            BlockPos offset,
            boolean controller,
            @Nullable LargeMachineLayouts.Cell spec,
            @Nullable LytMultiblockScene.RepeatNote repeatNote,
            List<Aggregate> aggregates,
            Function<ResourceLocation, Component> blockNames) {
        List<Component> lines = new ArrayList<>();
        Component primaryName = (!controller && spec != null && (spec.plain() != null || fallbackBlockName == null))
                ? StructureDisplayNames.formatChoice(spec.part(), spec.plain(), blockNames)
                : fallbackBlockName != null ? fallbackBlockName : Component.empty();
        MutableComponent header = primaryName.copy().withStyle(ChatFormatting.WHITE);
        if (controller) {
            header.append(" ")
                    .append(Component.translatable("guideme.gt6ce.scene.tooltip.controller")
                            .withStyle(ChatFormatting.GOLD));
        }
        lines.add(header);

        if (!controller && spec != null && !spec.alternatives().isEmpty()) {
            MutableComponent alts = Component.empty();
            for (int i = 0; i < spec.alternatives().size(); i++) {
                if (i > 0) alts.append(" / ");
                var choice = spec.alternatives().get(i);
                alts.append(StructureDisplayNames.formatChoice(choice.part(), choice.plain(), blockNames));
            }
            lines.add(Component.translatable("guideme.gt6ce.scene.tooltip.alternatives", alts)
                    .withStyle(ChatFormatting.GRAY));
        }

        lines.add(Component.translatable(
                        "guideme.gt6ce.scene.tooltip.offset", offset.getX(), offset.getY(), offset.getZ())
                .withStyle(ChatFormatting.GRAY));

        if (!controller && spec != null) {
            Role role = spec.role();
            Component roleName = StructureDisplayNames.formatRole(role);
            ChatFormatting roleColor =
                    (role == Role.CASING || role == Role.AIR) ? ChatFormatting.GRAY : ChatFormatting.AQUA;
            lines.add(Component.translatable("guideme.gt6ce.scene.tooltip.role", roleName)
                    .withStyle(roleColor));

            StructurePorts ports = spec.ports();
            if (ports != null && !ports.rules().isEmpty()) {
                for (Map.Entry<PortChannel, PortRule> entry : ports.rules().entrySet()) {
                    lines.add(formatPortRule(entry.getKey(), entry.getValue()));
                }
            }

            if (repeatNote != null) lines.add(formatRepeat(repeatNote).copy().withStyle(ChatFormatting.YELLOW));

            for (Aggregate aggregate : aggregates) {
                if (matchesAggregate(aggregate, spec)) {
                    lines.add(formatAggregate(aggregate, blockNames).copy().withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            }
        }
        return lines;
    }

    static Component formatRepeat(LytMultiblockScene.RepeatNote note) {
        if (note.max() < 0)
            return Component.translatable("guideme.gt6ce.scene.repeat.unbounded", note.key(), note.min());
        return Component.translatable("guideme.gt6ce.scene.repeat.range", note.key(), note.min(), note.max());
    }

    static Component formatOptionalGroup(OptionalGroup group) {
        return formatOptionalGroup(group, StructureDisplayNames::blockName);
    }

    static Component formatOptionalGroup(OptionalGroup group, Function<ResourceLocation, Component> blockNames) {
        MutableComponent choices = Component.empty();
        List<String> keys = group.choices();
        for (int i = 0; i < keys.size(); i++) {
            if (i > 0) choices.append(" / ");
            choices.append(StructureDisplayNames.formatPlainOrBlock(keys.get(i), blockNames));
        }
        return Component.translatable("guideme.gt6ce.scene.materials.optional", group.count(), choices);
    }

    /**
     * Converts one declared pattern cell into a fixed or dynamic optional {@link MultiblockSceneFilter.Cell}.
     *
     * <p>Cells without alternatives keep the single concrete fixed key (or null for non-buildable predicates). Cells
     * with alternatives collect every distinct candidate choice so the materials list counts them as an optional slot
     * group instead of silently attributing them to the preview's default block.</p>
     */
    static MultiblockSceneFilter.Cell toFilterCell(
            int y,
            LargeMachineLayouts.Cell spec,
            IntFunction<String> fixedPartKeys,
            IntFunction<String> choicePartKeys,
            Function<String, String> placeablePlainKeys) {
        if (spec.alternatives().isEmpty()) {
            String materialKey =
                    spec.plain() != null ? placeablePlainKeys.apply(spec.plain()) : fixedPartKeys.apply(spec.part());
            return new MultiblockSceneFilter.Cell(y, materialKey);
        }
        List<String> choices = new ArrayList<>(1 + spec.alternatives().size());
        addChoiceKey(choices, spec.part(), spec.plain(), choicePartKeys);
        for (var choice : spec.alternatives()) {
            addChoiceKey(choices, choice.part(), choice.plain(), choicePartKeys);
        }
        if (choices.size() > 1) return MultiblockSceneFilter.Cell.optional(y, choices);
        String fixedKey =
                spec.plain() != null ? placeablePlainKeys.apply(spec.plain()) : fixedPartKeys.apply(spec.part());
        return new MultiblockSceneFilter.Cell(y, fixedKey);
    }

    private static void addChoiceKey(
            List<String> out, int part, @Nullable String plain, IntFunction<String> choicePartKeys) {
        String key;
        if (plain != null) {
            key = plain.startsWith(SpecialStructures.FIXED_BLOCK)
                    ? plain.substring(SpecialStructures.FIXED_BLOCK.length())
                    : plain;
        } else if (part <= 0) {
            key = "air";
        } else {
            key = choicePartKeys.apply(part);
        }
        if (key != null && !key.isBlank() && !out.contains(key)) out.add(key);
    }

    static Component formatAggregate(Aggregate aggregate) {
        return formatAggregate(aggregate, StructureDisplayNames::blockName);
    }

    static Component formatAggregate(Aggregate aggregate, Function<ResourceLocation, Component> blockNames) {
        Component label =
                StructureDisplayNames.formatSelection(aggregate.selection(), aggregate.description(), blockNames);
        if (aggregate instanceof Aggregate.Count count) {
            if (count.min() == count.max())
                return Component.translatable("guideme.gt6ce.scene.aggregate.exact", label, count.min());
            if (count.max() < 0) return Component.translatable("guideme.gt6ce.scene.aggregate.min", label, count.min());
            if (count.min() == 0)
                return Component.translatable("guideme.gt6ce.scene.aggregate.max", label, count.max());
            return Component.translatable("guideme.gt6ce.scene.aggregate.range", label, count.min(), count.max());
        }
        return Component.translatable("guideme.gt6ce.scene.aggregate.same", label);
    }

    private static Component formatPortRule(PortChannel channel, PortRule rule) {
        Component channelName =
                Component.translatable("guideme.gt6ce.port." + channel.name().toLowerCase(Locale.ROOT));
        if (rule.faces().isEmpty()) {
            return Component.translatable("guideme.gt6ce.scene.tooltip.port_disabled", channelName)
                    .withStyle(ChatFormatting.DARK_GRAY);
        }
        List<Component> details = new ArrayList<>();
        if (rule.faces().size() < MachineFace.values().length) {
            MutableComponent faces = Component.empty();
            for (int i = 0; i < rule.faces().size(); i++) {
                if (i > 0) faces.append(", ");
                faces.append(Component.translatable(
                        "guideme.gt6ce.face." + rule.faces().get(i).name().toLowerCase(Locale.ROOT)));
            }
            details.add(Component.translatable("guideme.gt6ce.scene.tooltip.port_faces", faces));
        }
        if (!rule.slots().isEmpty()) {
            String slots = rule.slots().stream().map(Object::toString).collect(Collectors.joining(", "));
            details.add(Component.translatable("guideme.gt6ce.scene.tooltip.port_slots", slots));
        }
        if (!rule.filters().isEmpty()) {
            details.add(Component.translatable(
                    "guideme.gt6ce.scene.tooltip.port_filters", String.join(", ", rule.filters())));
        }
        if (details.isEmpty()) return channelName.copy().withStyle(ChatFormatting.GREEN);
        MutableComponent joined = Component.empty();
        for (int i = 0; i < details.size(); i++) {
            if (i > 0) joined.append("; ");
            joined.append(details.get(i));
        }
        return Component.translatable("guideme.gt6ce.scene.tooltip.port", channelName, joined)
                .withStyle(ChatFormatting.GREEN);
    }

    private static boolean matchesAggregate(Aggregate aggregate, LargeMachineLayouts.Cell spec) {
        Aggregate.CellSelector selector = aggregate.selector();
        if (selector.selects(spec.part(), spec.plain(), spec.role())) return true;
        for (var choice : spec.alternatives()) {
            if (selector.selects(choice.part(), choice.plain(), spec.role())) return true;
        }
        return false;
    }
}
