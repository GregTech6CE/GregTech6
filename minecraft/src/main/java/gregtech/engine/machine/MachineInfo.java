package gregtech.engine.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;

/**
 * Ordered inspection rows. Share the definition, not a machine or its rendered text.
 * Supply only the observations needed at the call site; readers must not advance the machine.
 */
@FunctionalInterface
public interface MachineInfo<S> {
    void emit(S state, Consumer<Component> output);

    static <S> Builder<S> builder() {
        return new Builder<>();
    }

    final class Builder<S> {
        private final List<MachineInfo<S>> rows = new ArrayList<>();

        private Builder() {}

        public Builder<S> line(Function<S, Component> text) {
            return lineWhen(state -> true, text);
        }

        public Builder<S> lineWhen(Predicate<S> visible, Function<S, Component> text) {
            Objects.requireNonNull(visible);
            Objects.requireNonNull(text);
            rows.add((state, output) -> {
                if (visible.test(state)) output.accept(Objects.requireNonNull(text.apply(state)));
            });
            return this;
        }

        /** Render a reusable group in place, selecting its input once per inspection. */
        public <T> Builder<S> include(Function<S, T> select, MachineInfo<T> group) {
            Objects.requireNonNull(select);
            Objects.requireNonNull(group);
            rows.add((state, output) -> group.emit(select.apply(state), output));
            return this;
        }

        public MachineInfo<S> build() {
            var snapshot = List.copyOf(rows);
            return (state, output) -> {
                for (var row : snapshot) row.emit(state, output);
            };
        }
    }
}
