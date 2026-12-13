package gregtech.engine.material;

import gregtech.api.material.*;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.stack.StackData;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Only equal material forms may substitute. Generic tags (all ingots/ores) never imply equality. */
public final class MaterialEquivalence {
    public record Form(MaterialPrefix prefix, GTMaterial material) {}

    /**
     * 1:1 equivalent common tag groups: safe both for exporting GT items into {@code #forge:}/{@code #c:}
     * and for uniting {@code #gt6ce:}/{@code #forge:}/{@code #c:} under the acyclic consumer tag
     * {@code #gt6ce:crafting_inputs/<group>/<mat>}.
     */
    private static final Map<String, String> EQUIVALENT_COMMON = Map.ofEntries(
            Map.entry("ingot", "ingots"),
            Map.entry("nugget", "nuggets"),
            Map.entry("dust", "dusts"),
            Map.entry("dustSmall", "small_dusts"),
            Map.entry("dustTiny", "tiny_dusts"),
            Map.entry("gem", "gems"),
            Map.entry("plate", "plates"),
            Map.entry("stick", "rods"),
            Map.entry("stickLong", "long_rods"),
            Map.entry("gearGt", "gears"),
            Map.entry("ring", "rings"),
            Map.entry("bolt", "bolts"),
            Map.entry("screw", "screws"),
            Map.entry("gearGtSmall", "small_gears"),
            Map.entry("foil", "foils"),
            Map.entry("wireGt01", "wires"),
            Map.entry("rawOreChunk", "raw_ore_chunks"));

    /**
     * Broader external common tag groups ({@code GT form ⊂ common tag}): GT forms export into these
     * tags for cross-mod visibility, but crafting and machine recipes stay on narrow {@code #gt6ce:}
     * form tags. {@code #forge:ores/*} also carries 2x {@code DenseOreBlock}, and
     * {@code #forge:raw_materials/*} carries vanilla {@code raw_iron}/{@code raw_copper}/{@code raw_gold}.
     */
    private static final Map<String, String> EXPORT_ONLY_COMMON = Map.of(
            "oreRaw", "raw_materials",
            "ore", "ores");

    private static final Map<String, String> COMMON = buildCommon();

    private static Map<String, String> buildCommon() {
        var map = new LinkedHashMap<String, String>(EQUIVALENT_COMMON.size() + EXPORT_ONLY_COMMON.size());
        map.putAll(EQUIVALENT_COMMON);
        map.putAll(EXPORT_ONLY_COMMON);
        return Map.copyOf(map);
    }

    private MaterialEquivalence() {}

    public static Form form(ItemStack stack) {
        var data = ItemMaterialRegistry.get(stack).orElse(null);
        if (data == null
                || data.prefix() == null
                || data.components().size() != 1
                || data.amount() != data.prefix().getMaterialWeight()) return null;
        return new Form(data.prefix(), data.material().resolve());
    }

    public static String materialName(GTMaterial m) {
        if (m.getName().equals("NetherQuartz")) return "quartz";
        if (m.getName().equals("Tungstensteel")) return "tungsten_steel";
        return m.getName().replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }
    /** One tag path plus its non-colliding alternate spelling accepted by {@link #hasForgeTag}. */
    private record TagForms(String path, String alternate) {}

    /**
     * Immutable-swap snapshot binding registered material names to their derived tag caches so
     * concurrent readers never observe torn or cross-generation entries, and phase transitions
     * ({@code DEFINITIONS -> LINKS -> READY}) invalidate any pre-link lookups.
     */
    private record RegisteredNamesSnapshot(
            int materialCount,
            GTMaterialRegistry.RegistrationPhase phase,
            Set<String> names,
            Map<String, TagForms> pathTags,
            Map<String, List<TagKey<Item>>> tagKeys) {}

    private static volatile RegisteredNamesSnapshot registeredSnapshot =
            new RegisteredNamesSnapshot(-1, null, Set.of(), Map.of(), Map.of());

    private static final Map<String, TagKey<Item>> FORGE_TAGS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, TagKey<Item>> COMMON_TAGS = new java.util.concurrent.ConcurrentHashMap<>();

