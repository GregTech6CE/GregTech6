package gregtech.content.material.catalog;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Reads the original JSON object by key so field audits can observe even absent optional fields. */
record CatalogFields(Map<String, Object> values, String path) {
    @SuppressWarnings("unchecked")
    static CatalogFields object(Object value, String path) {
        if (!(value instanceof Map<?, ?> map)) throw invalid(path, "expected an object");
        return new CatalogFields((Map<String, Object>) map, path);
    }

    static IllegalArgumentException invalid(String path, String reason) {
        return new IllegalArgumentException(path + ": " + reason);
    }

    String path(String key) {
        return path.isEmpty() ? key : path + "." + key;
    }

    Object nullable(String key) {
        Object value = values.get(key);
        if (value == null && !values.containsKey(key)) throw invalid(path(key), "missing required field");
        return value;
    }

    Object optional(String key) {
        Object value = values.get(key);
        if (value == null && values.containsKey(key)) throw invalid(path(key), "unexpected null");
        return value;
    }

    Object required(String key) {
        Object value = optional(key);
        if (value == null) throw invalid(path(key), "missing required field");
        return value;
    }

    CatalogFields object(String key) {
        return object(required(key), path(key));
    }

    CatalogFields optionalObject(String key) {
        Object value = optional(key);
        return value == null ? null : object(value, path(key));
    }

    String string(String key) {
        return nonBlank(required(key), path(key));
    }

    String string(String key, String fallback) {
        Object value = optional(key);
        return value == null ? fallback : nonBlank(value, path(key));
    }

    private static String nonBlank(Object value, String path) {
        if (!(value instanceof String s) || s.isBlank()) throw invalid(path, "expected a nonblank string");
        return s;
    }

    @SuppressWarnings("unchecked")
    static List<String> strings(Object value, String path) {
        if (!(value instanceof List<?> list)) throw invalid(path, "expected an array");
        for (int i = 0; i < list.size(); i++) {
            if (!(list.get(i) instanceof String s) || s.isBlank())
                throw invalid(path + "[" + i + "]", "expected a nonblank string");
        }
        return (List<String>) list;
    }

    List<String> strings(String key) {
        return strings(required(key), path(key));
    }

    List<String> optionalStrings(String key) {
        Object value = optional(key);
        return value == null ? List.of() : strings(value, path(key));
    }

    List<String> distinctStrings(String key) {
        return distinct(key, strings(key));
    }

    List<String> optionalDistinctStrings(String key) {
        return distinct(key, optionalStrings(key));
    }

    private List<String> distinct(String key, List<String> list) {
        var seen = new HashSet<String>();
        for (int i = 0; i < list.size(); i++) {
            if (!seen.add(list.get(i))) throw invalid(path(key) + "[" + i + "]", "duplicate value " + list.get(i));
        }
        return list;
    }

    long integer(String key) {
        if (!(required(key) instanceof Long value)) throw invalid(path(key), "expected an integer");
        return value;
    }

    long atLeast(String key, long minimum) {
        long value = integer(key);
        if (value < minimum) throw invalid(path(key), "expected an integer >= " + minimum);
        return value;
    }

    int bounded(String key, int min, int max) {
        long value = integer(key);
        if (value < min || value > max) throw invalid(path(key), "expected an integer in " + min + ".." + max);
        return (int) value;
    }

    int bounded(String key, int min, int max, int fallback) {
        return optional(key) == null ? fallback : bounded(key, min, max);
    }

    float decimal(String key) {
        if (!(required(key) instanceof Number value)
                || Double.compare(value.doubleValue(), 0.0) < 0
                || !Float.isFinite(value.floatValue())) {
            throw invalid(path(key), "expected a nonnegative finite float, excluding negative zero");
        }
        return value.floatValue();
    }
}
