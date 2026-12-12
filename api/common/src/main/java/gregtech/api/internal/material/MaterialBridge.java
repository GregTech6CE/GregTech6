package gregtech.api.internal.material;

import gregtech.api.internal.AddonNames;
import gregtech.api.internal.InstalledService;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialComposition;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.MaterialToolProfile;
import gregtech.api.material.process.FuelRule;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.process.MaterialTarget;
import java.util.Objects;
import java.util.Optional;
import org.jetbrains.annotations.ApiStatus;

/** Internal binding shared by the host and legacy projections. */
@ApiStatus.Internal
public final class MaterialBridge {
    private static final InstalledService<Host> HOST = new InstalledService<>();

    private MaterialBridge() {}

    @ApiStatus.Internal
    public static void bindHost(Host host) {
        HOST.bind(host, "Material info host is missing", "Material info host is already installed");
    }

    /**
     * Frozen auxiliary tool profile for a known material. Missing, not-ready and failed-index reads
     * return empty instead of inventing a zero profile.
     */
    public static Optional<MaterialToolProfile> tool(MaterialKey material) {
        Objects.requireNonNull(material, "material");
        return HOST.isBound() ? host().tool(material) : Optional.empty();
    }

    public static Optional<MaterialToolProfile> tool(String materialName) {
        return tool(new MaterialKey(materialName));
    }

    /** Frozen composition, if one was registered. */
    public static Optional<MaterialComposition> composition(MaterialKey material) {
        Objects.requireNonNull(material, "material");
        return HOST.isBound() ? host().composition(material) : Optional.empty();
    }

    /** Live auxiliary state used by legacy material facades until the definition snapshot freezes. */
    @ApiStatus.Internal
    public static Optional<MaterialToolProfile> currentTool(MaterialKey material) {
        Objects.requireNonNull(material, "material");
        return HOST.isBound() ? host().currentTool(material) : Optional.empty();
    }

    /** Resolves the legacy host identity for compatibility projections only. */
    @ApiStatus.Internal
    public static Optional<GTMaterial> findMaterial(MaterialKey material) {
        Objects.requireNonNull(material, "material");
        return HOST.isBound() ? host().findMaterial(material) : Optional.empty();
    }

    @ApiStatus.Internal
    public static Optional<MaterialComposition> currentComposition(MaterialKey material) {
        Objects.requireNonNull(material, "material");
        return HOST.isBound() ? host().currentComposition(material) : Optional.empty();
    }

    @ApiStatus.Internal
    public static <T> Optional<MaterialProcessRule<T>> currentProcess(
            MaterialKey material, MaterialProcessKey<T> process) {
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(process, "process");
        return HOST.isBound() ? host().currentProcess(material, process) : Optional.empty();
    }

    @ApiStatus.Internal
    public static void updateComposition(MaterialKey material, Optional<MaterialComposition> composition) {
        host().updateComposition(
                Objects.requireNonNull(material, "material"), Objects.requireNonNull(composition, "composition"));
    }

    @ApiStatus.Internal
    public static <T> void updateProcess(
            MaterialKey material, MaterialProcessKey<T> process, Optional<MaterialProcessRule<T>> rule) {
        host().updateProcess(
                Objects.requireNonNull(material, "material"),
                Objects.requireNonNull(process, "process"),
                Objects.requireNonNull(rule, "rule"));
    }

    private static Host host() {
        return HOST.get("GregTech material info API is not installed");
    }

    @ApiStatus.Internal
    public interface Host {
        Optional<MaterialToolProfile> tool(MaterialKey material);

        Optional<MaterialComposition> composition(MaterialKey material);

        default Optional<GTMaterial> findMaterial(MaterialKey material) {
            return Optional.empty();
        }

        default Optional<MaterialToolProfile> currentTool(MaterialKey material) {
            return tool(material);
        }

        default Optional<MaterialComposition> currentComposition(MaterialKey material) {
            return composition(material);
        }

        default <T> Optional<MaterialProcessRule<T>> currentProcess(
                MaterialKey material, MaterialProcessKey<T> process) {
            return Optional.empty();
        }

        default void updateComposition(MaterialKey material, Optional<MaterialComposition> composition) {
            throw new UnsupportedOperationException("This material info host is read-only");
        }

        default <T> void updateProcess(
                MaterialKey material, MaterialProcessKey<T> process, Optional<MaterialProcessRule<T>> rule) {
            throw new UnsupportedOperationException("This material info host is read-only");
        }
    }

    public static Optional<FuelRule> currentFuel(GTMaterial material) {
        if (material == null || !material.isValid()) return Optional.empty();
        String name = material.resolve().getName();
        if (!AddonNames.matches(AddonNames.MATERIAL, name)) return Optional.empty();
        return currentProcess(
                new MaterialKey(name), MaterialProcessKeys.FUEL)
                .map(MaterialProcessRule::value);
    }

    public static Optional<MaterialTarget> currentSmelting(GTMaterial material) {
        if (material == null || !material.isValid()) return Optional.empty();
        return currentProcess(
                        new MaterialKey(material.resolve().getName()), MaterialProcessKeys.SMELTING)
                .map(MaterialProcessRule::value)
                .filter(target -> target.amount() > 0);
    }

    public static MaterialToolProfile legacyProfile(GTMaterial material) {
        if (material == null || !material.isValid()) return new MaterialToolProfile(0, 1F, 0, 0);
        if (material.resolve().getName().indexOf('/') >= 0) return new MaterialToolProfile(0, 1F, 0, 0);
        return currentTool(new MaterialKey(material.resolve().getName()))
                .orElseGet(() -> new MaterialToolProfile(0, 1F, 0, 0));
    }
}
