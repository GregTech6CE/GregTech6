package gregtech.content.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.engine.material.OriginalMaterialNameRules;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Per-function unit tests for {@link OreDisplayNames} and {@link OreHostStone} naming metadata. */
@ExtendWith(MockitoExtension.class)
class OreDisplayNamesTest {
    @Mock
    private GTMaterial material;

    @Mock
    private OreDisplayNames.FormNameLookup formLookup;

    @Mock
    private Function<GTMaterial, Component> materialName;

    @Test
    void withHostReturnsDefensiveCopyForStoneAndNull() {
        Component base = Component.literal("Iron Ore");

        Component plain = OreDisplayNames.withHost(OreHostStone.STONE, base);
        Component nullHost = OreDisplayNames.withHost(null, base);

        assertEquals(base, plain);
        assertNotSame(base, plain);
        assertEquals(base, nullHost);
        assertNotSame(base, nullHost);
    }

    @Test
    void withHostWrapsNonStoneWithOreHostedTemplate() {
        Component base = Component.literal("Iron Ore");

        Component hosted = OreDisplayNames.withHost(OreHostStone.DEEPSLATE, base);

        var contents = (TranslatableContents) hosted.getContents();
        assertEquals("block.gt6ce.ore_hosted", contents.getKey());
        var hostArg = (TranslatableContents) ((Component) contents.getArgs()[0]).getContents();
        assertEquals(OreHostStone.DEEPSLATE.hostTranslationKey(), hostArg.getKey());
        assertEquals(base, contents.getArgs()[1]);
    }

    @Test
    void resolvePlainStoneUsesOrePrefixWithoutHostLookup() {
        when(materialName.apply(material)).thenReturn(Component.literal("Iron"));
        Component base = Component.literal("Iron Ore");
        when(formLookup.resolve(eq("ore"), eq(material), any())).thenReturn(base);

        Component result = OreDisplayNames.resolve(material, false, OreHostStone.STONE, formLookup, materialName);

        assertEquals(base, result);
        verify(formLookup).resolve(eq("ore"), eq(material), any());
        verifyNoMoreInteractions(formLookup);
    }

    @Test
    void resolveNullHostDefaultsToPlainStone() {
        when(materialName.apply(material)).thenReturn(Component.literal("Iron"));
        Component base = Component.literal("Iron Ore");
        when(formLookup.resolve(eq("ore"), eq(material), any())).thenReturn(base);

        Component result = OreDisplayNames.resolve(material, false, null, formLookup, materialName);

        assertEquals(base, result);
        verify(formLookup).resolve(eq("ore"), eq(material), any());
        verifyNoMoreInteractions(formLookup);
    }

    @Test
    void resolveNonStoneNormalOrePrefersHostFormLookup() {
        when(materialName.apply(material)).thenReturn(Component.literal("Chromite"));
        Component base = Component.literal("Chromite Ore");
        Component hostSpecific = Component.literal("Basalt Chromite Ore");
        when(formLookup.resolve(eq("ore"), eq(material), any())).thenReturn(base);
        when(formLookup.resolve(eq("oreBasalt"), eq(material), any())).thenReturn(hostSpecific);

        Component result = OreDisplayNames.resolve(material, false, OreHostStone.BASALT, formLookup, materialName);

        assertEquals(hostSpecific, result);
        verify(formLookup).resolve(eq("ore"), eq(material), any());
        verify(formLookup)
                .resolve(eq("oreBasalt"), eq(material), eq(OreDisplayNames.withHost(OreHostStone.BASALT, base)));
        verifyNoMoreInteractions(formLookup);
    }

    @Test
    void resolveSmallOreInNonStoneComposesHostedNameWithoutHostPrefixLookup() {
        when(materialName.apply(material)).thenReturn(Component.literal("Redstone"));
        Component base = Component.literal("Small Redstone Ore");
        when(formLookup.resolve(eq("oreSmall"), eq(material), any())).thenReturn(base);

        Component result = OreDisplayNames.resolve(material, true, OreHostStone.BASALT, formLookup, materialName);

        assertEquals(OreDisplayNames.withHost(OreHostStone.BASALT, base), result);
        verify(formLookup).resolve(eq("oreSmall"), eq(material), any());
        verifyNoMoreInteractions(formLookup);
    }

    @Test
    void everyNonStoneHostDeclaresTranslationKeyAndRegisteredEnglishPrefix() {
        GTMaterial sample = mock(GTMaterial.class);
        when(sample.resolve()).thenReturn(sample);
        when(sample.getId()).thenReturn(1001);
        when(sample.getName()).thenReturn("Iron");

        for (OreHostStone host : OreHostStone.values()) {
            assertFalse(host.hostTranslationKey().isBlank(), host.id());
            if (host == OreHostStone.STONE) {
                assertNull(host.orePrefix());
            } else {
                assertNotNull(host.orePrefix(), host.id());
                assertNotNull(
                        OriginalMaterialNameRules.name(host.orePrefix(), sample, m -> "Iron", false), host.orePrefix());
            }
        }
    }
}
