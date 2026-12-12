package gregtech.api.addon.material;

import gregtech.api.internal.AddonNames;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialComposition;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One addon item prefix. {@code amount} is GregTech units, the same unit as
 * {@link MaterialComposition.Part#amount()}: one ingot is {@link GTValues#U}, so 8U is {@code 8 * GTValues.U}.
 * The amount must be a positive multiple of {@link GTValues#U72}, so fractional forms such as a
 * tiny dust ({@link GTValues#U9}) or a small dust ({@link GTValues#U4}) are allowed.
 * {@code texture} is a path in the addon's own namespace, with no namespace written in the string.
 */
public record PrefixDeclaration(
        FormKey key,
        String displayPrefix,
        String displaySuffix,
        long amount,
        String texture,
        List<MaterialKey> materials,
        Set<PrefixCondition> conditions,
        List<MaterialKey> excludedMaterials,
        boolean block,
        String oreDictionary
) {
    private static final Pattern ORE_DICTIONARY = Pattern.compile("[a-z0-9_]+(?:/[a-z0-9_]+)*");

    /** Item prefix. A block prefix uses {@link #block}. */
    public PrefixDeclaration(String name, String displayPrefix, String displaySuffix, long amount,
                             String texture, List<String> materials, Set<PrefixCondition> conditions) {
        this(new FormKey(name), displayPrefix, displaySuffix, amount, texture, keys(materials), conditions, List.of(), false, "");
    }

    /** Item prefix with material names removed after the conditions select. */
    public PrefixDeclaration(String name, String displayPrefix, String displaySuffix, long amount,
                             String texture, List<String> materials, Set<PrefixCondition> conditions,
                             List<String> excludedMaterials) {
        this(new FormKey(name), displayPrefix, displaySuffix, amount, texture, keys(materials), conditions, keys(excludedMaterials),
                false, "");
    }

    /**
     * Solid cube block prefix. {@code texture} is a path in the addon namespace.
     * {@code oreDictionary} is a tag path, such as {@code storage_blocks/sample_casing}. Each material is tagged
     * {@code <oreDictionary>/<material>} in the loader's tag namespace: {@code forge:} on Forge 1.20.1,
     * and both {@code forge:} and {@code c:} on NeoForge 1.21.1.
     * {@code amount} is GregTech units, the same unit as an item prefix.
     */
    public static PrefixDeclaration block(String name, String displayPrefix, String displaySuffix, long amount,
                                          String texture, String oreDictionary, List<String> materials) {
        return new PrefixDeclaration(new FormKey(name), displayPrefix, displaySuffix, amount, texture,
                keys(materials), Set.of(), List.of(), true, oreDictionary);
    }

    public String name() { return key.name(); }

    private static List<MaterialKey> keys(List<String> names) {
        if (names == null) throw new IllegalArgumentException("Missing prefix material list");
        return names.stream().map(MaterialKey::new).toList();
    }

    private static List<MaterialKey> checked(List<MaterialKey> materials, String name) {
        if (materials == null) throw new IllegalArgumentException("Missing material list for " + name);
        if (new HashSet<>(materials).size() != materials.size())
            throw new IllegalArgumentException("Duplicate prefix material for " + name);
        return List.copyOf(materials);
    }

    public static Builder builder(String name) { return new Builder(new FormKey(name)); }

    public static final class Builder {
        private final FormKey key;
        private String prefix = "";
        private String suffix = "";
        private String texture = "";
        private long amount;
        private boolean block;
        private String oreDictionary = "";
        private final List<MaterialKey> materials = new ArrayList<>();
        private final List<MaterialKey> excluded = new ArrayList<>();
        private final Set<PrefixCondition> conditions = new HashSet<>();

        private Builder(FormKey key) { this.key = key; }

        public Builder display(String before, String after) { prefix = before; suffix = after; return this; }
        public Builder amount(long units) { amount = units; return this; }
        public Builder texture(String path) { texture = path; return this; }
        public Builder material(MaterialKey material) { materials.add(material); return this; }
        public Builder material(String name) { return material(new MaterialKey(name)); }
        public Builder exclude(MaterialKey material) { excluded.add(material); return this; }
        public Builder condition(PrefixCondition condition) { conditions.add(condition); return this; }
        public Builder block(String tagPath) { block = true; oreDictionary = tagPath; return this; }

        public PrefixDeclaration build() {
            return new PrefixDeclaration(key, prefix, suffix, amount, texture, materials, conditions,
                    excluded, block, oreDictionary);
        }
    }

    public PrefixDeclaration {
        String name = key.name();
        if (!AddonNames.matches(AddonNames.PREFIX_NAME, name))
            throw new IllegalArgumentException(
                    "Prefix name must start with a lower-case letter and use letters and digits: " + name);
        if (displayPrefix == null || displaySuffix == null)
            throw new IllegalArgumentException(
                    "Prefix '" + name + "' display text must not be null; pass an empty string when unused");
        if (displayPrefix.isBlank() && displaySuffix.isBlank())
            throw new IllegalArgumentException("Prefix '" + name + "' needs a display prefix or a display suffix");
        if (displayPrefix.indexOf('\n') >= 0 || displaySuffix.indexOf('\n') >= 0)
            throw new IllegalArgumentException("Prefix '" + name + "' display text must be one line");
        if (displayPrefix.length() > 64 || displaySuffix.length() > 64)
            throw new IllegalArgumentException("Prefix '" + name + "' display text is longer than 64 characters");
        if (amount <= 0 || amount % GTValues.U72 != 0)
            throw new IllegalArgumentException("Prefix '" + name
                    + "' amount must be a positive multiple of U72 (one ingot is GTValues.U;"
                    + " a tiny dust is GTValues.U9)");
        if (!AddonNames.matches(AddonNames.SEGMENT_PATH, texture))
            throw new IllegalArgumentException(
                    "Prefix '" + name + "' texture must be a path in the addon namespace: " + texture);
        materials = checked(materials, name);
        excludedMaterials = checked(excludedMaterials, name);
        if (conditions == null)
            throw new IllegalArgumentException("Prefix '" + name + "' needs a condition set; pass an empty set");
        conditions = conditions.isEmpty() ? Set.of() : Set.copyOf(conditions);
        boolean positive = false;
        for (PrefixCondition condition : conditions) if (condition.positive()) positive = true;
        if (materials.isEmpty() && !positive)
            throw new IllegalArgumentException(
                    "Prefix '" + name + "' needs materials, or a positive condition"
                            + " (tool stats, smithable, metal, molten or alloy)");
        if (oreDictionary == null)
            throw new IllegalArgumentException(
                    "Prefix '" + name + "' ore dictionary must not be null; pass an empty string for an item prefix");
        if (block && !AddonNames.matches(ORE_DICTIONARY, oreDictionary))
            throw new IllegalArgumentException(
                    "Prefix '" + name + "' ore dictionary name must be a tag path: " + oreDictionary);
        if (!block && !oreDictionary.isEmpty())
            throw new IllegalArgumentException("Prefix '" + name + "' is an item prefix and has no ore dictionary");
    }
}
