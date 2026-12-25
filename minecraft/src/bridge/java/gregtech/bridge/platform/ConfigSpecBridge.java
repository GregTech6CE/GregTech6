package gregtech.bridge.platform;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.ModConfigSpec;
*///?} else {
import net.minecraftforge.common.ForgeConfigSpec;
//?}

/**
 * Loader-neutral facade over Forge {@code ForgeConfigSpec} and NeoForge {@code ModConfigSpec}.
 *
 * <p>All value accessors return their configured defaults when read before the loader attaches a
 * backing config file (for example during early registry construction or unit tests).</p>
 */
public final class ConfigSpecBridge {
    private ConfigSpecBridge() {}

    public static Builder createBuilder() {
//? if >=1.21.1 {
        /*return new Builder(new ModConfigSpec.Builder());
*///?} else {
        return new Builder(new ForgeConfigSpec.Builder());
//?}
    }

    /** Metadata extracted from a built configuration value specification. */
    public record EntryMetadata(@Nullable String comment, @Nullable Object defaultValue) {}

    public static final class Builder {
//? if >=1.21.1 {
        /*private final ModConfigSpec.Builder delegate;

        private Builder(ModConfigSpec.Builder delegate) {
            this.delegate = delegate;
        }
*///?} else {
        private final ForgeConfigSpec.Builder delegate;

        private Builder(ForgeConfigSpec.Builder delegate) {
            this.delegate = delegate;
        }
//?}

        public Builder comment(String... lines) {
            if (lines.length > 0) {
                delegate.comment(lines);
            }
            return this;
        }

        public Builder push(String path) {
            delegate.push(path);
            return this;
        }

        public Builder pop() {
            delegate.pop();
            return this;
        }

        public Builder worldRestart() {
            delegate.worldRestart();
            return this;
        }

        public Builder gameRestart() {
//? if >=1.21.1 {
            /*delegate.gameRestart();
*///?} else {
            delegate.worldRestart();
//?}
            return this;
        }

        public Builder translation(String key) {
            delegate.translation(key);
            return this;
        }

        public BooleanSupplier defineBoolean(String key, boolean defaultValue, String... comment) {
            if (comment.length > 0) {
                delegate.comment(comment);
            }
            var value = delegate.define(key, defaultValue);
            return () -> {
                // Configs are not yet loaded during registry construction and some tooling tasks.
                try {
                    return value.get();
                } catch (IllegalStateException notLoaded) {
                    return defaultValue;
                }
            };
        }

        public IntSupplier defineIntInRange(String key, int defaultValue, int min, int max, String... comment) {
            if (comment.length > 0) {
                delegate.comment(comment);
            }
            var value = delegate.defineInRange(key, defaultValue, min, max);
            return () -> {
                try {
                    return value.get();
                } catch (IllegalStateException notLoaded) {
                    return defaultValue;
                }
            };
        }

        public <E extends Enum<E>> Supplier<E> defineEnum(String key, E defaultValue, String... comment) {
            if (comment.length > 0) {
                delegate.comment(comment);
            }
            var value = delegate.defineEnum(key, defaultValue);
            return () -> {
                try {
                    return value.get();
                } catch (IllegalStateException notLoaded) {
                    return defaultValue;
                }
            };
        }

        @SuppressWarnings("deprecation")
        public Supplier<List<? extends String>> defineStringList(String key, String... comment) {
            if (comment.length > 0) {
                delegate.comment(comment);
            }
            var value = delegate.defineListAllowEmpty(
                    List.of(key.split("\\.")), List.<String>of(), entry -> entry instanceof String);
            return () -> {
                try {
                    return value.get();
                } catch (IllegalStateException notLoaded) {
                    return List.of();
                }
            };
        }

        public BuiltSpec build() {
            return new BuiltSpec(delegate.build());
        }
    }

    public static final class BuiltSpec {
//? if >=1.21.1 {
        /*private final ModConfigSpec spec;

        private BuiltSpec(ModConfigSpec spec) {
            this.spec = Objects.requireNonNull(spec, "spec");
        }

        public ModConfigSpec nativeSpec() {
            return spec;
        }

        public @Nullable EntryMetadata metadata(String dottedKey) {
            if (dottedKey == null || dottedKey.isEmpty()) {
                return null;
            }
            List<String> path = List.of(dottedKey.split("\\."));
            if (path.isEmpty()) {
                return null;
            }
            Object raw = spec.getSpec().get(path);
            if (raw instanceof ModConfigSpec.ValueSpec valueSpec) {
                return new EntryMetadata(valueSpec.getComment(), valueSpec.getDefault());
            }
            return null;
        }
*///?} else {
        private final ForgeConfigSpec spec;

        private BuiltSpec(ForgeConfigSpec spec) {
            this.spec = Objects.requireNonNull(spec, "spec");
        }

        public ForgeConfigSpec nativeSpec() {
            return spec;
        }

        public @Nullable EntryMetadata metadata(String dottedKey) {
            if (dottedKey == null || dottedKey.isEmpty()) {
                return null;
            }
            List<String> path = List.of(dottedKey.split("\\."));
            if (path.isEmpty()) {
                return null;
            }
            Object raw = spec.getSpec().get(path);
            if (raw instanceof ForgeConfigSpec.ValueSpec valueSpec) {
                return new EntryMetadata(valueSpec.getComment(), valueSpec.getDefault());
            }
            return null;
        }
//?}
    }
}
