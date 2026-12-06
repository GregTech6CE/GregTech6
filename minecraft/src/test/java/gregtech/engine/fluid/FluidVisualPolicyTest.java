package gregtech.engine.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialTextureSet;
import gregtech.content.data.RegisteredFluids;
import gregtech.engine.mod.GregTechIdentity;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Per-function unit tests for {@link FluidVisualPolicy#select} and {@link FluidVisualPolicy#rawTint}. */
@ExtendWith(MockitoExtension.class)
class FluidVisualPolicyTest {
    private static final String FINE_MOLTEN = "block/material_icons/fine/molten";
    private static final String DULL_MOLTEN = "block/material_icons/dull/molten";
    private static final String TEMPLATE_MOLTEN = "block/fluids/templates/molten";

    @Mock
    private Predicate<ResourceLocation> exists;

    @Mock
    private Function<RegisteredFluids.FluidEntry, GTMaterial> materialResolver;

    private static ResourceLocation spriteId(String path) {
        return ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, path);
    }

    private static RegisteredFluids.FluidEntry moltenEntry(String registryName, String materialKey) {
        return new RegisteredFluids.FluidEntry(
                registryName,
                RegisteredFluids.FluidTextureMode.GENERIC_MOLTEN,
                materialKey,
                0,
                true,
                false,
                false,
                2000,
                2000,
                0,
                1500,
                RegisteredFluids.FluidFlags.LIQUID);
    }

    private static GTMaterial mockMaterial(String name, MaterialTextureSet set, int color) {
        GTMaterial material = mock(GTMaterial.class);
        when(material.isValid()).thenReturn(true);
        when(material.resolve()).thenReturn(material);
        when(material.getName()).thenReturn(name);
        when(material.getTextureSet()).thenReturn(set);
        if (color != 0) when(material.getColor()).thenReturn(color);
        return material;
    }

    private void assertAllProbesAreSpriteIds() {
        var captor = ArgumentCaptor.forClass(ResourceLocation.class);
        verify(exists, atLeastOnce()).test(captor.capture());
        for (ResourceLocation id : captor.getAllValues()) {
            assertFalse(id.getPath().startsWith("textures/"), "sprite id must not start with textures/: " + id);
            assertFalse(id.getPath().endsWith(".png"), "sprite id must not end with .png: " + id);
        }
    }

    @Test
    void selectKeepsOwnFineMoltenSpriteWhenPresent() {
        var entry = moltenEntry("molten.cheese", "Cheese");
        GTMaterial cheese = mockMaterial("Cheese", MaterialTextureSet.FINE, 0xFFE8A0);
        when(materialResolver.apply(entry)).thenReturn(cheese);
        var present = List.of(spriteId(FINE_MOLTEN), spriteId(TEMPLATE_MOLTEN));
        when(exists.test(any())).thenAnswer(inv -> present.contains(inv.getArgument(0)));

        var visual = FluidVisualPolicy.select(entry, exists, materialResolver);

        assertEquals(spriteId(FINE_MOLTEN), visual.texture());
        assertEquals(0xFFFFE8A0, visual.tint());
        assertAllProbesAreSpriteIds();
    }

    @Test
    void selectBorrowsDullMoltenSpriteAlongTextureSetParentChain() {
        var entry = moltenEntry("molten.iron", "Iron");
        GTMaterial iron = mockMaterial("Iron", MaterialTextureSet.METALLIC, 0);
        when(materialResolver.apply(entry)).thenReturn(iron);
        var present = List.of(spriteId(DULL_MOLTEN), spriteId(TEMPLATE_MOLTEN));
        when(exists.test(any())).thenAnswer(inv -> present.contains(inv.getArgument(0)));

        var visual = FluidVisualPolicy.select(entry, exists, materialResolver);

        assertEquals(spriteId(DULL_MOLTEN), visual.texture());
        assertEquals(0xFFFF4020, visual.tint());
        assertAllProbesAreSpriteIds();
    }

    @Test
    void selectReturnsVanillaLavaDirectlyForVanillaLavaMode() {
        var entry = new RegisteredFluids.FluidEntry(
                "lava",
                RegisteredFluids.FluidTextureMode.VANILLA_LAVA,
                null,
                0,
                false,
                false,
                false,
                3000,
                6000,
                15,
                1300,
                RegisteredFluids.FluidFlags.LIQUID);

        var visual = FluidVisualPolicy.select(entry, exists, materialResolver);

        assertEquals(ResourceLocation.withDefaultNamespace("block/lava_still"), visual.texture());
        assertEquals(0xFFFFFFFF, visual.tint());
        verifyNoInteractions(exists, materialResolver);
    }

    @Test
    void selectFallsBackToMoltenTemplateWhenNoMaterialIconExists() {
        var entry = moltenEntry("molten.custom", "Custom");
        GTMaterial custom = mockMaterial("Custom", MaterialTextureSet.DULL, 0x112233);
        when(materialResolver.apply(entry)).thenReturn(custom);
        when(exists.test(any())).thenAnswer(inv -> spriteId(TEMPLATE_MOLTEN).equals(inv.getArgument(0)));

        var visual = FluidVisualPolicy.select(entry, exists, materialResolver);

        assertEquals(spriteId(TEMPLATE_MOLTEN), visual.texture());
        assertEquals(0xFF112233, visual.tint());
    }
}
