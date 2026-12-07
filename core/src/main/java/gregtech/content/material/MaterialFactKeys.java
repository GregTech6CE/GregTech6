package gregtech.content.material;

import gregtech.api.addon.material.*;
import gregtech.api.material.GTMaterial;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Typed material process keys for facts consumed by recipe families (retired in Wave 4). */
public final class MaterialFactKeys {
    private MaterialFactKeys() {}

    public static void put(
            Map<MaterialProcessKey<?>, List<MaterialProcessRule<?>>> rules,
            MaterialProcessKey<?> key,
            List<MaterialProcessRule<?>> values) {
        if (rules.putIfAbsent(key, List.copyOf(values)) != null)
            throw new IllegalArgumentException("Duplicate material process fact " + key.id());
    }

    public record Identity(int id, String name) {
        public Identity {
            java.util.Objects.requireNonNull(name, "name");
        }

        public boolean matches(int materialId, String canonicalName) {
            return id == materialId && name.equals(canonicalName);
        }
    }

    public static final MaterialProcessKey<GenerificationTarget> GENERIFICATION_TARGET =
            single("generification_target", GenerificationTarget.class);

    public record GenerificationTarget(int materialId) {
        public GenerificationTarget {
            if (materialId <= 0 || materialId >= 10_000)
                throw new IllegalArgumentException("Invalid generification target id: " + materialId);
        }
    }

    public static <T> Optional<T> value(GTMaterial material, MaterialProcessKey<T> key) {
        if (material == null || !material.isValid()) return Optional.empty();
        return MaterialInfoTool.currentProcess(
                        new MaterialKey(material.resolve().getName()), key)
                .map(rule -> rule.value());
    }

    private static <T> MaterialProcessKey<T> single(String path, Class<T> type) {
        return MaterialProcessKey.single(new DataKey("gt6ce", path), type);
    }
}
