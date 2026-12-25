package gregtech.engine.multiblock.tracking;

import gregtech.api.multiblock.CellMatch;
import gregtech.api.multiblock.StructureConstraint;
import gregtech.api.multiblock.StructureRole;
import gregtech.content.multiblock.LargeMachineParts;
import gregtech.content.multiblock.SharedLargeMachineParts;
import gregtech.content.multiblock.SpecialStructures;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

/**
 * Formats multiblock constraint selections, cell matches, roles, and block/predicate tokens into localized
 * {@link Component} text shared by {@link StructureDiagnostic} and GuideME multiblock tooltips.
 */
public final class StructureDisplayNames {
    private StructureDisplayNames() {}

    public static Component formatSelection(
            @Nullable StructureConstraint.Selection selection, @Nullable String fallbackDescription) {
        return formatSelection(selection, fallbackDescription, StructureDisplayNames::blockName);
    }

    public static Component formatSelection(
            @Nullable StructureConstraint.Selection selection,
            @Nullable String fallbackDescription,
            Function<ResourceLocation, Component> blockNames) {
        if (selection == null) return formatSelectionString(fallbackDescription, blockNames);
        CellMatch match = selection.match();
        StructureRole role = selection.role();
        if (match == null && role == null) return Component.translatable("gt6ce.structure.diagnostic.selection.any");
        if (match == null)
            return Component.translatable("gt6ce.structure.diagnostic.selection.role_only", formatRole(role));
        Component matchText = formatMatch(match, blockNames);
        if (role == null) return matchText;
        return Component.translatable("gt6ce.structure.diagnostic.selection.with_role", matchText, formatRole(role));
    }

    public static Component formatSelectionString(@Nullable String raw) {
        return formatSelectionString(raw, StructureDisplayNames::blockName);
    }

    public static Component formatSelectionString(
            @Nullable String raw, Function<ResourceLocation, Component> blockNames) {
        StructureConstraint.Selection parsed = parseSelection(raw);
        if (parsed != null) return formatSelection(parsed, null, blockNames);
        String trimmed = raw == null ? "" : raw.trim();
        return trimmed.isEmpty()
                ? Component.translatable("gt6ce.structure.diagnostic.selection.any")
                : Component.literal(trimmed);
    }

    public static Component formatMatch(CellMatch match, Function<ResourceLocation, Component> blockNames) {
        if (match instanceof CellMatch.OneOf oneOf) {
            MutableComponent joined = Component.empty();
            List<CellMatch> members = oneOf.members();
            for (int i = 0; i < members.size(); i++) {
                if (i > 0) joined.append(" / ");
                joined.append(formatMatch(members.get(i), blockNames));
            }
            return joined;
        }
        if (match instanceof CellMatch.Part part) return formatPartName(part.name());
        if (match instanceof CellMatch.Air) return predicate("air");
        if (match instanceof CellMatch.AnyOpaque) return predicate("anyopaque");
        if (match instanceof CellMatch.AnyFluid fluid) return formatAnyFluid(fluid.tag());
        if (match instanceof CellMatch.Block block) return formatBlockId(block.id(), blockNames);
        if (match instanceof CellMatch.Tag tag) return formatTag("block", tag.id());
        return Component.literal(match.toString());
    }

    public static Component formatChoice(
            int part, @Nullable String plain, Function<ResourceLocation, Component> blockNames) {
        if (plain != null) return formatPlainOrBlock(plain, blockNames);
        if (part <= 0) return predicate("air");
        var registered = LargeMachineParts.find(part);
        if (registered != null && registered.isPresent())
            return registered.get().getName();
        String blockId = SharedLargeMachineParts.blockIdForPart(part);
        return blockId != null ? blockTranslation(blockId) : Component.literal("part:" + part);
    }

    public static Component formatPlainOrBlock(String token, Function<ResourceLocation, Component> blockNames) {
        if (token.equals("air")
                || token.equals("anyopaque")
                || token.equals("anyfluid")
                || token.equals(SpecialStructures.BEDROCK_FLOOR)) {
            return predicate(token);
        }
        if (token.startsWith("anyfluid#")) return formatAnyFluid(token.substring("anyfluid#".length()));
        String normalized = token.startsWith(SpecialStructures.FIXED_BLOCK)
                ? token.substring(SpecialStructures.FIXED_BLOCK.length())
                : token;
        if (normalized.startsWith("#")) return formatTag("block", normalized.substring(1));
        if (normalized.indexOf(':') >= 0) return formatBlockId(normalized, blockNames);
        if (SharedLargeMachineParts.blockIdForPart(normalized) != null) return formatPartName(normalized);
        return Component.literal(normalized);
    }

