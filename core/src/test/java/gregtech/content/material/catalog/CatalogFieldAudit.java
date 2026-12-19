package gregtech.content.material.catalog;

import java.util.AbstractMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Each object tracks its own field lookups, including queries for absent optional fields. */
final class CatalogFieldAudit extends AbstractMap<String, Object> {
    private final Map<String, Object> fields = new LinkedHashMap<>();
    private final Set<String> read = new HashSet<>();

    CatalogFieldAudit(Map<?, ?> input) {
        input.forEach((key, value) -> fields.put((String) key, wrap(value)));
    }

    private static Object wrap(Object value) {
        if (value instanceof Map<?, ?> object) return new CatalogFieldAudit(object);
        if (value instanceof List<?> list)
            return list.stream().map(CatalogFieldAudit::wrap).toList();
        return value;
    }

    @Override
    public Set<Entry<String, Object>> entrySet() {
        return fields.entrySet();
    }

    @Override
    public Object get(Object key) {
        if (key instanceof String name) read.add(name);
        return fields.get(key);
    }

    @Override
    public boolean containsKey(Object key) {
        if (key instanceof String name) read.add(name);
        return fields.containsKey(key);
    }

    void check(String file) {
        if (file.equals("groups.json")) {
            // Group names are dynamic. Only their values have a fixed vocabulary.
            fields.forEach((name, value) -> checkValue(value, file + ": " + name));
        } else {
            String owner = fields.get("name") instanceof String name ? " (" + name + ")" : "";
            checkFields(file + owner + ": ");
        }
    }

    private void checkFields(String prefix) {
        for (var key : fields.keySet()) {
            if (!read.contains(key)) {
                var near = read.stream().filter(field -> similar(key, field)).toList();
                String hint = near.size() == 1 ? "; did you mean " + near.get(0) + "?" : "";
                throw new IllegalArgumentException(prefix + key + ": unknown field" + hint);
            }
        }
        fields.forEach((key, value) -> checkValue(value, prefix + key));
    }

    private static void checkValue(Object value, String path) {
        if (value instanceof CatalogFieldAudit object) object.checkFields(path + ".");
        if (value instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) checkValue(list.get(i), path + "[" + i + "]");
        }
    }

    // One insertion, deletion, substitution or adjacent transposition.
    private static boolean similar(String a, String b) {
        if (a.length() < b.length()) return similar(b, a);
        if (a.length() > b.length() + 1) return false;
        int i = 0;
        while (i < b.length() && a.charAt(i) == b.charAt(i)) i++;
        if (a.length() > b.length()) return a.substring(i + 1).equals(b.substring(i));
        if (i == b.length() || a.substring(i + 1).equals(b.substring(i + 1))) return true;
        return a.charAt(i) == b.charAt(i + 1)
                && b.charAt(i) == a.charAt(i + 1)
                && a.substring(i + 2).equals(b.substring(i + 2));
    }
}
