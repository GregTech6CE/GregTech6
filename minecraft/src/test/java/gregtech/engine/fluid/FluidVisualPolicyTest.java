package gregtech.engine.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import gregtech.api.mod.ModData;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.fluid.FluidDefinitions;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Verifies molten fluid icon lookup resolves along the texture-set parent chain using sprite ids. */
class FluidVisualPolicyTest {
    private static final String FINE_MOLTEN = "block/material_icons/fine/molten";
    private static final String DULL_MOLTEN = "block/material_icons/dull/molten";
    private static final String TEMPLATE_MOLTEN = "block/fluids/templates/molten";

    @BeforeAll
    static void initFluids() {
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException ignored) {
        }
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
        if (RegisteredFluids.get("GenMolten_Iron") == null) FluidDefinitions.prepare();
    }

    @Test
    void moltenCheeseKeepsItsFineIcon() {
        var probed = new ArrayList<String>();
        var visual = FluidVisualPolicy.select(RegisteredFluids.Molten_Cheese, moltenSprites(probed, FINE_MOLTEN));
        assertEquals(spriteId(FINE_MOLTEN), visual.texture());
        assertSpriteIdProbes(probed);
    }

    @Test
    void moltenIronBorrowsDullIconAlongParentChain() {
        var iron = RegisteredFluids.get("GenMolten_Iron");
        assertNotNull(iron);
        var probed = new ArrayList<String>();
        var visual = FluidVisualPolicy.select(iron, moltenSprites(probed, DULL_MOLTEN));
        assertEquals(spriteId(DULL_MOLTEN), visual.texture());
        assertSpriteIdProbes(probed);
    }

    private static Predicate<ResourceLocation> moltenSprites(List<String> probed, String present) {
        var existing = List.of(present, TEMPLATE_MOLTEN);
        return id -> {
            probed.add(id.getPath());
            return GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace()) && existing.contains(id.getPath());
        };
    }

    private static ResourceLocation spriteId(String path) {
        return ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, path);
    }

    private static void assertSpriteIdProbes(List<String> probed) {
        assertFalse(probed.isEmpty());
        for (String path : probed) {
            assertFalse(path.startsWith("textures/"), "sprite id must not start with textures/: " + path);
            assertFalse(path.endsWith(".png"), "sprite id must not end with .png: " + path);
        }
    }
}