    public static Component formatRole(StructureRole role) {
        return Component.translatable("guideme.gt6ce.role." + role.name().toLowerCase(Locale.ROOT));
    }

    public static Component formatRole(Role role) {
        return Component.translatable("guideme.gt6ce.role." + role.name().toLowerCase(Locale.ROOT));
    }

    /** Runtime block-name lookup via the Minecraft block registry, falling back to the block id if untranslated. */
    public static Component blockName(ResourceLocation id) {
        if (BuiltInRegistries.BLOCK.containsKey(id))
            return BuiltInRegistries.BLOCK.get(id).getName();
        return blockTranslation(id);
    }

    /** Translates a block id via {@code block.<ns>.<path>} while falling back to the raw {@code ns:path} id. */
    public static Component blockTranslation(ResourceLocation id) {
        return Component.translatableWithFallback("block." + id.getNamespace() + "." + id.getPath(), id.toString());
    }

    /** Parses the canonical {@link StructureConstraints#describeSelection} syntax back into a structured selection. */
    static @Nullable StructureConstraint.Selection parseSelection(@Nullable String raw) {
        if (raw == null) return StructureConstraint.Selection.all();
        String text = raw.trim();
        if (text.isEmpty()) return StructureConstraint.Selection.all();

        StructureRole role = null;
        if (text.endsWith("]")) {
            int open = text.lastIndexOf('[');
            if (open == 0 || (open > 0 && text.charAt(open - 1) == ' ')) {
                StructureRole candidate = parseRole(text.substring(open + 1, text.length() - 1));
                if (candidate != null) {
                    role = candidate;
                    text = text.substring(0, open).trim();
                }
            }
        }
        if (text.isEmpty()) return new StructureConstraint.Selection(null, role);

        try {
            if (text.startsWith("[") && text.endsWith("]")) {
                String inner = text.substring(1, text.length() - 1);
                String[] tokens = inner.split(",");
                if (tokens.length < 2) return null;
                List<CellMatch> members = new ArrayList<>(tokens.length);
                for (String token : tokens) members.add(CellMatch.parse(token.trim()));
                return new StructureConstraint.Selection(CellMatch.oneOf(members), role);
            }
            return new StructureConstraint.Selection(CellMatch.parse(text), role);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static Component formatPartName(String name) {
        if (SpecialStructures.BEDROCK_FLOOR.equals(name)) return predicate(SpecialStructures.BEDROCK_FLOOR);
        int id = SharedLargeMachineParts.idForName(name);
        if (id > 0) {
            var registered = LargeMachineParts.find(id);
            if (registered != null && registered.isPresent())
                return registered.get().getName();
        }
        String blockId = SharedLargeMachineParts.blockIdForPart(name);
        return blockId != null ? blockTranslation(blockId) : Component.literal(name);
    }

    private static Component formatAnyFluid(@Nullable String fluidTag) {
        if (fluidTag == null || fluidTag.isBlank()) return predicate("anyfluid");
        return Component.translatable(
                "gt6ce.structure.diagnostic.predicate.anyfluid_tagged", formatTag("fluid", fluidTag));
    }

    private static Component formatBlockId(String blockId, Function<ResourceLocation, Component> blockNames) {
        ResourceLocation id = ResourceLocation.tryParse(blockId);
        return id != null ? blockNames.apply(id) : Component.literal(blockId);
    }

    private static Component formatTag(String kind, String tagId) {
        ResourceLocation id = ResourceLocation.tryParse(tagId);
        if (id != null) {
            String key =
                    "tag." + kind + "." + id.getNamespace() + "." + id.getPath().replace('/', '.');
            return Component.translatableWithFallback(key, "#" + tagId);
        }
        return Component.literal("#" + tagId);
    }

    private static Component blockTranslation(String blockId) {
        int colon = blockId.indexOf(':');
        if (colon <= 0 || colon == blockId.length() - 1) return Component.literal(blockId);
        return Component.translatableWithFallback(
                "block." + blockId.substring(0, colon) + "." + blockId.substring(colon + 1), blockId);
    }

    private static Component predicate(String name) {
        return Component.translatable("gt6ce.structure.diagnostic.predicate." + name);
    }

    private static @Nullable StructureRole parseRole(String text) {
        for (StructureRole role : StructureRole.values()) {
            if (role.name().equals(text)) return role;
        }
        return null;
    }
}
