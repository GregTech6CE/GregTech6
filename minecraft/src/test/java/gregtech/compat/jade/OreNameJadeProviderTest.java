package gregtech.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.content.block.OreHostStone;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** Per-function unit tests for {@link OreNameJadeProvider} and {@link PyriteOreJadeProvider}. */
@ExtendWith(MockitoExtension.class)
class OreNameJadeProviderTest {
    @Mock
    private ITooltip tooltip;

    @Mock
    private BlockAccessor accessor;

    @Mock
    private IPluginConfig config;

    @Test
    void defaultPriorityRunsOreNameBeforePyriteDisguise() {
        assertTrue(OreNameJadeProvider.INSTANCE.getDefaultPriority()
                < PyriteOreJadeProvider.INSTANCE.getDefaultPriority());
    }

    @Test
    void titleForReturnsOreNameWhenPyriteDisguiseDoesNotApply() {
        @SuppressWarnings("unchecked")
        Supplier<Component> oreName = mock(Supplier.class);
        Component expected = Component.literal("玄武岩铬铁矿石");
        when(oreName.get()).thenReturn(expected);

        assertSame(expected, OreNameJadeProvider.titleFor(false, true, oreName));
        verify(oreName).get();
    }

    @Test
    void titleForYieldsOnPyriteWhenDisguiseEnabled() {
        @SuppressWarnings("unchecked")
        Supplier<Component> oreName = mock(Supplier.class);

        assertNull(OreNameJadeProvider.titleFor(true, true, oreName));
        verifyNoInteractions(oreName);
    }

    @Test
    void titleForKeepsOreNameOnPyriteWhenDisguiseDisabled() {
        @SuppressWarnings("unchecked")
        Supplier<Component> oreName = mock(Supplier.class);
        Component expected = Component.literal("玄武岩黄铁矿石");
        when(oreName.get()).thenReturn(expected);

        assertSame(expected, OreNameJadeProvider.titleFor(true, false, oreName));
        verify(oreName).get();
    }

    @Test
    void oreNameAppendTitleReplacesCoreObjectNameInWhite() {
        OreNameJadeProvider.appendTitle(tooltip, Component.literal("玄武岩铬铁矿石"));

        verify(tooltip).remove(OreNameJadeProvider.TITLE_KEY);
        var captor = ArgumentCaptor.forClass(Component.class);
        verify(tooltip).add(eq(0), captor.capture(), eq(OreNameJadeProvider.TITLE_KEY));
        assertEquals("玄武岩铬铁矿石", captor.getValue().getString());
        assertEquals(
                ChatFormatting.WHITE.getColor(),
                captor.getValue().getStyle().getColor().getValue());
    }

    @Test
    void pyriteDisguiseNameDelegatesToUnifiedPyriteOreNameWithHostAndSize() {
        GTMaterial pyrite = mock(GTMaterial.class);
        @SuppressWarnings("unchecked")
        BiFunction<Boolean, OreHostStone, Component> disguisedOreName = mock(BiFunction.class);
        Component expected = Component.literal("玄武岩金矿石");
        when(disguisedOreName.apply(false, OreHostStone.BASALT)).thenReturn(expected);

        assertSame(
                expected,
                PyriteOreJadeProvider.disguiseName(pyrite, pyrite, false, OreHostStone.BASALT, true, disguisedOreName));
        verify(disguisedOreName).apply(false, OreHostStone.BASALT);
    }

    @Test
    void undisguisedOreNameBypassesOredictDisguiseAndStaysWireSafe() {
        GTMaterial pyrite = mock(GTMaterial.class);
        when(pyrite.getTranslationKey()).thenReturn("material.gt6ce.pyrite");
        when(pyrite.getDisplayNameFallback()).thenReturn("Pyrite");

        Component undisguised =
                gregtech.content.block.OreDisplayNames.undisguisedOreName(pyrite, false, OreHostStone.BASALT);
        var contents = (net.minecraft.network.chat.contents.TranslatableContents) undisguised.getContents();
        assertEquals("block.gt6ce.ore_hosted.basalt", contents.getKey());
        var base = (net.minecraft.network.chat.contents.TranslatableContents)
                ((Component) contents.getArgs()[1]).getContents();
        assertEquals("block.gt6ce.ore", base.getKey());
    }

    @Test
    void pyriteDisguiseNameIgnoresNonPyriteAndExternalOwners() {
        GTMaterial pyrite = mock(GTMaterial.class);
        GTMaterial iron = mock(GTMaterial.class);
        @SuppressWarnings("unchecked")
        BiFunction<Boolean, OreHostStone, Component> goldName = mock(BiFunction.class);

        assertNull(PyriteOreJadeProvider.disguiseName(iron, pyrite, false, OreHostStone.BASALT, true, goldName));
        assertNull(PyriteOreJadeProvider.disguiseName(pyrite, pyrite, true, OreHostStone.SAND, false, goldName));
        verifyNoInteractions(goldName);
    }

    @Test
    void pyriteAppendTitleReplacesCoreObjectName() {
        PyriteOreJadeProvider.appendTitle(tooltip, Component.literal("玄武岩原生金矿石"));
        verify(tooltip).remove(OreNameJadeProvider.TITLE_KEY);
        verify(tooltip).add(eq(0), any(), eq(OreNameJadeProvider.TITLE_KEY));
    }

    @Test
    void appendTooltipLeavesTooltipUntouchedForNullBlockState() {
        OreNameJadeProvider.INSTANCE.appendTooltip(tooltip, accessor, config);
        PyriteOreJadeProvider.INSTANCE.appendTooltip(tooltip, accessor, config);
        verifyNoInteractions(tooltip);
    }

    @Test
    void jadeConfigTranslationsExistInBothLocales() throws IOException {
        String key = "config.jade.plugin_"
                + OreNameJadeProvider.INSTANCE.getUid().getNamespace()
                + "."
                + OreNameJadeProvider.INSTANCE.getUid().getPath();
        assertEquals("config.jade.plugin_gt6ce.ore_name", key);
        for (String resource : new String[] {"/assets/gt6ce/lang/en_us.json", "/assets/gt6ce/lang/zh_cn.json"}) {
            var entries = new HashMap<String, String>();
            try (InputStream in = OreNameJadeProviderTest.class.getResourceAsStream(resource)) {
                assertNotNull(in, resource);
                Language.loadFromJson(in, entries::put);
            }
            assertTrue(entries.containsKey(key), "Missing Jade config translation " + key + " in " + resource);
        }
    }
}