    private static RegisteredNamesSnapshot registeredSnapshot() {
        var all = GTMaterialRegistry.allMaterials();
        int count = all.size();
        var phase = GTMaterialRegistry.registrationPhase();
        var current = registeredSnapshot;
        if (current.materialCount() == count && current.phase() == phase) return current;
        synchronized (MaterialEquivalence.class) {
            all = GTMaterialRegistry.allMaterials();
            count = all.size();
            phase = GTMaterialRegistry.registrationPhase();
            current = registeredSnapshot;
            if (current.materialCount() == count && current.phase() == phase) return current;
            var names = new HashSet<String>(Math.max(16, count * 2));
            for (var material : all) {
                if (material.isValid()) names.add(materialName(material.resolve()));
            }
            var next = new RegisteredNamesSnapshot(
                    count,
                    phase,
                    Set.copyOf(names),
                    new java.util.concurrent.ConcurrentHashMap<>(),
                    new java.util.concurrent.ConcurrentHashMap<>());
            registeredSnapshot = next;
            return next;
        }
    }

    /**
     * Alternate spelling path for the last material segment, or {@code null} when that alternate
     * spelling belongs to a distinct registered material.
     */
    public static String nonCollidingAlternatePath(String path) {
        return MaterialTagAliases.nonCollidingAlternatePath(
                path, registeredSnapshot().names()::contains);
    }

    public static String tagPath(Form f) {
        String group = COMMON.get(f.prefix().getName());
        return group == null ? null : group + "/" + materialName(f.material());
    }

    /** Common tag path only for 1:1 equivalent groups safe to import into GT tags/ingredients. */
    public static String equivalentTagPath(Form f) {
        String group = EQUIVALENT_COMMON.get(f.prefix().getName());
        return group == null ? null : group + "/" + materialName(f.material());
    }

    private static final Map<String, String> EQUIVALENT_COMMON_BY_SNAKE = buildEquivalentCommonBySnake();

    private static Map<String, String> buildEquivalentCommonBySnake() {
        var map = new LinkedHashMap<String, String>(EQUIVALENT_COMMON.size());
        for (var entry : EQUIVALENT_COMMON.entrySet()) {
            map.put(MaterialPrefix.camelToSnake(entry.getKey()), entry.getValue());
        }
        return Map.copyOf(map);
    }

    /** Canonical common tag group for a material prefix (including export-only broad groups), or null. */
    public static String commonGroup(String prefix) {
        return COMMON.get(prefix);
    }

    /** 1:1 equivalent common tag group safe to import into GT tags/ingredients, or null. */
    public static String equivalentCommonGroup(String prefix) {
        return EQUIVALENT_COMMON.get(prefix);
    }

    /**
     * Single authoritative recipe ingredient tag for a material form: 1:1 equivalent groups read
     * the pure consumer tag {@code gt6ce:crafting_inputs/<common>/<material>} (in-degree 0, uniting
     * {@code #gt6ce:}, {@code #forge:}, {@code #c:}, and non-colliding spelling aliases without
     * creating tag cycles); export-only broad groups and GT-only forms stay on
     * {@code gt6ce:<prefix_snake>/<material>}.
     */
    public static String canonicalRecipeTag(String prefix, String materialName) {
        String common = EQUIVALENT_COMMON.get(prefix);
        if (common == null) common = EQUIVALENT_COMMON_BY_SNAKE.get(prefix);
        if (common != null) return "gt6ce:crafting_inputs/" + common + "/" + materialName;
        var registered = PrefixRegistry.byName(prefix);
        String resolved = registered != null ? registered.getName() : prefix;
        return "gt6ce:" + MaterialPrefix.camelToSnake(resolved) + "/" + materialName;
    }

    /** Reverse lookup for 1:1 equivalent common tag groups only (excludes export-only broad groups). */
    public static String equivalentPrefixForCommonGroup(String group) {
        for (var entry : EQUIVALENT_COMMON.entrySet()) if (entry.getValue().equals(group)) return entry.getKey();
        return null;
    }

    /** Reverse lookup used when reading a common tag group back into a prefix identity. */
    public static String prefixForCommonGroup(String group) {
        for (var entry : COMMON.entrySet()) if (entry.getValue().equals(group)) return entry.getKey();
        return null;
    }

