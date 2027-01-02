package gregtech.content.block.inventory;

import static gregtech.testcompat.TestResourcePacks.crateFrameProbe;
import static org.junit.jupiter.api.Assertions.assertEquals;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialTextureSet;
import gregtech.content.data.MaterialPrefixes;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link BottleCrateBlock#frameTexture(GTMaterial, String, Predicate)} pack override and filter handling. */
class BottleCrateFrameTextureTest {
    private static final String WOOD_TEXTURE = "gt6ce:block/iconsets/planks_treated";

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
    }

    @Test
    void bottleCrateUsesMountedPackOverrideInsteadOfClasspathOnly() {
        GTMaterial steel = new GTMaterial(1, "Steel", "Steel", 0x808080).setTextureSet(MaterialTextureSet.METALLIC);

        var override = crateFrameProbe(false);
        assertEquals(
                "gt6ce:block/material_icons/metallic/casingmachine",
                BottleCrateBlock.frameTexture(steel, WOOD_TEXTURE, override),
                "overridden steel bottle crate must use metallic/casingmachine");
        assertEquals(
                WOOD_TEXTURE,
                BottleCrateBlock.frameTexture(null, WOOD_TEXTURE, override),
                "wooden bottle crate must keep its wood frame texture");
        assertEquals(
                "gt6ce:block/material_icons/dull/casingmachine",
                BottleCrateBlock.frameTexture(steel, WOOD_TEXTURE, crateFrameProbe(true)),
                "filtered steel bottle crate must fall back to dull/casingmachine");
    }
}
