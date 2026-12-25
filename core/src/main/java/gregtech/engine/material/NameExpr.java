package gregtech.engine.material;

import java.util.List;
import java.util.Objects;

/**
 * Immutable finite syntax tree for multilingual material and form names.
 *
 * <p>Evaluated strictly by structural recursion against a raw {@code Map<String, String>} language
 * storage ({@link NameExprEvaluator}) with no runtime re-parsing of translation values as keys.
 */
public sealed interface NameExpr permits NameExpr.Key, NameExpr.Material, NameExpr.Format, NameExpr.Override {

    /** Plain translation key lookup with an optional literal fallback when absent from storage. */
    record Key(String key, String fallback) implements NameExpr {
        public Key {
            Objects.requireNonNull(key, "key");
        }

        public Key(String key) {
            this(key, null);
        }
    }

    /**
     * Material display-name lookup: tries {@code material.gt6ce.<matId>.<slot>} when {@code slot}
     * is non-null, then {@code material.gt6ce.<matId>}, then {@code fallback}.
     */
    record Material(String matId, String slot, String fallback) implements NameExpr {
        public Material {
            Objects.requireNonNull(matId, "matId");
        }

        public Material(String matId, String slot) {
            this(matId, slot, null);
        }
    }

    /**
     * Template format lookup: tries {@code baseKey + "." + qualifier} when {@code qualifier} is
     * non-null, then {@code baseKey}; substitutes evaluated {@code args} into {@code %s} and
     * positional {@code %1$s}/{@code %2$s} placeholders.
     */
    record Format(String baseKey, String qualifier, List<NameExpr> args) implements NameExpr {
        public Format {
            Objects.requireNonNull(baseKey, "baseKey");
            args = List.copyOf(Objects.requireNonNull(args, "args"));
        }

        public Format(String baseKey, String qualifier, NameExpr... args) {
            this(baseKey, qualifier, List.of(args));
        }

        public Format(String baseKey, NameExpr... args) {
            this(baseKey, null, List.of(args));
        }
    }

    /**
     * Explicit whole-name override lookup: returns {@code storage.get(key)} when present, otherwise
     * evaluates {@code fallback}.
     */
    record Override(String key, NameExpr fallback) implements NameExpr {
        public Override {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(fallback, "fallback");
        }
    }
}
