package gregtech.compat.guideme;

import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.PortChannel;
import gregtech.api.multiblock.PortRule;
import gregtech.api.multiblock.StructureConstraint;
import gregtech.api.multiblock.StructurePorts;
import gregtech.content.logistics.LogisticsCoreLayout;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.content.multiblock.MultiblockSceneFilter;
import gregtech.content.multiblock.MultiblockSceneFilter.OptionalGroup;
import gregtech.content.multiblock.SharedFusionStructure;
import gregtech.content.multiblock.SharedLargeMachineLayouts;
import gregtech.content.multiblock.SpecialStructures;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import gregtech.engine.multiblock.tracking.Aggregate;
import gregtech.engine.multiblock.tracking.StructureConstraints;
import gregtech.engine.multiblock.tracking.StructureDisplayNames;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.core.BlockPos;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/**
 * Formats hover tooltips, repeat-section notes, optional slot groups, and whole-structure constraints for
 * {@link LytMultiblockScene}.
 */
final class MultiblockSceneTooltip {
    static final int MAX_TOOLTIP_WIDTH = 220;

    private record CellTooltipParts(List<Component> headerLines, List<Component> constraintLines) {
        List<Component> allLines() {
            if (constraintLines.isEmpty()) return List.copyOf(headerLines);
            List<Component> combined = new ArrayList<>(headerLines.size() + constraintLines.size());
            combined.addAll(headerLines);
            combined.addAll(constraintLines);
            return List.copyOf(combined);
        }
    }

    private MultiblockSceneTooltip() {}

    /** Computes the tooltip width budget for multiblock scenes via {@link GuideMeTooltips#maxTooltipWidth(int, int)}. */
    static int maxTooltipWidth(int screenWidth) {
        return GuideMeTooltips.maxTooltipWidth(screenWidth, MAX_TOOLTIP_WIDTH);
    }

    /** Computes the tooltip wrapped line budget for multiblock scenes via {@link GuideMeTooltips#maxTooltipLines(int)}. */
    static int maxTooltipLines(int screenHeight) {
        return GuideMeTooltips.maxTooltipLines(screenHeight);
    }

