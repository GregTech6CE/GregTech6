package gregtech.engine.material;

import gregtech.api.material.*;
import gregtech.bridge.stack.StackData;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.prefix.PrefixRegistry;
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
        return formOf(ItemMaterialRegistry.get(stack).orElse(null));
    }

    /**
     * Resolves a pure single-component form ({@link #form(ItemStack)}) or a genuine composite
     * {@link MaterialFormItem} ({@link MaterialChemistry#hasCompositeComponents}) whose effective
     * composition matches its prefix's declared components.
     *
     * <p>Composite prefixes never fall through to single-component matching, so a truncated or
     * spoofed composite item cannot bypass its secondary-component check.</p>
     */
    public static Form formOrComposite(ItemStack stack) {
        var data = ItemMaterialRegistry.get(stack).orElse(null);
        if (data == null || data.prefix() == null) return null;
        if (MaterialChemistry.hasCompositeComponents(data.prefix())) {
            var materialItem = stack.getItem() instanceof MaterialFormItem item ? item : null;
            return MaterialChemistry.matchesCompositeForm(data, materialItem)
                    ? new Form(data.prefix(), data.material().resolve())
                    : null;
        }
        return formOf(data);
    }

    /** Generated packs must not import tag-derived compositions from the previous reload. */
    public static Form registeredForm(Item item) {
        if (item instanceof MaterialFormItem materialItem)
            return new Form(materialItem.getPrefix(), materialItem.getMaterial().resolve());
        return formOf(ItemMaterialRegistry.declared(item).orElse(null));
    }

    private static Form formOf(ItemComposition data) {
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

    public static String materialTagPath(String name) {
        return "material/" + name;
    }

    public static String craftingInputPath(String commonPath) {
        return "crafting_inputs/" + commonPath;
    }

    /** Client resources can load before common setup publishes the individual form bindings. */
    public static void forEachPossibleMaterialTag(java.util.function.Consumer<String> path) {
        for (String name : registeredSnapshot().names()) {
            path.accept(materialTagPath(name));
            for (String group : EQUIVALENT_COMMON.values()) path.accept(craftingInputPath(group + "/" + name));
        }
    }

    /** A registration phase change invalidates tag keys derived from the previous material names. */
    private record RegisteredNamesSnapshot(
            int materialCount,
            GTMaterialRegistry.RegistrationPhase phase,
            Set<String> names,
            Map<String, List<TagKey<Item>>> tagKeys) {}

    private static volatile RegisteredNamesSnapshot registeredSnapshot =
            new RegisteredNamesSnapshot(-1, null, Set.of(), Map.of());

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
                    count, phase, Set.copyOf(names), new java.util.concurrent.ConcurrentHashMap<>());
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
        if (common != null) return "gt6ce:" + craftingInputPath(common + "/" + materialName);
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

    /** Check both common namespaces and non-colliding alternate material spellings. */
    public static boolean hasForgeTag(ItemStack candidate, String path) {
        for (var tag : tagKeys(path)) if (candidate.is(tag)) return true;
        return false;
    }

    /** Recipe groups and lookup keys use the same tags as {@link #hasForgeTag(ItemStack, String)}. */
    public static void addTagKeys(Form form, Set<? super TagKey<Item>> out) {
        String path = equivalentTagPath(form);
        if (path != null) out.addAll(tagKeys(path));
    }

    /** Forge and common tags of the canonical path, then of its non-colliding alternate spelling. */
    private static List<TagKey<Item>> tagKeys(String path) {
        var snapshot = registeredSnapshot();
        return snapshot.tagKeys().computeIfAbsent(path, p -> {
            String alternate = MaterialTagAliases.nonCollidingAlternatePath(p, snapshot.names()::contains);
            var keys = new ArrayList<TagKey<Item>>(4);
            addTagKeys(keys, p);
            if (alternate != null) addTagKeys(keys, alternate);
            return List.copyOf(keys);
        });
    }

    private static void addTagKeys(List<TagKey<Item>> out, String path) {
        out.add(ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", path)));
        out.add(ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", path)));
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
