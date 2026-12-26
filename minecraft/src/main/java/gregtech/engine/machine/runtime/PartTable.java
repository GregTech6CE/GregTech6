package gregtech.engine.machine.runtime;

import gregtech.api.platform.machine.MachineParts;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PartKey;
import gregtech.api.platform.machine.PortKey;
import gregtech.api.platform.machine.SidedPort;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;

final class PartTable implements MachineParts {
    private record Binding<T>(Class<?> type, T value) {}

    private final PartContext context;
    private final Map<String, Binding<Object>> parts = new LinkedHashMap<>();
    private final Map<String, Binding<SidedPort<?>>> ports = new HashMap<>();
    private String installing;
    private boolean sealed;

    PartTable(PartContext context) {
        this.context = context;
    }

    @Override
    public <P> P add(PartKey<P> key, Function<PartContext, P> create) {
        checkInstall(key.id(), key.type(), parts.get(key.id()));
        if (create == null) throw new IllegalStateException(error("missing factory for " + key));
        installing = key.id();
        try {
            Object part;
            try {
                part = create.apply(context);
            } catch (RuntimeException failure) {
                throw new IllegalStateException(
                        error("factory failed for " + key + ": " + failure.getMessage()), failure);
            }
            if (!key.type().isInstance(part)) throw invalidValue(key.id(), key.type(), part);
            if (part == context.owner() || parts.values().stream().anyMatch(entry -> entry.value == part))
                throw new IllegalStateException(error("reused instance for " + key));
            parts.put(key.id(), new Binding<>(key.type(), part));
            return key.type().cast(part);
        } finally {
            installing = null;
        }
    }

    @Override
    public <P> P require(PartKey<P> key) {
        return find(key).orElseThrow(() -> new IllegalStateException(error("missing dependency " + key)));
    }

    @Override
    public <P> Optional<P> find(PartKey<P> key) {
        var binding = parts.get(key.id());
        if (binding == null) return Optional.empty();
        checkType(key.id(), key.type(), binding);
        return Optional.of(key.type().cast(binding.value));
    }

    @Override
    public <A> void expose(PortKey<A> key, SidedPort<A> provider) {
        checkInstall(key.id(), key.type(), ports.get(key.id()));
        if (provider == null) throw new IllegalStateException(error("missing provider for " + key));
        ports.put(key.id(), new Binding<>(key.type(), provider));
    }

    @Nullable
    <A> A port(PortKey<A> key, @Nullable Direction face, boolean live) {
        var binding = ports.get(key.id());
        if (binding == null) return null;
        checkType(key.id(), key.type(), binding);
        if (!live) return null;
        Object view = binding.value.view(face);
        if (view != null && !key.type().isInstance(view)) throw invalidValue(key.id(), key.type(), view);
        return key.type().cast(view);
    }

    void seal() {
        if (installing != null) throw new IllegalStateException(error("cannot seal from a factory"));
        if (sealed) throw new IllegalStateException(error("recursive or failed seal"));
        sealed = true;
    }

    <T> Map<String, T> roles(Class<T> role) {
        Map<String, T> selected = new LinkedHashMap<>();
        parts.forEach((id, entry) -> {
            if (role.isInstance(entry.value)) selected.put(id, role.cast(entry.value));
        });
        return selected;
    }

    private void checkInstall(String id, Class<?> type, @Nullable Binding<?> previous) {
        if (sealed || installing != null)
            throw new IllegalStateException(error("cannot install " + id + " as " + type.getName()));
        if (previous != null) {
            checkType(id, type, previous);
            throw new IllegalStateException(error("duplicate " + id + " as " + type.getName()));
        }
    }

    private void checkType(String id, Class<?> expected, Binding<?> binding) {
        if (binding.type != expected)
            throw new IllegalStateException(
                    error(id + ": expected " + expected.getName() + ", registered " + binding.type.getName()));
    }

    private IllegalStateException invalidValue(String id, Class<?> expected, @Nullable Object value) {
        return new IllegalStateException(error(id + ": expected " + expected.getName() + ", got "
                + (value == null ? "null" : value.getClass().getName())));
    }

    private String error(String detail) {
        String phase = sealed ? "sealed" : installing == null ? "assembly" : "installing " + installing;
        return host() + " [" + phase + "] " + detail;
    }

    String host() {
        var owner = context.owner();
        var id = owner.getType() == null ? null : BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(owner.getType());
        return (id == null ? owner.getClass().getName() : id.toString()) + " at " + owner.getBlockPos();
    }
}