    static List<Component> buildWrappedCellTooltip(
            Block block,
            BlockPos offset,
            boolean controller,
            @Nullable LargeMachineLayouts.Cell spec,
            @Nullable LytMultiblockScene.RepeatNote repeatNote,
            @Nullable ResourceLocation controllerId,
            @Nullable String structureName,
            List<LargeMachineLayouts.Cell> layoutCells,
            List<Aggregate> aggregates) {
        boolean overlaid =
                structureName != null && SharedLargeMachineLayouts.overlaid().contains(structureName);
        CellTooltipParts parts = buildCellTooltipParts(
                StructureDisplayNames.blockName(block),
                offset,
                controller,
                spec,
                repeatNote,
                controllerId,
                structureName,
                layoutCells,
                aggregates,
                overlaid,
                StructureDisplayNames::blockName);
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.font == null) {
            return parts.allLines();
        }
        int maxWidth = maxTooltipWidth(GuideMeTooltips.activeScreenWidth(mc));
        int maxLines = maxTooltipLines(GuideMeTooltips.activeScreenHeight(mc));
        return wrapCellTooltip(parts, mc.font.getSplitter(), maxWidth, maxLines);
    }

    static List<Component> buildWrappedCellTooltip(
            @Nullable Component fallbackBlockName,
            BlockPos offset,
            boolean controller,
            @Nullable LargeMachineLayouts.Cell spec,
            @Nullable LytMultiblockScene.RepeatNote repeatNote,
            @Nullable ResourceLocation controllerId,
            @Nullable String structureName,
            List<LargeMachineLayouts.Cell> layoutCells,
            List<Aggregate> aggregates,
            boolean overlaid,
            Function<ResourceLocation, Component> blockNames,
            StringSplitter splitter,
            int screenWidth,
            int screenHeight) {
        CellTooltipParts parts = buildCellTooltipParts(
                fallbackBlockName,
                offset,
                controller,
                spec,
                repeatNote,
                controllerId,
                structureName,
                layoutCells,
                aggregates,
                overlaid,
                blockNames);
        return wrapCellTooltip(parts, splitter, maxTooltipWidth(screenWidth), maxTooltipLines(screenHeight));
    }

    static List<Component> buildCellTooltip(
            Block block,
            BlockPos offset,
            boolean controller,
            @Nullable LargeMachineLayouts.Cell spec,
            @Nullable LytMultiblockScene.RepeatNote repeatNote,
            @Nullable ResourceLocation controllerId,
            @Nullable String structureName,
            List<LargeMachineLayouts.Cell> layoutCells,
            List<Aggregate> aggregates) {
        return buildCellTooltip(
                StructureDisplayNames.blockName(block),
                offset,
                controller,
                spec,
                repeatNote,
                controllerId,
                structureName,
                layoutCells,
                aggregates,
                StructureDisplayNames::blockName);
    }

    static List<Component> buildCellTooltip(
            @Nullable Component fallbackBlockName,
            BlockPos offset,
            boolean controller,
            @Nullable LargeMachineLayouts.Cell spec,
            @Nullable LytMultiblockScene.RepeatNote repeatNote,
            @Nullable ResourceLocation controllerId,
            @Nullable String structureName,
            List<LargeMachineLayouts.Cell> layoutCells,
            List<Aggregate> aggregates,
            Function<ResourceLocation, Component> blockNames) {
        boolean overlaid =
                structureName != null && SharedLargeMachineLayouts.overlaid().contains(structureName);
        return buildCellTooltip(
                fallbackBlockName,
                offset,
                controller,
                spec,
                repeatNote,
                controllerId,
                structureName,
                layoutCells,
                aggregates,
                overlaid,
                blockNames);
    }

    static List<Component> buildCellTooltip(
            @Nullable Component fallbackBlockName,
            BlockPos offset,
            boolean controller,
            @Nullable LargeMachineLayouts.Cell spec,
            @Nullable LytMultiblockScene.RepeatNote repeatNote,
            @Nullable ResourceLocation controllerId,
            @Nullable String structureName,
            List<LargeMachineLayouts.Cell> layoutCells,
            List<Aggregate> aggregates,
            boolean overlaid,
            Function<ResourceLocation, Component> blockNames) {
        return buildCellTooltipParts(
                        fallbackBlockName,
                        offset,
                        controller,
                        spec,
                        repeatNote,
                        controllerId,
                        structureName,
                        layoutCells,
                        aggregates,
                        overlaid,
                        blockNames)
                .allLines();
    }

    private static CellTooltipParts buildCellTooltipParts(
            @Nullable Component fallbackBlockName,
            BlockPos offset,
            boolean controller,
            @Nullable LargeMachineLayouts.Cell spec,
            @Nullable LytMultiblockScene.RepeatNote repeatNote,
            @Nullable ResourceLocation controllerId,
            @Nullable String structureName,
            List<LargeMachineLayouts.Cell> layoutCells,
            List<Aggregate> aggregates,
            boolean overlaid,
            Function<ResourceLocation, Component> blockNames) {
        List<Component> headerLines = new ArrayList<>();
        List<Component> constraintLines = new ArrayList<>();
        Component primaryName = (!controller && spec != null && (spec.plain() != null || fallbackBlockName == null))
                ? StructureDisplayNames.formatChoice(spec.part(), spec.plain(), blockNames)
                : fallbackBlockName != null ? fallbackBlockName : Component.empty();
        MutableComponent header = primaryName.copy().withStyle(ChatFormatting.WHITE);
        if (controller) {
            header.append(" ")
                    .append(Component.translatable("guideme.gt6ce.scene.tooltip.controller")
                            .withStyle(ChatFormatting.GOLD));
        }
        headerLines.add(header);

        if (!controller && spec != null && !spec.alternatives().isEmpty()) {
            MutableComponent alts = Component.empty();
            for (int i = 0; i < spec.alternatives().size(); i++) {
                if (i > 0) alts.append(" / ");
                var choice = spec.alternatives().get(i);
                alts.append(StructureDisplayNames.formatChoice(choice.part(), choice.plain(), blockNames));
            }
            headerLines.add(Component.translatable("guideme.gt6ce.scene.tooltip.alternatives", alts)
                    .withStyle(ChatFormatting.GRAY));
        }

        headerLines.add(Component.translatable(
                        "guideme.gt6ce.scene.tooltip.offset", offset.getX(), offset.getY(), offset.getZ())
                .withStyle(ChatFormatting.GRAY));

        if (!controller && spec != null) {
            Role role = spec.role();
            Component roleName = StructureDisplayNames.formatRole(role);
            ChatFormatting roleColor =
                    (role == Role.CASING || role == Role.AIR) ? ChatFormatting.GRAY : ChatFormatting.AQUA;
            headerLines.add(Component.translatable("guideme.gt6ce.scene.tooltip.role", roleName)
                    .withStyle(roleColor));

            StructurePorts ports = spec.ports();
            if (ports != null && !ports.rules().isEmpty()) {
                for (Map.Entry<PortChannel, PortRule> entry : ports.rules().entrySet()) {
                    headerLines.add(formatPortRule(entry.getKey(), entry.getValue()));
                }
            }

            if (repeatNote != null)
                headerLines.add(formatRepeat(repeatNote).copy().withStyle(ChatFormatting.YELLOW));

            List<Aggregate> matchedAggregates = new ArrayList<>();
            for (Aggregate aggregate : aggregates) {
                if (matchesCell(aggregate.selector(), spec)) matchedAggregates.add(aggregate);
            }
            if (!matchedAggregates.isEmpty()) {
                List<Component> overrideLines = matchedAggregates.size() == aggregates.size()
                        ? resolveConstraintOverrideLines(controllerId, structureName, aggregates, overlaid)
                        : List.of();
                if (!overrideLines.isEmpty()) {
                    for (Component overrideLine : overrideLines) {
                        constraintLines.add(
                                Component.translatable("guideme.gt6ce.scene.tooltip.constraint", overrideLine)
                                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                    }
                } else {
                    for (Aggregate aggregate : matchedAggregates) {
                        constraintLines.add(formatAggregate(aggregate, layoutCells, blockNames)
                                .copy()
                                .withStyle(ChatFormatting.LIGHT_PURPLE));
                    }
                }
            }
        }
        return new CellTooltipParts(List.copyOf(headerLines), List.copyOf(constraintLines));
    }

    private static List<Component> wrapCellTooltip(
            CellTooltipParts parts, StringSplitter splitter, int maxWidth, int maxLines) {
        List<Component> wrappedHeader = GuideMeTooltips.wrapTooltipLines(parts.headerLines(), splitter, maxWidth);
        if (parts.constraintLines().isEmpty()) {
            return wrappedHeader;
        }
        List<List<Component>> wrappedConstraints =
                new ArrayList<>(parts.constraintLines().size());
        int totalLines = wrappedHeader.size();
        for (Component constraint : parts.constraintLines()) {
            List<Component> group = GuideMeTooltips.wrapTooltipLines(List.of(constraint), splitter, maxWidth);
            wrappedConstraints.add(group);
            totalLines += group.size();
        }
        if (totalLines <= maxLines) {
            List<Component> all = new ArrayList<>(totalLines);
            all.addAll(wrappedHeader);
            for (List<Component> group : wrappedConstraints) {
                all.addAll(group);
            }
            return List.copyOf(all);
        }

        int used = wrappedHeader.size();
        int shown = 0;
        List<Component> chosenSummary = List.of();
        for (int i = 0; i < wrappedConstraints.size() - 1; i++) {
            List<Component> group = wrappedConstraints.get(i);
            int remaining = wrappedConstraints.size() - (i + 1);
            List<Component> summary = wrapConstraintSummary(remaining, true, splitter, maxWidth);
            if (used + group.size() + summary.size() <= maxLines) {
                used += group.size();
                shown = i + 1;
                chosenSummary = summary;
            } else {
                break;
            }
        }

        List<Component> result = new ArrayList<>(Math.max(wrappedHeader.size() + 2, maxLines));
        result.addAll(wrappedHeader);
        for (int i = 0; i < shown; i++) {
            result.addAll(wrappedConstraints.get(i));
        }
        if (shown > 0) {
            result.addAll(chosenSummary);
        } else {
            result.addAll(wrapConstraintSummary(wrappedConstraints.size(), false, splitter, maxWidth));
        }
        return List.copyOf(result);
    }

    private static List<Component> wrapConstraintSummary(
            int count, boolean hasPrecedingConstraints, StringSplitter splitter, int maxWidth) {
        String key = hasPrecedingConstraints
                ? "guideme.gt6ce.scene.tooltip.constraints_more"
                : "guideme.gt6ce.scene.tooltip.constraints_see_materials";
        Component summary = Component.translatable(key, count).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        return GuideMeTooltips.wrapTooltipLines(List.of(summary), splitter, maxWidth);
    }

    static List<Component> buildMaterialsConstraints(
            @Nullable ResourceLocation controllerId,
            @Nullable String structureName,
            List<LargeMachineLayouts.Cell> layoutCells,
            List<Aggregate> aggregates) {
        return buildMaterialsConstraints(
                controllerId, structureName, layoutCells, aggregates, StructureDisplayNames::blockName);
    }

    static List<Component> buildMaterialsConstraints(
            @Nullable ResourceLocation controllerId,
            @Nullable String structureName,
            List<LargeMachineLayouts.Cell> layoutCells,
            List<Aggregate> aggregates,
            Function<ResourceLocation, Component> blockNames) {
        boolean overlaid =
                structureName != null && SharedLargeMachineLayouts.overlaid().contains(structureName);
        return buildMaterialsConstraints(controllerId, structureName, layoutCells, aggregates, overlaid, blockNames);
    }

    static List<Component> buildMaterialsConstraints(
            @Nullable ResourceLocation controllerId,
            @Nullable String structureName,
            List<LargeMachineLayouts.Cell> layoutCells,
            List<Aggregate> aggregates,
            boolean overlaid,
            Function<ResourceLocation, Component> blockNames) {
        if (aggregates.isEmpty()) return List.of();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("guideme.gt6ce.scene.materials.constraints"));
        List<Component> overrideLines =
                resolveConstraintOverrideLines(controllerId, structureName, aggregates, overlaid);
        if (!overrideLines.isEmpty()) {
            lines.addAll(overrideLines);
            return List.copyOf(lines);
        }
        for (Aggregate aggregate : aggregates) {
            lines.add(Component.literal("• ").append(formatAggregateRule(aggregate, layoutCells, blockNames)));
        }
        return List.copyOf(lines);
    }

    static Component formatRepeat(LytMultiblockScene.RepeatNote note) {
        if (note.max() < 0)
            return Component.translatable("guideme.gt6ce.scene.repeat.unbounded", note.key(), note.min());
        return Component.translatable("guideme.gt6ce.scene.repeat.range", note.key(), note.min(), note.max());
    }

    /** Parses a concrete {@code namespace:path} block choice key, returning null for tags and predicates. */
    static @Nullable ResourceLocation parseBlockChoiceId(@Nullable String key) {
        if (key == null || key.startsWith("#") || key.startsWith("anyfluid#") || key.indexOf(':') < 0) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(key);
        return id != null && !id.getPath().isEmpty() ? id : null;
    }

    static Component formatOptionalGroup(OptionalGroup group, boolean allChoicesHaveIcons) {
        return formatOptionalGroup(
                group, allChoicesHaveIcons, StructureDisplayNames::blockName, StructureDisplayNames::isRegisteredBlock);
    }

    static Component formatOptionalGroup(
            OptionalGroup group, boolean allChoicesHaveIcons, Function<ResourceLocation, Component> blockNames) {
        return formatOptionalGroup(group, allChoicesHaveIcons, blockNames, id -> false);
    }

    static Component formatOptionalGroup(
            OptionalGroup group,
            boolean allChoicesHaveIcons,
            Function<ResourceLocation, Component> blockNames,
            Predicate<ResourceLocation> isRegisteredBlock) {
        if (allChoicesHaveIcons) {
            return Component.translatable("guideme.gt6ce.scene.materials.optional", group.count());
        }
        MutableComponent choices = Component.empty();
        List<String> keys = group.choices();
        for (int i = 0; i < keys.size(); i++) {
            if (i > 0) choices.append(" / ");
            choices.append(StructureDisplayNames.formatPlainOrBlock(keys.get(i), blockNames, isRegisteredBlock));
        }
        return Component.translatable("guideme.gt6ce.scene.materials.optional_with_choices", group.count(), choices);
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

    static Component formatAggregate(Aggregate aggregate, Function<ResourceLocation, Component> blockNames) {
        return formatAggregate(aggregate, List.of(), blockNames);
    }

    static Component formatAggregate(
            Aggregate aggregate,
            List<LargeMachineLayouts.Cell> layoutCells,
            Function<ResourceLocation, Component> blockNames) {
        return Component.translatable(
                "guideme.gt6ce.scene.tooltip.constraint", formatAggregateRule(aggregate, layoutCells, blockNames));
    }

    static Component formatAggregateRule(
            Aggregate aggregate,
            List<LargeMachineLayouts.Cell> layoutCells,
            Function<ResourceLocation, Component> blockNames) {
        boolean includeRole = roleNeeded(aggregate.selection(), layoutCells);
        Component label = StructureDisplayNames.formatSelection(aggregate.selection(), blockNames, includeRole);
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

    /**
     * Resolves optional manual localized constraint copy keyed by {@code guideme.<namespace>.scene.constraints.<name>}.
     *
     * <p>Disabled automatically when a structure has an active datapack layout overlay or when a built-in structure's
     * active constraints no longer match its built-in baseline, ensuring fallback to mechanical generation.</p>
     */
    static List<Component> resolveConstraintOverrideLines(
            @Nullable ResourceLocation controllerId,
            @Nullable String structureName,
            List<Aggregate> aggregates,
            boolean overlaid) {
        if (overlaid || structureName == null || structureName.isBlank() || aggregates.isEmpty()) return List.of();
        String namespace = controllerId != null ? controllerId.getNamespace() : GregTechIdentity.REGISTRY_NAMESPACE;
        if (GregTechIdentity.REGISTRY_NAMESPACE.equals(namespace)
                && !matchesBuiltinConstraints(structureName, aggregates)) {
            return List.of();
        }
        String key = "guideme." + namespace + ".scene.constraints." + structureName;
        Language lang = Language.getInstance();
        if (!lang.has(key)) return List.of();
        String raw = lang.getOrDefault(key, "");
        if (raw.isBlank()) return List.of();
        String[] split = raw.split("\\R");
        List<Component> lines = new ArrayList<>(split.length);
        for (String line : split) {
            if (!line.isBlank()) lines.add(Component.literal(line));
        }
        return List.copyOf(lines);
    }

    private static boolean matchesBuiltinConstraints(String structureName, List<Aggregate> aggregates) {
        List<StructureConstraint> expected = expectedBuiltinConstraints(structureName);
        if (expected.isEmpty() || expected.size() != aggregates.size()) return false;
        for (int i = 0; i < expected.size(); i++) {
            StructureConstraint constraint = expected.get(i);
            Aggregate actual = aggregates.get(i);
            if (!constraint.selection().equals(actual.selection())) return false;
            if (constraint instanceof StructureConstraint.Count expectedCount) {
                if (!(actual instanceof Aggregate.Count actualCount)
                        || expectedCount.min() != actualCount.min()
                        || expectedCount.max() != actualCount.max()) {
                    return false;
                }
            } else if (!(actual instanceof Aggregate.SameBlock)) {
                return false;
            }
        }
        return true;
    }

    private static List<StructureConstraint> expectedBuiltinConstraints(String structureName) {
        if ("logisticscore".equals(structureName)) return LogisticsCoreLayout.CONSTRAINTS;
        if ("fusionreactor".equals(structureName)) return SharedFusionStructure.LAYOUT.constraints();
        if (SharedLargeMachineLayouts.builtIn(structureName)) {
            var baseline = SharedLargeMachineLayouts.baselineLayout(structureName);
            return baseline == null ? List.of() : baseline.constraints();
        }
        return List.of();
    }

    private static boolean roleNeeded(
            StructureConstraint.Selection selection, List<LargeMachineLayouts.Cell> layoutCells) {
        if (selection.match() == null || selection.role() == null || layoutCells.isEmpty()) return true;
        Role targetRole = Role.valueOf(selection.role().name());
        Aggregate.CellSelector matchOnly = StructureConstraints.matchSelector(selection.match());
        for (LargeMachineLayouts.Cell cell : layoutCells) {
            if (cell.role() == targetRole) continue;
            if (matchesCell(matchOnly, cell)) return true;
        }
        return false;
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

    private static boolean matchesCell(Aggregate.CellSelector selector, LargeMachineLayouts.Cell spec) {
        if (selector.selects(spec.part(), spec.plain(), spec.role())) return true;
        for (var choice : spec.alternatives()) {
            if (selector.selects(choice.part(), choice.plain(), spec.role())) return true;
        }
        return false;
    }
}
