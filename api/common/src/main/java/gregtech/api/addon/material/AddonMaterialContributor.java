package gregtech.api.addon.material;

import gregtech.api.material.GregTechMaterials;
import java.util.List;

/**
 * Early material entry discovered with {@link java.util.ServiceLoader}.
 * List this class in {@code META-INF/services/gregtech.api.addon.material.AddonMaterialContributor}.
 * GregTech loads it while materials are still open. Return pure data.
 * {@link #link()} runs later, after the built-in directory has linked.
 */
public interface AddonMaterialContributor {
    /** The addon's own loader mod id, not {@code gt6ce}, {@code gregtech6} or {@code minecraft}. */
    String addonId();

    /** Materials this addon declares. Defaults to none, so declaration-only contributors can skip it. */
    default List<MaterialDeclaration> materials() {
        return List.of();
    }

    /**
     * Item prefixes this addon adds. GregTech registers them after the built-in prefixes.
     * A name that already exists fails startup. Return pure data.
     */
    default List<PrefixDeclaration> prefixes() {
        return List.of();
    }

    /** Smelting results for this addon's own materials. Omitted materials still melt into themselves. */
    default List<SmeltingTargetDeclaration> smeltingTargets() {
        return List.of();
    }

    /**
     * Crucible smelting targets to drop, including built-in ones. Applied after every addon's
     * smelting targets. Use this for ores that must not melt into a metal.
     */
    default List<SmeltingTargetRemoval> smeltingTargetRemovals() {
        return List.of();
    }

    /**
     * Typed auxiliary registration for this material session. The registrar is owned by
     * {@link #addonId()} and closes before any {@link #link()} callback runs.
     */
    default void materialInfo(MaterialRegistrar registrar) {}

    /**
     * Other cross-material links. Use {@link GregTechMaterials#resolve(String)} to resolve material
     * names during this callback. New materials belong in {@link #materials()}.
     */
    default void link() {}
}
