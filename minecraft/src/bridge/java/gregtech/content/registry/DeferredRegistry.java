package gregtech.content.registry;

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

    public <I extends T> Entry<T, I> register(String path, Supplier<? extends I> factory) {
        var holder = delegate.register(path, factory);
        return new Entry<>(ResourceKey.create(registryKey, holder.getId()), holder::get);
    }

    public void register(IEventBus bus) {
        delegate.register(bus);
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

        private Entry(ResourceKey<R> key, Supplier<T> delegate) {
            this.key = key;
            this.delegate = delegate;
        }

        @Override
        public T get() {
            return delegate.get();
        }

        public ResourceKey<R> key() {
            return key;
        }

        public ResourceLocation id() {
            return key.location();
        }
    }
}
