package gregtech.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.engine.machine.BoilerSpec;
import gregtech.engine.machine.DieselEngineSpec;
import gregtech.engine.machine.RotationEngineSpec;
import gregtech.engine.machine.SteamEngineSpec;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

/** Unit tests ensuring boiler and engine tooltips omit internal buffer capacity rows. */
class BoilerAndEngineTooltipsTest {
    private static final String CAPACITY_KEY = "gt.lang.energy.capacity";

    @Test
    void singleAndLargeBoilerTooltipsOmitCapacityRows() {
        var boiler = new BoilerSpec("steam_boiler_arsenic_copper", validMaterial(), false, 48, 7.0F, "Boiler");
        List<Component> smallLines = new ArrayList<>();
        FunctionalBlockTooltips.appendBoiler(boiler, 10000, 7.0F, smallLines);
        assertTrue(containsKey(smallLines, "gt.lang.energy.input"));
        assertTrue(containsKey(smallLines, "gt.lang.energy.output"));
        assertTrue(containsKey(smallLines, "gt.td.short.energy.steam"));
        assertFalse(containsKey(smallLines, CAPACITY_KEY));

        List<Component> largeLines = new ArrayList<>();
        FunctionalBlockTooltips.appendLargeBoiler(17201, 10000, 6.0F, largeLines);
        assertTrue(containsKey(largeLines, "gt.lang.energy.input"));
        assertTrue(containsKey(largeLines, "gt.lang.energy.output"));
        assertTrue(containsKey(largeLines, "gt.td.short.energy.steam"));
        assertFalse(containsKey(largeLines, CAPACITY_KEY));
    }

    @Test
    void steamShortEnergyUnitIsSuInBothLocales() throws IOException {
        for (String resource : new String[] {"/assets/gt6ce/lang/en_us.json", "/assets/gt6ce/lang/zh_cn.json"}) {
            var entries = new HashMap<String, String>();
            try (InputStream in = BoilerAndEngineTooltipsTest.class.getResourceAsStream(resource)) {
                assertNotNull(in, resource);
                Language.loadFromJson(in, entries::put);
            }
            assertEquals("SU", entries.get("gt.td.short.energy.steam"), resource);
        }
    }

    @Test
    void allEngineTooltipsOmitCapacityRows() {
        List<Component> electricLines = new ArrayList<>();
        EngineTooltips.appendPiston("electric", "EU", 32, 24, 1, electricLines);
        assertTrue(containsKey(electricLines, "gt.lang.energy.input"));
        assertTrue(containsKey(electricLines, "gt.lang.energy.output"));
        assertFalse(containsKey(electricLines, CAPACITY_KEY));

        List<Component> fluxLines = new ArrayList<>();
        EngineTooltips.appendPiston("flux", "RF", 256, 24, 8, fluxLines);
        assertTrue(containsKey(fluxLines, "gt.lang.energy.input"));
        assertTrue(containsKey(fluxLines, "gt.lang.energy.output"));
        assertFalse(containsKey(fluxLines, CAPACITY_KEY));

        var steam = new SteamEngineSpec("engine_steam_arsenic_bronze", validMaterial(), 5000, 5600, 14, 7.0F, 7.0F);
        List<Component> steamLines = new ArrayList<>();
        EngineTooltips.appendSteam(steam, 14, steamLines);
        assertTrue(containsKey(steamLines, "gt.lang.energy.input"));
        assertTrue(containsKey(steamLines, "gt.lang.energy.output"));
        assertFalse(containsKey(steamLines, CAPACITY_KEY));

        var rotation = new RotationEngineSpec("engine_rotation_steel", validMaterial(), 1, 64, 32, 6.0F, 6.0F);
        List<Component> rotationLines = new ArrayList<>();
        EngineTooltips.appendRotation(rotation, 32, rotationLines);
        assertTrue(containsKey(rotationLines, "gt.lang.energy.input"));
        assertTrue(containsKey(rotationLines, "gt.lang.energy.output"));
        assertFalse(containsKey(rotationLines, CAPACITY_KEY));

        var diesel = new DieselEngineSpec("engine_diesel_invar", validMaterial(), 1, 64, 64, 6.0F, 6.0F);
        List<Component> dieselLines = new ArrayList<>();
        EngineTooltips.appendDiesel(diesel, dieselLines);
        assertTrue(containsKey(dieselLines, "gt.lang.energy.output"));
        assertFalse(containsKey(dieselLines, CAPACITY_KEY));
    }

    private static GTMaterial validMaterial() {
        GTMaterial mat = mock(GTMaterial.class);
        when(mat.isValid()).thenReturn(true);
        return mat;
    }

    private static boolean containsKey(List<Component> lines, String key) {
        for (Component line : lines) {
            if (translationKeys(line).contains(key)) return true;
        }
        return false;
    }

    private static List<String> translationKeys(Component component) {
        List<String> keys = new ArrayList<>();
        collectKeys(component, keys);
        return keys;
    }

    private static void collectKeys(Component component, List<String> keys) {
        if (component.getContents() instanceof TranslatableContents translatable) {
            keys.add(translatable.getKey());
            for (Object arg : translatable.getArgs()) {
                if (arg instanceof Component child) collectKeys(child, keys);
            }
        }
        for (Component sibling : component.getSiblings()) {
            collectKeys(sibling, keys);
        }
    }
}
