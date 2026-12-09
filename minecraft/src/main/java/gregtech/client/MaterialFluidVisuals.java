package gregtech.client;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialTextureSet;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.material.Materials;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * GT6-style material → fluid appearance for crucible / tank rendering.
 * <p>
 * Dedicated textures live in {@code block/fluids/{registryName}.png}; molten metals without a
 * dedicated file fall back to {@code block/material_icons/{set}/molten.png} tinted by material color
 * (GT6 {@code getTextureMolten()}).
 */
public final class MaterialFluidVisuals {
    /** Crucible / BER appearance for one material state. */
    public record Appearance(
            ResourceLocation baseTexture, @Nullable ResourceLocation overlayTexture, int tintArgb, boolean tintBase) {}

    private static final Map<String, RegisteredFluids.FluidEntry> BY_REGISTRY = new HashMap<>();
    private static final Map<String, RegisteredFluids.FluidEntry> BY_MATERIAL = new HashMap<>();
    private static boolean indexed;

    private MaterialFluidVisuals() {}

    public static void bootstrap() {
        if (indexed) {
            return;
        }
        RegisteredFluids.verify();
        Map<String, RegisteredFluids.FluidEntry> byRegistry = new HashMap<>();
        Map<String, RegisteredFluids.FluidEntry> byMaterial = new HashMap<>();
        for (RegisteredFluids.FluidEntry entry : RegisteredFluids.all().values()) {
            byRegistry.put(entry.registryName(), entry);
            if (entry.materialKey() != null) {
                byMaterial.put(GTMaterial.sanitize(entry.materialKey()), entry);
            }
            if (entry.registryName().startsWith("molten.")) {
                String suffix = entry.registryName().substring("molten.".length());
                byMaterial.putIfAbsent(GTMaterial.sanitize(suffix), entry);
            }
        }
        byMaterial.put(Materials.Milk.getName(), RegisteredFluids.Milk);
        byMaterial.put(Materials.Honey.getName(), RegisteredFluids.Honey);
        BY_REGISTRY.putAll(byRegistry);
        BY_MATERIAL.putAll(byMaterial);
        indexed = true;
    }

    public static Appearance forMaterial(GTMaterial material) {
        bootstrap();
        GTMaterial resolved = material.resolve();
        if (resolved == Materials.Water.resolve())
            return new Appearance(
                    ResourceLocation.fromNamespaceAndPath("minecraft", "block/water_still"), null, 0xFF3F76E4, true);
        if (resolved == Materials.Lava.resolve())
            return new Appearance(
                    ResourceLocation.fromNamespaceAndPath("minecraft", "block/lava_still"), null, 0xFFFFFFFF, false);
        if (!resolved.isValid()) {
            return genericMolten(resolved);
        }

        RegisteredFluids.FluidEntry entry = BY_MATERIAL.get(resolved.getName());
        if (entry == null) {
            entry = BY_REGISTRY.get(defaultMoltenRegistry(resolved));
        }
        if (entry != null) {
            return fromFluidEntry(entry, resolved);
        }
        if (resolved.has(MaterialProperty.MOLTEN)
                || resolved.has(MaterialProperty.METAL)
                || resolved.has(MaterialProperty.ALLOY)) {
            return genericMolten(resolved);
        }
        return genericMolten(resolved);
    }

    @Nullable
    public static RegisteredFluids.FluidEntry fluidEntry(GTMaterial material) {
        bootstrap();
        GTMaterial resolved = material.resolve();
        RegisteredFluids.FluidEntry entry = BY_MATERIAL.get(resolved.getName());
        if (entry != null) {
            return entry;
        }
        return BY_REGISTRY.get(defaultMoltenRegistry(resolved));
    }

    private static Appearance fromFluidEntry(RegisteredFluids.FluidEntry entry, GTMaterial material) {
        var visual = FluidAppearance.appearance(entry);
        return new Appearance(visual.texture(), null, visual.tint(), true);
    }

    private static Appearance genericMolten(GTMaterial material) {
        GTMaterial resolved = material.resolve();
        MaterialTextureSet set = MaterialIcons.resolveTextureSet(resolved);
        int color = gregtech.engine.fluid.FluidVisualPolicy.moltenTint(resolved);
        // Per-set molten icons carry the whole look and their paired overlays are empty, so only
        // the base is requested; a set without an icon uses the neutral molten template.
        ResourceLocation base = FluidAppearance.texture(
                CrucibleContentIcons.blockIcon(set, "molten"), gregtech.engine.fluid.FluidTexturePolicy.Kind.MOLTEN);
        return new Appearance(base, null, color, true);
    }

    private static String defaultMoltenRegistry(GTMaterial material) {
        return "molten." + material.getName().toLowerCase(Locale.ROOT);
    }

    /** Resolve material linked to a FL field name (e.g. {@code "Iron"} → {@code Materials.Iron}). */
    public static void linkMaterial(String flField, String materialName) {
        bootstrap();
        RegisteredFluids.FluidEntry entry = RegisteredFluids.all().get(flField);
        if (entry != null) {
            BY_MATERIAL.put(GTMaterial.sanitize(materialName), entry);
        }
    }

    /** Auto-link molten fluids to registered materials after materials load. */
    public static void linkAllMoltenMaterials() {
        bootstrap();
        GTMaterialRegistry.requireCatalogInstalled();
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid() || material.getId() <= 0) {
                continue;
            }
            String registryName = defaultMoltenRegistry(material);
            RegisteredFluids.FluidEntry entry = BY_REGISTRY.get(registryName);
            if (entry != null) {
                BY_MATERIAL.putIfAbsent(material.getName(), entry);
            }
        }
    }
}
