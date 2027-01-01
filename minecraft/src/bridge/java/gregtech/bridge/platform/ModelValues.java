package gregtech.bridge.platform;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
*///?} else {
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
//?}

/**
 * Loader-neutral, server-safe facade over Forge/NeoForge {@code ModelData} and {@code ModelProperty}.
 *
 * <p>Public signatures expose only {@link ModelValues}, {@link Key}, and {@link Builder}; the underlying
 * loader {@code ModelData} is bridged via {@link #fromRaw(Object)} and {@link #raw()} exclusively by
 * thin base classes ({@code GTBlockEntity}, {@code GTBakedModel}, {@code GTBakedModelWrapper}).</p>
 */
public final class ModelValues {
    public static final ModelValues EMPTY = new ModelValues(ModelData.EMPTY);

    private final ModelData data;

    private ModelValues(ModelData data) {
        this.data = data;
    }

    public static <T> Key<T> key() {
        return new Key<>(new ModelProperty<>());
    }

    public static Builder builder() {
        return new Builder(ModelData.builder());
    }

    public static ModelValues of(BlockEntity blockEntity) {
        return fromRaw(blockEntity.getModelData());
    }

    @Nullable
    public static <T> T get(BlockEntity blockEntity, Key<T> key) {
        return blockEntity.getModelData().get(key.property);
    }

    public static boolean has(BlockEntity blockEntity, Key<?> key) {
        return blockEntity.getModelData().has(key.property);
    }

    /** Queries loader {@code ModelData} at {@code pos}, safe on chunk-meshing worker slices (e.g. Sodium). */
    @Nullable
    public static <T> T get(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos, Key<T> key) {
        if (level == null || pos == null) return null;
//? if >=1.21.1 {
        /*return level.getModelData(pos).get(key.property);
*///?} else {
        var manager = level.getModelDataManager();
        if (manager == null) return null;
        ModelData at = manager.getAt(pos);
        return at == null ? null : at.get(key.property);
//?}
    }

    public static ModelValues fromRaw(@Nullable Object raw) {
        if (raw instanceof ModelData md) {
            return md == ModelData.EMPTY ? EMPTY : new ModelValues(md);
        }
        return EMPTY;
    }

    public Object raw() {
        return data;
    }

    @Nullable
    public <T> T get(Key<T> key) {
        return data.get(key.property);
    }

    public boolean has(Key<?> key) {
        return data.has(key.property);
    }

    public static final class Key<T> {
        private final ModelProperty<T> property;

        private Key(ModelProperty<T> property) {
            this.property = property;
        }
    }

    public static final class Builder {
        private final ModelData.Builder delegate;

        private Builder(ModelData.Builder delegate) {
            this.delegate = delegate;
        }

        public <T> Builder with(Key<T> key, @Nullable T value) {
            delegate.with(key.property, value);
            return this;
        }

        public ModelValues build() {
            ModelData built = delegate.build();
            return built == ModelData.EMPTY ? EMPTY : new ModelValues(built);
        }
    }
}
