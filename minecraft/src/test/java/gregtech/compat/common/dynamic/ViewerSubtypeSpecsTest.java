package gregtech.compat.common.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import gregtech.bridge.platform.Mc;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ViewerSubtypeSpecsTest {
    @BeforeAll
    static void init() {
        DynamicTestBootstrap.ensureBootstrapped();
    }

    private static CompoundTag toolData(String head, String handle, int damage, String extraName) {
        var root = new CompoundTag();
        var stats = new CompoundTag();
        stats.putString("head", head);
        stats.putString("handle", handle);
        root.put(GTToolHelper.ROOT, stats);
        if (damage > 0) {
            root.putInt("Damage", damage);
        }
        if (extraName != null) {
            root.putString("CustomNote", extraName);
        }
        return root;
    }

    @Test
    void manualToolSubtypeIgnoresDurabilityAndDistinguishesTypeHeadAndHandle() {
        var freshBronzeHammer =
                ViewerSubtypeSpecs.manualToolSubtype(GTToolType.HARD_HAMMER, toolData("Bronze", "Wood", 0, null));
        var wornBronzeHammer = ViewerSubtypeSpecs.manualToolSubtype(
                GTToolType.HARD_HAMMER, toolData("Bronze", "Wood", 500, "renamed"));
        assertEquals(freshBronzeHammer, wornBronzeHammer);

        var steelHammer =
                ViewerSubtypeSpecs.manualToolSubtype(GTToolType.HARD_HAMMER, toolData("Steel", "Wood", 0, null));
        var oakHandleHammer =
                ViewerSubtypeSpecs.manualToolSubtype(GTToolType.HARD_HAMMER, toolData("Bronze", "Oak", 0, null));
        var bronzeFile = ViewerSubtypeSpecs.manualToolSubtype(GTToolType.FILE, toolData("Bronze", "Wood", 0, null));
        var bareHammer = ViewerSubtypeSpecs.manualToolSubtype(GTToolType.HARD_HAMMER, null);

        assertNotEquals(freshBronzeHammer, steelHammer);
        assertNotEquals(freshBronzeHammer, oakHandleHammer);
        assertNotEquals(freshBronzeHammer, bronzeFile);
        assertNotEquals(freshBronzeHammer, bareHammer);
        assertEquals(
                bareHammer,
                ViewerSubtypeSpecs.manualToolSubtype(GTToolType.HARD_HAMMER, toolData("NULL", "", 250, null)));
    }

    @Test
    void nonToolStacksAndVesselKeysNormalizeCleanly() {
        assertEquals("", ViewerSubtypeSpecs.manualToolSubtype(null));
        assertEquals("", ViewerSubtypeSpecs.manualToolSubtype(ItemStack.EMPTY));
        assertEquals("", ViewerSubtypeSpecs.manualToolSubtype(new ItemStack(Items.STICK)));

        assertEquals(
                "minecraft:water/1000/", ViewerSubtypeSpecs.formatVesselKey(Mc.id("minecraft", "water"), 1000L, ""));
        assertEquals("", ViewerSubtypeSpecs.formatVesselKey(Mc.id("minecraft", "water"), 0L, ""));
        assertEquals("", ViewerSubtypeSpecs.formatVesselKey(null, 1000L, ""));
    }
}