    /** Check the canonical Forge form tag and non-colliding alternate material spellings. */
    public static boolean hasForgeTag(ItemStack candidate, String path) {
        var forms = pathForms(registeredSnapshot(), path);
        if (tagged(candidate, forms.path())) return true;
        return forms.alternate() != null && tagged(candidate, forms.alternate());
    }

    /**
     * Tags {@link #hasForgeTag(ItemStack, String)} may test for this form. The recipe lookup index
     * uses these as requirement keys; change this together with {@code hasForgeTag} and
     * {@link #matches(ItemStack, ItemStack)}.
     */
    public static void addTagKeys(Form form, Set<Object> out) {
        String path = equivalentTagPath(form);
        if (path == null) return;
        out.addAll(tagKeys(registeredSnapshot(), path));
    }

    private static TagForms pathForms(RegisteredNamesSnapshot snapshot, String path) {
        return snapshot.pathTags()
                .computeIfAbsent(
                        path,
                        p -> new TagForms(
                                p, MaterialTagAliases.nonCollidingAlternatePath(p, snapshot.names()::contains)));
    }

    /** Forge and common tags of the canonical path, then of its non-colliding alternate spelling. */
    private static List<TagKey<Item>> tagKeys(RegisteredNamesSnapshot snapshot, String path) {
        return snapshot.tagKeys().computeIfAbsent(path, p -> {
            var forms = pathForms(snapshot, p);
            var keys = new ArrayList<TagKey<Item>>(4);
            addTagKeys(keys, forms.path());
            if (forms.alternate() != null) addTagKeys(keys, forms.alternate());
            return List.copyOf(keys);
        });
    }

    private static void addTagKeys(List<TagKey<Item>> out, String path) {
        out.add(forgeTag(path));
        out.add(commonTag(path));
    }

    private static TagKey<Item> forgeTag(String path) {
        return FORGE_TAGS.computeIfAbsent(
                path, p -> ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", p)));
    }

    private static TagKey<Item> commonTag(String path) {
        return COMMON_TAGS.computeIfAbsent(path, p -> ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", p)));
    }

    /** The tag pack mirrors every {@code forge:} form tag into the {@code c:} namespace on both nodes. */
    private static boolean tagged(ItemStack candidate, String path) {
        return candidate.is(forgeTag(path)) || candidate.is(commonTag(path));
    }
    /** Modern vanilla raw metals have their own recipes, not GT6 oreRaw substitutions. */
    private static boolean vanillaRaw(ItemStack stack) {
        var item = stack.getItem();
        return item == net.minecraft.world.item.Items.RAW_COPPER
                || item == net.minecraft.world.item.Items.RAW_IRON
                || item == net.minecraft.world.item.Items.RAW_GOLD
                || item == net.minecraft.world.item.Items.RAW_COPPER_BLOCK
                || item == net.minecraft.world.item.Items.RAW_IRON_BLOCK
                || item == net.minecraft.world.item.Items.RAW_GOLD_BLOCK;
    }
    /** Every accepting branch here must have a matching key in {@code RecipeInputs.requireKeys}. */
    public static boolean matches(ItemStack required, ItemStack available) {
        // Common raw_materials tags do not erase the distinct ore/raw and block quantities.
        if (required.getItem() != available.getItem() && (vanillaRaw(required) || vanillaRaw(available))) return false;
        if (StackData.hasAnyData(required)
                || StackData.hasAnyData(available)
                || required.isDamaged()
                || available.isDamaged()) return false;
        var canonicalRequired = MaterialUnification.canonical(required);
        var canonicalAvailable = MaterialUnification.canonical(available);
        if (canonicalRequired.getItem() == canonicalAvailable.getItem()
                && (canonicalRequired.getItem() != required.getItem()
                        || canonicalAvailable.getItem() != available.getItem())) return true;
        var expected = form(required);
        if (expected == null) return false;
        var actual = form(available);
        if (actual != null) {
            if (expected.prefix() == actual.prefix() && expected.material() == actual.material()) return true;
            // A secondary registration makes one vanilla item supply more than one form.
            var id = BuiltInRegistries.ITEM.getKey(available.getItem());
            return id.getNamespace().equals("minecraft")
                    && VanillaUnificationDefinitions.extraPrefixes(id.getPath()).contains(expected.prefix())
                    && expected.material() == actual.material();
        }
        String path = equivalentTagPath(expected);
        return path != null && hasForgeTag(available, path);
    }
}
