package gregtech.engine.material.form;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/** Resolves all declarations for one item together. An exclusion or conflict shadows lower levels. */
public final class FormResolution {
    private FormResolution() {}

    public enum Priority {
        TAG_DISCOVERY,
        UNIFICATION,
        PACK_OVERRIDE,
        EXPLICIT
    }

    public record Declaration<T>(Priority priority, String source, Optional<T> binding) {
        public Declaration {
            Objects.requireNonNull(priority);
            Objects.requireNonNull(source);
            Objects.requireNonNull(binding);
            if (binding.isEmpty() && priority != Priority.PACK_OVERRIDE)
                throw new IllegalArgumentException("Only packs can exclude an item: " + source);
        }
    }

    public record Result<T>(Optional<T> binding, List<String> sources, boolean conflict) {}

    public static <T> Result<T> resolve(Collection<Declaration<T>> declarations) {
        return resolve(declarations, Function.identity());
    }

    /** Metadata such as the contributor type is not part of a declaration's identity. */
    public static <T> Result<T> resolve(Collection<Declaration<T>> declarations, Function<T, ?> identity) {
        var priority = declarations.stream()
                .map(Declaration::priority)
                .max(Comparator.naturalOrder())
                .orElseThrow();
        var winners = declarations.stream().filter(d -> d.priority == priority).toList();
        var sources =
                winners.stream().map(Declaration::source).distinct().sorted().toList();
        var value = winners.get(0).binding;
        var key = value.map(identity);
        boolean conflict = winners.stream().anyMatch(d -> !key.equals(d.binding.map(identity)));
        if (conflict && (priority == Priority.EXPLICIT || priority == Priority.UNIFICATION))
            throw new IllegalStateException("Conflicting " + priority + " forms from " + sources);
        return new Result<>(conflict ? Optional.empty() : value, sources, conflict);
    }
}
