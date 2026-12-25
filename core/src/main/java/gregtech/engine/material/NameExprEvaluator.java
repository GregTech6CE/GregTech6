package gregtech.engine.material;

import java.util.Map;
import java.util.Objects;

/**
 * Pure-Java structural evaluator for {@link NameExpr} over raw language storage maps.
 *
 * <p>Reads exclusively from the supplied {@code storage} map and never re-interprets looked-up
 * translation values as keys, guaranteeing bounded O(tree size) termination with zero cycle risk.
 */
public final class NameExprEvaluator {
    private static final String MATERIAL_KEY_PREFIX = "material.gt6ce.";

    private NameExprEvaluator() {}

    /**
     * Evaluates {@code expr} against raw {@code storage}, returning {@code null} if a required
     * template or argument cannot be resolved.
     */
    public static String eval(NameExpr expr, Map<String, String> storage) {
        Objects.requireNonNull(expr, "expr");
        Objects.requireNonNull(storage, "storage");
        if (expr instanceof NameExpr.Key key) {
            String value = storage.get(key.key());
            return value != null ? value : key.fallback();
        }
        if (expr instanceof NameExpr.Material mat) {
            return evalMaterial(mat.matId(), mat.slot(), mat.fallback(), storage);
        }
        if (expr instanceof NameExpr.Format fmt) {
            return evalFormat(fmt.baseKey(), fmt.qualifier(), fmt.args(), storage);
        }
        if (expr instanceof NameExpr.Override override) {
            String direct = storage.get(override.key());
            return direct != null ? direct : eval(override.fallback(), storage);
        }
        throw new AssertionError(
                "Unhandled NameExpr variant: " + expr.getClass().getName());
    }

    private static String evalMaterial(String matId, String slot, String fallback, Map<String, String> storage) {
        String baseKey = MATERIAL_KEY_PREFIX + matId;
        if (slot != null && !slot.isEmpty()) {
            String slotted = storage.get(baseKey + "." + slot);
            if (slotted != null) return slotted;
        }
        String base = storage.get(baseKey);
        return base != null ? base : fallback;
    }

    private static String evalFormat(
            String baseKey, String qualifier, java.util.List<NameExpr> args, Map<String, String> storage) {
        String template = null;
        if (qualifier != null && !qualifier.isEmpty()) {
            template = storage.get(baseKey + "." + qualifier);
        }
        if (template == null) {
            template = storage.get(baseKey);
        }
        if (template == null) return null;

        int argCount = args.size();
        String[] evaluated = new String[argCount];
        for (int i = 0; i < argCount; i++) {
            String value = eval(args.get(i), storage);
            if (value == null) return null;
            evaluated[i] = value;
        }
        return substitute(template, evaluated);
    }

    /**
     * Single-pass substitution supporting {@code %%}, sequential {@code %s}, and 1-based positional
     * {@code %1$s}/{@code %2$s} placeholders without re-scanning substituted values.
     */
    static String substitute(String template, String[] args) {
        int len = template.length();
        int firstPercent = template.indexOf('%');
        if (firstPercent < 0) return template;

        StringBuilder out = new StringBuilder(len + 16);
        int nextSequential = 0;
        int i = 0;
        while (i < len) {
            char c = template.charAt(i);
            if (c != '%' || i + 1 >= len) {
                out.append(c);
                i++;
                continue;
            }
            char next = template.charAt(i + 1);
            if (next == '%') {
                out.append('%');
                i += 2;
            } else if (next == 's') {
                if (nextSequential < args.length) {
                    out.append(args[nextSequential++]);
                } else {
                    out.append("%s");
                }
                i += 2;
            } else if (next >= '1' && next <= '9') {
                int j = i + 1;
                int index = 0;
                while (j < len && template.charAt(j) >= '0' && template.charAt(j) <= '9') {
                    index = index * 10 + (template.charAt(j) - '0');
                    j++;
                    if (index > 1000) break;
                }
                if (j + 1 < len && template.charAt(j) == '$' && template.charAt(j + 1) == 's') {
                    if (index >= 1 && index <= args.length) {
                        out.append(args[index - 1]);
                    } else {
                        out.append(template, i, j + 2);
                    }
                    i = j + 2;
                } else {
                    out.append(c);
                    i++;
                }
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }
}
