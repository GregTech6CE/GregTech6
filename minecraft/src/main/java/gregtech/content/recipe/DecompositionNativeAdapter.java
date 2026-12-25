package gregtech.content.recipe;

import gregtech.content.data.RegisteredFluids;
import gregtech.content.recipe.generated.GeneratedRecipeResolver;
import gregtech.engine.fluid.FluidAmount;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluids;

/** Producer-local native adapter. It resolves declared identities without owning decomposition facts. */
final class DecompositionNativeAdapter {
    private DecompositionNativeAdapter() {}

    static FluidAmount fluid(String registry, int mb, boolean declared, String generatedMaterial) {
        if (declared) return fluid(registry, mb);
        FluidAmount named = GeneratedRecipeResolver.namedFluid(generatedMaterial, mb);
        if (named != null && !named.isEmpty()) return named;
        return GeneratedRecipeResolver.materialFluid(generatedMaterial, mb);
    }

    static FluidAmount fluid(String registry, int mb) {
        if (registry == null || mb <= 0) return null;
        if (registry.indexOf(':') >= 0) {
            ResourceLocation id = ResourceLocation.tryParse(registry);
            if (id == null || !BuiltInRegistries.FLUID.containsKey(id)) return null;
            var fluid = BuiltInRegistries.FLUID.get(id);
            return fluid == Fluids.EMPTY ? null : FluidAmount.of(fluid, mb);
        }
        // Water is vanilla water; it has no GT catalog entry.
        if ("water".equals(registry)) return FluidAmount.of(Fluids.WATER, mb);
        FluidAmount direct = GeneratedRecipeResolver.byRegistryName(registry, mb);
        if (direct != null && !direct.isEmpty()) return direct;
        String path = RegisteredFluids.sanitizePath(registry);
        for (var field : RegisteredFluids.all().entrySet()) {
            if (!RegisteredFluids.sanitizePath(field.getValue().registryName()).equals(path)) continue;
            var value = GeneratedRecipeResolver.namedFluid(field.getKey(), mb);
            if (value != null && !value.isEmpty()) return value;
        }
        return null;
    }
}
