package gregtech.compat.guideme;

import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.PortChannel;
import gregtech.api.multiblock.PortRule;
import gregtech.api.multiblock.StructurePorts;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.content.multiblock.SpecialStructures;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import gregtech.engine.multiblock.tracking.Aggregate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/** Formats hover tooltips, repeat-section notes, and aggregate constraints for {@link LytMultiblockScene}. */
final class MultiblockSceneTooltip {
    private MultiblockSceneTooltip() {}

    static List<Component> buildCellTooltip(
            Block block,
            BlockPos offset,
            boolean controller,
            @Nullable LargeMachineLayouts.Cell spec,
            @Nullable LytMultiblockScene.RepeatNote repeatNote,
            List<Aggregate> aggregates) {
        List<Component> lines = new ArrayList<>();
        Component primaryName =
                (!controller && spec != null && spec.plain() != null) ? formatMatch(0, spec.plain()) : block.getName();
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
                alts.append(formatMatch(choice.part(), choice.plain()));
            }
            lines.add(Component.translatable("guideme.gt6ce.scene.tooltip.alternatives", alts)
                    .withStyle(ChatFormatting.GRAY));
        }

        lines.add(Component.translatable(
                        "guideme.gt6ce.scene.tooltip.offset", offset.getX(), offset.getY(), offset.getZ())
                .withStyle(ChatFormatting.GRAY));

        if (!controller && spec != null) {
            Role role = spec.role();
            Component roleName =
                    Component.translatable("guideme.gt6ce.role." + role.name().toLowerCase(Locale.ROOT));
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
                    lines.add(formatAggregate(aggregate).copy().withStyle(ChatFormatting.LIGHT_PURPLE));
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

    static Component formatAggregate(Aggregate aggregate) {
        if (aggregate instanceof Aggregate.Count count) {
            String label = labelOf(count.description());
            if (count.min() == count.max())
                return Component.translatable("guideme.gt6ce.scene.aggregate.exact", label, count.min());
            if (count.max() < 0) return Component.translatable("guideme.gt6ce.scene.aggregate.min", label, count.min());
            return Component.translatable("guideme.gt6ce.scene.aggregate.range", label, count.min(), count.max());
        }
        Aggregate.SameBlock same = (Aggregate.SameBlock) aggregate;
        return Component.translatable("guideme.gt6ce.scene.aggregate.same", labelOf(same.description()));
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

    private static Component formatMatch(int part, @Nullable String plain) {
        if (plain == null)
            return new LargeMachineLayouts.Cell(0, 0, 0, part, Role.CASING)
                    .block()
                    .getName();
        if (plain.equals("air")
                || plain.equals("anyopaque")
                || plain.equals("anyfluid")
                || plain.equals(SpecialStructures.BEDROCK_FLOOR)) {
            return Component.translatable("gt6ce.structure.diagnostic.predicate." + plain);
        }
        if (plain.startsWith("anyfluid#")) {
            return Component.translatable("gt6ce.structure.diagnostic.predicate.anyfluid")
                    .append(" (")
                    .append(plain.substring("anyfluid".length()))
                    .append(")");
        }
        String normalized = plain.startsWith(SpecialStructures.FIXED_BLOCK)
                ? plain.substring(SpecialStructures.FIXED_BLOCK.length())
                : plain;
        if (!normalized.startsWith("#")) {
            ResourceLocation id = ResourceLocation.tryParse(normalized);
            if (id != null && BuiltInRegistries.BLOCK.containsKey(id))
                return BuiltInRegistries.BLOCK.get(id).getName();
        }
        return Component.literal(normalized);
    }

    private static boolean matchesAggregate(Aggregate aggregate, LargeMachineLayouts.Cell spec) {
        Aggregate.CellSelector selector = aggregate instanceof Aggregate.Count count
                ? count.selector()
                : ((Aggregate.SameBlock) aggregate).selector();
        if (selector.selects(spec.part(), spec.plain(), spec.role())) return true;
        for (var choice : spec.alternatives()) {
            if (selector.selects(choice.part(), choice.plain(), spec.role())) return true;
        }
        return false;
    }

    private static String labelOf(@Nullable String description) {
        return description == null || description.isBlank() ? "*" : description.trim();
    }
}
