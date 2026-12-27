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
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/**
 * Formats multiblock constraint selections, cell matches, roles, and block/predicate tokens into localized
 * {@link Component} text shared by {@link StructureDiagnostic} and GuideME multiblock tooltips.
 */
public final class StructureDisplayNames {
    private static final String PART_PREFIX = "part:";

    private StructureDisplayNames() {}

    public static Component formatSelection(StructureConstraint.Selection selection) {
        return formatSelection(selection, StructureDisplayNames::blockName, true);
    }

    public static Component formatSelection(
            StructureConstraint.Selection selection, Function<ResourceLocation, Component> blockNames) {
        return formatSelection(selection, blockNames, true);
    }

    public static Component formatSelection(
            StructureConstraint.Selection selection,
            Function<ResourceLocation, Component> blockNames,
            boolean includeRole) {
        Objects.requireNonNull(selection, "selection");
        CellMatch match = selection.match();
        StructureRole role = selection.role();
        if (match == null && role == null) return Component.translatable("gt6ce.structure.diagnostic.selection.any");
        if (match == null)
            return Component.translatable("gt6ce.structure.diagnostic.selection.role_only", formatRole(role));
        Component matchText = formatMatch(match, blockNames);
        if (role == null || !includeRole) return matchText;
        return Component.translatable("gt6ce.structure.diagnostic.selection.with_role", matchText, formatRole(role));
    }

    public static Component formatSelectionString(@Nullable String raw) {
        return formatSelectionString(raw, StructureDisplayNames::blockName);
    }

    public static Component formatSelectionString(
            @Nullable String raw, Function<ResourceLocation, Component> blockNames) {
        StructureConstraint.Selection parsed = parseSelection(raw);
        if (parsed != null) return formatSelection(parsed, blockNames, true);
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
        if (match instanceof CellMatch.Part part) return formatPartName(part.name(), blockNames);
        if (match instanceof CellMatch.Air) return predicate("air");
        if (match instanceof CellMatch.AnyOpaque) return predicate("anyopaque");
        if (match instanceof CellMatch.AnyFluid fluid) return formatAnyFluid(fluid.tag());
        if (match instanceof CellMatch.Block block) return formatBlockId(block.id(), blockNames);
        if (match instanceof CellMatch.Tag tag) return formatTag("block", tag.id());
        return Component.literal(match.toString());
    }

    public static Component formatChoice(
            int part, @Nullable String plain, Function<ResourceLocation, Component> blockNames) {
        if (plain != null) return formatPlainOrBlock(plain, blockNames, id -> true);
        if (part <= 0) return predicate("air");
        return formatPartId(part, PART_PREFIX + part, blockNames);
    }

    public static Component formatPlainOrBlock(String token, Function<ResourceLocation, Component> blockNames) {
        return formatPlainOrBlock(token, blockNames, id -> false);
    }

    public static Component formatPlainOrBlock(
            String token,
            Function<ResourceLocation, Component> blockNames,
            Predicate<ResourceLocation> isRegisteredBlock) {
        if (token.equals("air")
                || token.equals("anyopaque")
                || token.equals("anyfluid")
                || token.equals(SpecialStructures.BEDROCK_FLOOR)) {
            return predicate(token);
        }
        if (token.startsWith("anyfluid#")) return formatAnyFluid(token.substring("anyfluid#".length()));
        if (token.startsWith(SpecialStructures.FIXED_BLOCK)) {
            return formatBlockId(token.substring(SpecialStructures.FIXED_BLOCK.length()), blockNames);
        }
        if (token.startsWith("#")) return formatTag("block", token.substring(1));
        if (token.startsWith(PART_PREFIX)) {
            Integer numeric = tryParsePositiveInt(token.substring(PART_PREFIX.length()));
            if (numeric != null) {
                ResourceLocation blockId = ResourceLocation.tryParse(token);
                if (blockId != null && isRegisteredBlock.test(blockId)) {
                    return blockNames.apply(blockId);
                }
                return formatPartId(numeric, token, blockNames);
            }
        }
        if (token.indexOf(':') >= 0) return formatBlockId(token, blockNames);
        if (SharedLargeMachineParts.blockIdForPart(token) != null) return formatPartName(token, blockNames);
        return Component.literal(token);
    }

