package gregtech.engine.material;

import com.mojang.logging.LogUtils;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.OreHostStone;
import gregtech.content.data.MaterialGroups;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.ExternalMaterialForms;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Parses tag names once per generation. Consumers never rescan a rejected item's live tags. */
public final class ItemFormTags {
    private ItemFormTags() {}

    public record Import(Map<Item, FormIdentity> forms, Map<Item, List<FormIdentity.Key>> conflicts) {}

    private static class Names {
        static final Map<String, GTMaterial> MATERIALS = materialNames();
        static final Map<String, String> PREFIXES = prefixNames();
    }

    private static Map<String, GTMaterial> materialNames() {
        var names = new HashMap<String, GTMaterial>();
        for (var material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid()) continue;
            names.put(MaterialEquivalence.materialName(material), material.resolve());
            names.put(material.getName().toLowerCase(Locale.ROOT), material.resolve());
        }
        for (var material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid()) continue;
            var alternate = MaterialTagAliases.nonCollidingAlternate(
                    MaterialEquivalence.materialName(material), names::containsKey);
            if (alternate != null) names.putIfAbsent(alternate, material.resolve());
        }
        return Map.copyOf(names);
    }

    /** Every registered prefix can be queried. Only admitted() prefixes can be declared by a tag. */
    private static Map<String, String> prefixNames() {
        var prefixes = new HashMap<String, String>();
        for (var block : BlockPrefixRegistry.all()) {
            prefixes.put(block.getRegistryName(), block.getName());
            prefixes.put(MaterialPrefix.camelToSnake(block.getName()), block.getName());
        }
        for (var name : ItemMaterialForms.nativeAliases().keySet().stream()
                .map(FormIdentity.Key::prefix)
                .distinct()
                .toList()) {
            if (name.startsWith("wireGt") || name.startsWith("cableGt")) {
                var source = MaterialPrefix.camelToSnake(name);
                prefixes.put(source, name);
                prefixes.put(source.replace("_gt", "_"), name);
            } else if (FormIdentity.STANDARD_ORES.contains(name)) {
                prefixes.put(MaterialPrefix.camelToSnake(name), name);
            }
        }
        for (var prefix : PrefixRegistry.all()) {
            String source = PrefixRegistry.sourceName(prefix.getName());
            prefixes.put(prefix.getRegistryName(), source);
            prefixes.putIfAbsent(MaterialPrefix.camelToSnake(source), source);
        }
        return Map.copyOf(prefixes);
    }

    /** Tags cannot certify a composite base/shaft or name just one of its slots. */
    private static boolean admitted(MaterialPrefix prefix) {
        return !MaterialChemistry.hasCompositeComponents(prefix)
                && (ExternalMaterialForms.isCompositionForm(prefix.getName())
                        || prefix.getName().startsWith("toolHead")
                        || prefix == MaterialPrefix.rockGt
                        || prefix == MaterialPrefix.plateCurved
                        || prefix == MaterialPrefix.spring);
    }

    private static FormIdentity.Key parse(ResourceLocation tag) {
        String namespace = tag.getNamespace(), path = tag.getPath();
        if (!Set.of("gt6ce", "forge", "c").contains(namespace)) return null;
        int slash = path.lastIndexOf('/');
        if (slash < 0) return null;
        var material = Names.MATERIALS.get(path.substring(slash + 1));
        if (material == null) return null;
        String group = path.substring(0, slash);
        if (!namespace.equals("gt6ce")
                && (group.equals(ExternalMaterialForms.TAGGED_STORAGE_BLOCK_GROUP)
                        || group.equals(ExternalMaterialForms.TAGGED_CABLE_GROUP)))
            return new FormIdentity.Key(group, material.getName());
        var name = Names.PREFIXES.get(group);
        if (name == null) name = MaterialEquivalence.prefixForCommonGroup(group);
        if (name == null) return null;
        if (!name.equals(ExternalMaterialForms.TAGGED_ORE_FORM) && !name.equals("wireGt01")) {
            var prefix = PrefixRegistry.byName(name);
            if (prefix == null || !prefix.isValidFor(material)) return null;
        }
        return new FormIdentity.Key(name, material.getName());
    }

    static boolean admitted(FormIdentity.Key form) {
        return switch (form.prefix()) {
            case ExternalMaterialForms.TAGGED_ORE_FORM,
                    "wireGt01",
                    ExternalMaterialForms.TAGGED_STORAGE_BLOCK_GROUP,
                    ExternalMaterialForms.TAGGED_CABLE_GROUP -> true;
            default -> {
                var prefix = PrefixRegistry.byName(form.prefix());
                yield prefix != null && admitted(prefix);
            }
        };
    }

    public static List<FormIdentity.Key> candidates(Collection<FormIdentity.Key> parsed) {
        return parsed.stream().filter(ItemFormTags::admitted).distinct().toList();
    }

    /** Consumer tags are queries, not additional evidence when collecting a declaration. */
    private static FormIdentity.Key recipeForm(ResourceLocation tag) {
        if (!tag.getNamespace().equals("gt6ce")) return null;
        var path = tag.getPath();
        int slash = path.lastIndexOf('/');
        if (slash < 0) return null;
        var material = Names.MATERIALS.get(path.substring(slash + 1));
        if (material == null) return null;
        String group = path.substring(0, slash);
        String consumer = MaterialEquivalence.craftingInputPath("");
        String prefix = group.startsWith(consumer)
                ? MaterialEquivalence.equivalentPrefixForCommonGroup(group.substring(consumer.length()))
                : Names.PREFIXES.get(group);
        return prefix == null ? null : new FormIdentity.Key(prefix, material.getName());
    }

    static Predicate<ItemStack> recipeFilter(ResourceLocation tag) {
        var key = recipeForm(tag);
        if (key == null) return null;
        // MaterialTagPack deliberately publishes this family as a single full-dust crafting input.
        if (key.prefix().equals("dust") && key.material().equals("Clay")) {
            var clay = MaterialGroups.members(MaterialGroups.Clay);
            return stack -> {
                for (var form : ItemMaterialForms.forms(stack))
                    if (form.prefix() == MaterialPrefix.dust && clay.contains(form.material())) return true;
                return false;
            };
        }
        return stack -> ItemMaterialForms.matches(key, stack);
    }

    /** Host tags qualify an accepted ore; they never declare an ore by themselves. */
    private static OreHostStone oreHost(ItemStack stack) {
        OreHostStone host = null;
        for (var tag : stack.getTags().toList()) {
            var id = tag.location();
            if (!id.getNamespace().equals("forge") && !id.getNamespace().equals("c")) continue;
            var next = switch (id.getPath()) {
                case "ores_in_ground/stone" -> OreHostStone.STONE;
                case "ores_in_ground/deepslate" -> OreHostStone.DEEPSLATE;
                case "ores_in_ground/netherrack" -> OreHostStone.NETHERRACK;
                default -> null;
            };
            if (next == null) continue;
            if (host != null && host != next) return null;
            host = next;
        }
        return host;
    }

    /** A set of spelling aliases is one candidate; equal weights do not make two roles interchangeable. */
    public static Import collect() {
        var forms = new IdentityHashMap<Item, FormIdentity>();
        var conflicts = new IdentityHashMap<Item, List<FormIdentity.Key>>();
        for (var item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR || ItemMaterialForms.origin(item) != null) continue;
            var id = BuiltInRegistries.ITEM.getKey(item);
            if (id.getNamespace().equals("minecraft") || id.getNamespace().equals("gt6ce")) continue;
            var parsed = new ArrayList<FormIdentity.Key>();
            var stack = new ItemStack(item);
            stack.getTags().forEach(tag -> {
                var form = parse(tag.location());
                if (form != null) parsed.add(form);
            });
            if (parsed.isEmpty()) continue;
            var candidates = candidates(parsed);
            if (candidates.isEmpty()) continue;
            if (candidates.size() != 1) {
                conflicts.put(item, List.copyOf(candidates));
                LogUtils.getLogger()
                        .warn("[gregtech] Ignoring ambiguous external material tags for {}: {}", id, candidates);
                continue;
            }
            var form = candidates.get(0);
            var prefix = PrefixRegistry.byName(form.prefix());
            var material = GTMaterialRegistry.get(form.material());
            var host = form.prefix().equals(ExternalMaterialForms.TAGGED_ORE_FORM) ? oreHost(stack) : null;
            if (host != null) {
                forms.put(
                        item,
                        FormIdentity.ore(
                                form.prefix(), material, null, host.id(), GTMaterialRegistry.get(host.materialName())));
            } else {
                forms.put(
                        item,
                        prefix == null
                                ? FormIdentity.named(form.prefix(), material, Map.of())
                                : FormIdentity.item(prefix, material));
            }
        }
        return new Import(Map.copyOf(forms), Map.copyOf(conflicts));
    }
}
