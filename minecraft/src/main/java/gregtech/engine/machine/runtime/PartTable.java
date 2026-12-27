package gregtech.engine.machine.runtime;

import gregtech.api.platform.machine.MachineParts;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PartKey;
import gregtech.api.platform.machine.PortKey;
import gregtech.api.platform.machine.SidedPort;
import gregtech.api.platform.machine.StoredPart;
import gregtech.api.platform.machine.TrackedPart;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;

final class PartTable implements MachineParts {
    private record Port(Class<?> type, SidedPort<?> provider) {}

    private final PartContext context;
    private Map<String, Object> parts = Map.of();
    private Map<String, Port> ports = Map.of();
    private String installing;
    private boolean sealed;

    PartTable(PartContext context) {
        this.context = context;
    }

    @Override
    public <P> P add(PartKey<P> key, Function<PartContext, P> create) {
        checkInstall(key.id(), parts);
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
            if (!(part instanceof StoredPart || part instanceof TrackedPart))
                throw new IllegalStateException(error("no storage or tracking section for " + key));
            if (part == context.owner() || parts.values().stream().anyMatch(previous -> previous == part))
                throw new IllegalStateException(error("reused instance for " + key));
            if (parts.isEmpty()) parts = new LinkedHashMap<>();
            parts.put(key.id(), part);
            return key.type().cast(part);
        } finally {
            installing = null;
        }
    }

    @Override
    public <A> void expose(PortKey<A> key, SidedPort<A> provider) {
        checkInstall(key.id(), ports);
        if (provider == null) throw new IllegalStateException(error("missing provider for " + key));
        if (ports.isEmpty()) ports = new HashMap<>();
        ports.put(key.id(), new Port(key.type(), provider));
    }

    @Nullable
    <A> A port(PortKey<A> key, @Nullable Direction face) {
        var binding = ports.get(key.id());
        if (binding == null) return null;
        if (binding.type != key.type())
            throw new IllegalStateException(error(key + ": registered " + binding.type.getName()));
        if (!context.canRead()) return null;
        Object view = binding.provider.view(face);
        if (view == null) return null;
        if (!key.type().isInstance(view)) throw invalidValue(key.id(), key.type(), view);
        // A provider may call out to the world and lose its host.
        return context.canRead() ? key.type().cast(view) : null;
    }

    Map<String, Object> seal() {
        if (installing != null) throw new IllegalStateException(error("cannot seal from a factory"));
        if (sealed) throw new IllegalStateException(error("recursive or failed seal"));
        sealed = true;
        var sections = parts;
        parts = Map.of();
        return sections;
    }

    private void checkInstall(String id, Map<String, ?> entries) {
        if (sealed || installing != null) throw new IllegalStateException(error("cannot install " + id));
        if (entries.containsKey(id)) throw new IllegalStateException(error("duplicate " + id));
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
