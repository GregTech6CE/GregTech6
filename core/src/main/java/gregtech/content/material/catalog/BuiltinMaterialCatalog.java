package gregtech.content.material.catalog;

import gregtech.api.material.MaterialProperty;
import gregtech.engine.material.MaterialDefinition;
import gregtech.engine.material.MaterialDefinition.Declaration;
import gregtech.engine.recipe.data.JsonMaps;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Bundled startup declarations only. Reading the catalog must not install any registry objects. */
public final class BuiltinMaterialCatalog {
    static final Set<String> CATEGORIES = Set.of("elements", "compounds", "ores", "stones", "woods", "special");
    static final Pattern MATERIAL_PATH =
            Pattern.compile("(?:" + String.join("|", CATEGORIES) + ")/[a-z][a-z0-9_]*[.]json");

    private BuiltinMaterialCatalog() {}

    public static List<Declaration> load() {
        return load(BuiltinMaterialCatalog::resource);
    }

    private static Map<String, Object> resource(String path) {
        try (var stream = BuiltinMaterialCatalog.class.getResourceAsStream("/gt6ce/materials/" + path)) {
            if (stream == null) throw new IllegalArgumentException("missing resource");
            var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(stream.readAllBytes()));
            return JsonMaps.object(text.toString());
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot read UTF-8 resource", e);
        }
    }

    static List<Declaration> load(Function<String, Map<String, Object>> read) {
        var declarations = new ArrayList<Declaration>();
        for (String path : decode(read, "index.json", BuiltinMaterialCatalog::index)) {
            declarations.add(decode(read, path, MaterialDeclarationDecoder::material));
        }
        declarations.addAll(decode(read, "groups.json", BuiltinMaterialCatalog::groups));
        return List.copyOf(declarations);
    }

    private static <T> T decode(
            Function<String, Map<String, Object>> read, String path, Function<Map<String, Object>, T> decoder) {
        Map<String, Object> input = null;
        try {
            input = read.apply(path);
            return decoder.apply(input);
        } catch (RuntimeException e) {
            String name = input != null && input.get("name") instanceof String key ? " (" + key + ")" : "";
            throw new IllegalArgumentException(path + name + ": " + e.getMessage(), e);
        }
    }

    private static List<String> index(Map<String, Object> input) {
        var fields = new CatalogFields(input, "");
        if (fields.integer("version") != 1) throw new IllegalArgumentException("version: expected 1");
        List<String> paths = fields.strings("materials");
        if (paths.isEmpty()) throw new IllegalArgumentException("materials: empty index");
        var seen = new HashSet<String>();
        for (int i = 0; i < paths.size(); i++) {
            String path = paths.get(i);
            if (!MATERIAL_PATH.matcher(path).matches())
                throw new IllegalArgumentException("materials[" + i + "]: invalid path " + path);
            if (!seen.add(path)) throw new IllegalArgumentException("materials[" + i + "]: duplicate path " + path);
        }
        return paths;
    }

    private static List<Declaration> groups(Map<String, Object> input) {
        var groups = new LinkedHashMap<String, Group>();
        input.forEach((name, value) -> {
            if (!name.matches("[A-Za-z][A-Za-z0-9_/]*"))
                throw new IllegalArgumentException("invalid group name: " + name);
            groups.put(name, Group.read(name, value));
        });
        var result = new ArrayList<Declaration>();
        groups.forEach((name, group) -> result.add(group.declaration(name, groups)));
        return result;
    }

    // A missing membersFrom marks a base group, distinct from an explicitly empty list.
    private record Group(String displayName, String memberPath, List<String> members, List<String> membersFrom) {
        static Group read(String name, Object value) {
            if (value instanceof List<?>) return new Group(name, name, CatalogFields.strings(value, name), null);
            var fields = CatalogFields.object(value, name);
            var sources = fields.optional("membersFrom");
            return new Group(
                    fields.string("displayName", name),
                    fields.path("members"),
                    fields.strings("members"),
                    sources == null ? null : CatalogFields.strings(sources, name + ".membersFrom"));
        }

        Declaration declaration(String name, Map<String, Group> groups) {
            var expanded = new LinkedHashSet<String>();
            if (membersFrom != null) {
                var seen = new HashSet<String>();
                for (int i = 0; i < membersFrom.size(); i++) {
                    String source = membersFrom.get(i);
                    String path = name + ".membersFrom[" + i + "]";
                    Group base = groups.get(source);
                    if (base == null) throw new IllegalArgumentException(path + ": unknown group " + source);
                    if (!seen.add(source)) throw new IllegalArgumentException(path + ": duplicate source " + source);
                    if (base.membersFrom != null)
                        throw new IllegalArgumentException(path + ": " + source + " itself has membersFrom");
                    for (String member : base.members) {
                        if (!expanded.add(member))
                            throw new IllegalArgumentException(path + ": duplicate member " + member);
                    }
                }
            }
            for (int i = 0; i < members.size(); i++) {
                if (!expanded.add(members.get(i)))
                    throw new IllegalArgumentException(memberPath + "[" + i + "]: duplicate member " + members.get(i));
            }
            return MaterialDefinition.builder(-1, name)
                    .group()
                    .displayName(displayName)
                    .localName(displayName)
                    .texture(null)
                    .properties(MaterialProperty.HIDDEN)
                    .members(expanded.toArray(String[]::new))
                    .build();
        }
    }
}
