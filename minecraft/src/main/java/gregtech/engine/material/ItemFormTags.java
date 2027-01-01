package gregtech.engine.material;

import com.mojang.logging.LogUtils;
import gregtech.api.material.GTMaterial;
import gregtech.content.material.ExternalMaterialForms;
import gregtech.engine.material.form.FormResolution;
import gregtech.engine.material.form.FormResolution.Declaration;
import gregtech.engine.material.form.FormResolution.Priority;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Parses tag names once per generation. Consumers never rescan a rejected item's live tags. */
public final class ItemFormTags {
    private ItemFormTags() {}

    public record Import(
            Map<Item, FormIdentity> forms,
            Map<Item, List<FormIdentity.Key>> conflicts,
            Map<Item, GTMaterial> storageBlocks) {
        public Import(Map<Item, FormIdentity> forms, Map<Item, List<FormIdentity.Key>> conflicts) {
            this(forms, conflicts, Map.of());
        }
    }

    private static class Names {
        static final Map<String, GTMaterial> MATERIALS = materialNames();
    }

    private static Map<String, GTMaterial> materialNames() {
        var names = new HashMap<String, GTMaterial>();
        for (var material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid()) continue;
            names.put(MaterialTagNames.materialName(material), material.resolve());
            names.put(material.getName().toLowerCase(Locale.ROOT), material.resolve());
        }
        for (var material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid()) continue;
            var alternate = MaterialTagAliases.nonCollidingAlternate(
                    MaterialTagNames.materialName(material), names::containsKey);
            if (alternate != null) names.putIfAbsent(alternate, material.resolve());
        }
        return Map.copyOf(names);
    }

    public static String discover(String namespace, String group) {
        if (!namespace.equals("c") && !namespace.equals("forge")) return null;
        return MaterialTagNames.equivalentPrefixForCommonGroup(group);
    }

    /** Only unclaimed items participate. Storage tags are hints for a separate recipe proof. */
    public static Import collect() {
        var forms = new IdentityHashMap<Item, FormIdentity>();
        var conflicts = new IdentityHashMap<Item, List<FormIdentity.Key>>();
        var storage = new IdentityHashMap<Item, GTMaterial>();
        var overrides = PackFormOverrides.current();
        for (var item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR || ItemMaterialForms.registeredOrigin(item) != null || overrides.containsKey(item))
                continue;
            var declarations = new ArrayList<Declaration<FormIdentity>>();
            var blocks = new HashSet<GTMaterial>();
            new ItemStack(item).getTags().forEach(key -> {
                var tag = key.location();
                var path = tag.getPath();
                int slash = path.lastIndexOf('/');
                if (slash < 1) return;
                var material = Names.MATERIALS.get(path.substring(slash + 1));
                if (material == null) return;
                String group = path.substring(0, slash);
                var namespace = tag.getNamespace();
                if ((namespace.equals("c") || namespace.equals("forge"))
                        && group.equals(ExternalMaterialForms.TAGGED_STORAGE_BLOCK_GROUP)) {
                    blocks.add(material);
                    return;
                }
                var name = discover(namespace, group);
                if (name == null) return;
                var prefix = PrefixRegistry.byName(name);
                if (prefix == null ? !name.equals("wireGt01") : !prefix.isValidFor(material)) return;
                var identity = prefix == null
                        ? FormIdentity.named(name, material, Map.of())
                        : FormIdentity.item(prefix, material);
                declarations.add(new Declaration<>(Priority.TAG_DISCOVERY, tag.toString(), Optional.of(identity)));
            });
            if (declarations.isEmpty()) {
                if (blocks.size() == 1) storage.put(item, blocks.iterator().next());
                continue;
            }
            var result = FormResolution.resolve(declarations);
            if (result.conflict()) {
                var candidates = declarations.stream()
                        .map(d -> d.binding().orElseThrow().key())
                        .distinct()
                        .sorted(Comparator.comparing(FormIdentity.Key::prefix)
                                .thenComparing(FormIdentity.Key::material))
                        .toList();
                conflicts.put(item, candidates);
                LogUtils.getLogger()
                        .warn(
                                "[gregtech] Ignoring ambiguous material tags for {}: {}",
                                BuiltInRegistries.ITEM.getKey(item),
                                result.sources());
            } else forms.put(item, result.binding().orElseThrow());
        }
        return new Import(Map.copyOf(forms), Map.copyOf(conflicts), Map.copyOf(storage));
    }
}
