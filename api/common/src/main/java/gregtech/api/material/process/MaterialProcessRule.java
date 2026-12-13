package gregtech.api.material.process;

import gregtech.api.material.form.FormKey;
import java.util.Set;

/**
 * One process rule with an immutable form set. The process-specific value remains caller-owned and
 * is not deep-frozen; callers must treat it as immutable and must not mutate it after registration.
 * An empty form set means the rule is not form-specific.
 */
public record MaterialProcessRule<T>(Set<FormKey> forms, T value) {
    public MaterialProcessRule {
        forms = Set.copyOf(forms);
        java.util.Objects.requireNonNull(value, "value");
    }

    public static <T> MaterialProcessRule<T> anyForm(T value) {
        return new MaterialProcessRule<>(Set.of(), value);
    }
}
