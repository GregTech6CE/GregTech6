package gregtech.engine.addon;

import gregtech.api.addon.AddonFailures;
import gregtech.api.internal.AddonNames;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Discover all early services before running declarations in owner order, then domain order. */
public final class EarlyAddonContributors {
    private final ClassLoader loader;
    private final Map<String, List<Runnable>> callbacks = new TreeMap<>();

    public EarlyAddonContributors(ClassLoader loader) {
        this.loader = Objects.requireNonNull(loader);
    }

    public <T> void discover(Class<T> service, Function<T, String> owner, BiConsumer<String, T> collect) {
        var providers = new HashMap<String, Class<?>>();
        for (T provider : ServiceLoader.load(service, loader)) {
            String context =
                    service.getName() + " provider " + provider.getClass().getName();
            String id;
            try {
                id = AddonNames.requireAddonId(owner.apply(provider));
                if (Set.of("gt6ce", "gregtech6", "minecraft").contains(id))
                    throw new IllegalArgumentException("Addon mod ID is reserved: " + id);
            } catch (RuntimeException failure) {
                throw AddonFailures.of("Invalid addonId() for " + context + ": " + failure.getMessage(), failure);
            }
            var previous = providers.putIfAbsent(id, provider.getClass());
            if (previous != null)
                throw new IllegalStateException(
                        "Duplicate " + context + " for " + id + ", already provided by " + previous.getName());
            callbacks.computeIfAbsent(id, ignored -> new ArrayList<>()).add(() -> {
                try {
                    collect.accept(id, provider);
                } catch (RuntimeException failure) {
                    throw AddonFailures.of("Early declarations failed for " + id + " from " + context, failure);
                }
            });
        }
    }

    public void collect() {
        for (var group : callbacks.values()) group.forEach(Runnable::run);
        callbacks.clear();
    }
}
