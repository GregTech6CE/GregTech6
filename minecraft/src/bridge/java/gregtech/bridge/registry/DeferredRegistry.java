package gregtech.bridge.registry;

import gregtech.bridge.platform.ModBus;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
*///?} else {
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
//?}

/**
 * Loader-neutral wrapper over {@link DeferredRegister} for shared registries that do not expose raw
 * deferred-register internals to node code.
 */
public final class DeferredRegistry<T> {
    private final ResourceKey<? extends Registry<T>> registryKey;
    private final DeferredRegister<T> delegate;

    private DeferredRegistry(ResourceKey<? extends Registry<T>> registryKey, DeferredRegister<T> delegate) {
        this.registryKey = registryKey;
        this.delegate = delegate;
    }

    public static <T> DeferredRegistry<T> create(ResourceKey<? extends Registry<T>> key, String namespace) {
        return new DeferredRegistry<>(key, DeferredRegister.create(key, namespace));
    }

    static <T> DeferredRegistry<T> wrap(ResourceKey<? extends Registry<T>> key, DeferredRegister<T> delegate) {
        return new DeferredRegistry<>(key, delegate);
    }

    public <I extends T> Entry<T, I> register(String path, Supplier<? extends I> factory) {
        var holder = delegate.register(path, factory);
//? if >=1.21.1 {
        /*return new Entry<>(ResourceKey.create(registryKey, holder.getId()), holder::get, holder::isBound);
*///?} else {
        return new Entry<>(ResourceKey.create(registryKey, holder.getId()), holder::get, holder::isPresent);
//?}
    }

    public Collection<Entry<T, ? extends T>> entries() {
        List<Entry<T, ? extends T>> entries = new ArrayList<>();
        for (var holder : delegate.getEntries()) {
//? if >=1.21.1 {
            /*entries.add(new Entry<T, T>(ResourceKey.create(registryKey, holder.getId()), holder::get, holder::isBound));
*///?} else {
            entries.add(new Entry<T, T>(ResourceKey.create(registryKey, holder.getId()), holder::get, holder::isPresent));
//?}
        }
        return Collections.unmodifiableList(entries);
    }

    public void register(IEventBus bus) {
        delegate.register(bus);
    }

    public void register(ModBus bus) {
        delegate.register(bus.raw());
    }

    public static Binder binder(IEventBus bus) {
        return registry -> registry.register(bus);
    }

    @FunctionalInterface
    public interface Binder {
        void register(DeferredRegistry<?> registry);
    }

    public static final class Entry<R, T extends R> implements Supplier<T> {
        private final ResourceKey<R> key;
        private final Supplier<T> delegate;
        private final BooleanSupplier present;

        private Entry(ResourceKey<R> key, Supplier<T> delegate, BooleanSupplier present) {
            this.key = key;
            this.delegate = delegate;
            this.present = present;
        }

        @Override
        public T get() {
            return delegate.get();
        }

        public boolean isPresent() {
            return present.getAsBoolean();
        }

        public ResourceKey<R> key() {
            return key;
        }

        public ResourceLocation id() {
            return key.location();
        }
    }
}
