package gregtech.content.material.catalog;

import gregtech.api.material.MaterialSentinels;
import gregtech.api.material.process.FuelRule;
import gregtech.api.material.process.MaterialTarget;
import gregtech.api.material.process.OreProcessingRule;
import gregtech.engine.material.MaterialDefinition.Declaration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Built-ins must stand on their own, without even the aliases available to the runtime linker. */
final class CatalogReferences {
    private final Set<String> materials = new HashSet<>();
    private final Map<String, List<String>> groups = new LinkedHashMap<>();

    private CatalogReferences() {}

    static void check(List<Declaration> declarations, List<String> paths, Map<String, Object> groupInput) {
        var catalog = new CatalogReferences();
        var names = new HashMap<String, String>();
        names.put(MaterialSentinels.INVALID.getName(), "reserved sentinel");
        names.put(MaterialSentinels.EMPTY.getName(), "reserved sentinel");
        var ids = new HashMap<Integer, String>();
        for (int i = 0; i < declarations.size(); i++) {
            var entry = declarations.get(i);
            String name = entry.name();
            if (entry.info().relations().group()) {
                unique(names, name, "groups.json: " + name);
                catalog.groups.put(name, entry.info().relations().members());
            } else {
                String source = paths.get(i) + " (" + name + "): ";
                unique(names, name, source + "name");
                unique(ids, entry.id(), source + "id");
                catalog.materials.add(name);
            }
        }
        for (int i = 0; i < paths.size(); i++) {
            var entry = declarations.get(i);
            String source = paths.get(i) + " (" + entry.name() + "): ";
            var aliases = entry.material().aliases();
            for (int j = 0; j < aliases.size(); j++) unique(names, aliases.get(j), source + "aliases[" + j + "]");
            catalog.checkMaterial(source, entry);
        }
        var complete = new HashSet<String>();
        for (var group : catalog.groups.keySet()) catalog.visit(group, groupInput, new HashSet<>(), complete);
    }

    private static <T> void unique(Map<T, String> index, T value, String source) {
        String previous = index.putIfAbsent(value, source);
        if (previous != null) throw new IllegalArgumentException(source + ": " + value + " conflicts with " + previous);
    }

    private void checkMaterial(String source, Declaration entry) {
        var parts = entry.info().composition().parts();
        for (int i = 0; i < parts.size(); i++) {
            String name = parts.get(i).material();
            String path = source + "composition.parts[" + i + "].material";
            if (name.equals(entry.name())) throw new IllegalArgumentException(path + ": self-reference " + name);
            requireMaterial(path, name);
        }
        String processes = source + "processes.";
        entry.info().processes().rules().forEach((key, rules) -> {
            for (var rule : rules) {
                if (rule.value() instanceof MaterialTarget target) {
                    requireMaterial(
                            processes + key.id().path() + ".material",
                            target.material().name());
                } else if (rule.value() instanceof FuelRule fuel) {
                    fuel.residue()
                            .ifPresent(target -> requireMaterial(
                                    processes + "fuel.residue.material",
                                    target.material().name()));
                } else if (rule.value() instanceof OreProcessingRule ore) {
                    for (int i = 0; i < ore.byproducts().size(); i++)
                        requireMaterial(
                                processes + "oreProcessing.byproducts[" + i + "]",
                                ore.byproducts().get(i).name());
                }
            }
        });
    }

    private void requireMaterial(String path, String name) {
        if (!materials.contains(name))
            throw new IllegalArgumentException(path + ": expected canonical built-in material, got " + name);
    }

    private void visit(String group, Map<String, Object> input, Set<String> active, Set<String> complete) {
        if (complete.contains(group)) return;
        active.add(group);
        for (String member : groups.get(group)) {
            if (materials.contains(member)) continue;
            if (!groups.containsKey(member) || active.contains(member)) {
                String reason = active.contains(member) ? "group cycle through " : "unknown group member ";
                throw new IllegalArgumentException(
                        "groups.json: " + memberPath(input, group, member) + ": " + reason + member);
            }
            visit(member, input, active, complete);
        }
        active.remove(group);
        complete.add(group);
    }

    // Report the actual input offset, not the offset after membersFrom expansion.
    private String memberPath(Map<String, Object> input, String group, String member) {
        if (input.get(group) instanceof List<?> list) return group + "[" + list.indexOf(member) + "]";
        var object = (Map<?, ?>) input.get(group);
        int index = ((List<?>) object.get("members")).indexOf(member);
        if (index >= 0) return group + ".members[" + index + "]";
        var sources = (List<?>) object.get("membersFrom");
        for (int i = 0; i < sources.size(); i++)
            if (groups.get(sources.get(i)).contains(member)) return group + ".membersFrom[" + i + "]";
        throw new AssertionError("No source for " + group + " member " + member);
    }
}