    public static Component formatRole(StructureRole role) {
        return Component.translatable("guideme.gt6ce.role." + role.name().toLowerCase(Locale.ROOT));
    }

    public static Component formatRole(Role role) {
        return Component.translatable("guideme.gt6ce.role." + role.name().toLowerCase(Locale.ROOT));
    }

    /** Runtime check for whether {@code id} is registered in the Minecraft block registry. */
    public static boolean isRegisteredBlock(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.containsKey(id);
    }

    /** Runtime block-name lookup via the Minecraft block registry, falling back to the block id if untranslated. */
    public static Component blockName(ResourceLocation id) {
        return blockName(
                id,
                key -> BuiltInRegistries.BLOCK.containsKey(key)
                        ? BuiltInRegistries.BLOCK.get(key).getName()
                        : null);
    }

    /**
     * Resolves a block's display component via a registry-backed name lookup while preserving client-side translation
     * keys, custom {@link Block#getName()} overrides, and an {@code id.toString()} fallback when untranslated.
     */
    public static Component blockName(ResourceLocation id, Function<ResourceLocation, Component> registeredNames) {
        Component registered = registeredNames.apply(id);
        return registered != null ? withBlockNameFallback(registered, id) : blockTranslation(id);
    }

    /** Formats a registered block while preserving client-side translation and falling back to its registry id. */
    public static Component blockName(Block block) {
        return formatRegisteredBlock(block, BuiltInRegistries.BLOCK.getKey(block));
    }

    /**
     * Preserves custom {@link Block#getName()} overrides and client-side {@link TranslatableContents} while adding
     * {@code id.toString()} as fallback whenever a translatable block name has no fallback.
     */
    public static Component formatRegisteredBlock(Block block, ResourceLocation id) {
        return withBlockNameFallback(block.getName(), id);
    }

    public static Component withBlockNameFallback(Component name, ResourceLocation id) {
        if (name.getContents() instanceof TranslatableContents tc && tc.getFallback() == null) {
            MutableComponent wrapped = Component.translatableWithFallback(tc.getKey(), id.toString(), tc.getArgs())
                    .withStyle(name.getStyle());
            for (Component sibling : name.getSiblings()) {
                wrapped.append(sibling.copy());
            }
            return wrapped;
        }
        return name;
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

    private static Component formatPartId(int id, String rawToken, Function<ResourceLocation, Component> blockNames) {
        if (id > 0) {
            ResourceLocation blockId = partBlockId(id);
            if (blockId != null) return blockNames.apply(blockId);
        }
        return Component.literal(rawToken);
    }

    private static Component formatPartName(String name, Function<ResourceLocation, Component> blockNames) {
        int id = SharedLargeMachineParts.idForName(name);
        if (id > 0) {
            ResourceLocation blockId = partBlockId(id);
            if (blockId != null) return blockNames.apply(blockId);
        }
        String blockId = SharedLargeMachineParts.blockIdForPart(name);
        return blockId != null ? formatBlockId(blockId, blockNames) : Component.literal(name);
    }

    private static @Nullable ResourceLocation partBlockId(int id) {
        var registered = LargeMachineParts.find(id);
        if (registered != null) return registered.getId();
        String blockId = SharedLargeMachineParts.blockIdForPart(id);
        return blockId != null ? ResourceLocation.tryParse(blockId) : null;
    }

    private static @Nullable Integer tryParsePositiveInt(String text) {
        if (text.isEmpty() || text.charAt(0) == '0') return null;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') return null;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static Component formatAnyFluid(@Nullable String fluidTag) {
        if (fluidTag == null || fluidTag.isBlank()) return predicate("anyfluid");
        return Component.translatable(
                "gt6ce.structure.diagnostic.predicate.anyfluid_tagged", formatTag("fluid", fluidTag));
    }

    private static Component formatBlockId(String blockId, Function<ResourceLocation, Component> blockNames) {
        ResourceLocation id = ResourceLocation.tryParse(blockId);
        return id != null && !id.getPath().isEmpty() ? blockNames.apply(id) : Component.literal(blockId);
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
