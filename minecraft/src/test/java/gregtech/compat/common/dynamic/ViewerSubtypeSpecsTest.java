package gregtech.compat.common.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gregtech.bridge.platform.Mc;
import gregtech.testjunit.VanillaTestBootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ViewerSubtypeSpecsTest {
    @BeforeAll
    static void init() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void manualToolSubtypeIsMaterialAndDurabilityAgnosticForCatalystMatching() {
        // Any material or wear level of a manual GT tool must share the same viewer comparison key
        // so recipe transfer (+) matches player-owned files/hammers/screwdrivers against catalyst slots.
        assertEquals("", ViewerSubtypeSpecs.manualToolSubtype(null));
        assertEquals("", ViewerSubtypeSpecs.manualToolSubtype(ItemStack.EMPTY));
        assertEquals("", ViewerSubtypeSpecs.manualToolSubtype(new ItemStack(Items.STICK)));
    }

    @Test
    void vesselKeysNormalizeCleanly() {
        assertEquals(
                "minecraft:water/1000/", ViewerSubtypeSpecs.formatVesselKey(Mc.id("minecraft", "water"), 1000L, ""));
        assertEquals("", ViewerSubtypeSpecs.formatVesselKey(Mc.id("minecraft", "water"), 0L, ""));
        assertEquals("", ViewerSubtypeSpecs.formatVesselKey(null, 1000L, ""));
    }
}
