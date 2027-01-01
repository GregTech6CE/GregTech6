package gregtech.api.addon.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.platform.internal.AddonPlatform;
import gregtech.api.energy.EnergyType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class PlatformBindingTest {
    @Test
    void allFacadesRequireTheSamePlatformBinding() {
        var invalid = assertThrows(IllegalArgumentException.class, () -> AddonPlatform.bind(null));
        assertTrue(invalid.getMessage().contains("addon platform services"));
        assertUnbound(() -> AddonItems.stack("ingot", "Iron"));
        assertUnbound(() -> AddonItems.formOf((Item) null));
        assertUnbound(() -> AddonItems.formOf((ItemStack) null));
        assertUnbound(() -> AddonItems.usableFormOf(null));
        assertUnbound(() -> AddonItems.isNative(null));
        assertUnbound(() -> AddonFluids.still("Water", 1000));
        assertUnbound(() -> AddonRecipes.map("ElectricBlastFurnace"));
        assertUnbound(() -> AddonStructures.describe(new StructureProblem.Unloaded(BlockPos.ZERO)));
        // The missing binding must fail before a host can inspect the block or stack.
        assertUnbound(() -> AddonEnergy.inject(null, EnergyType.EU, null, 32, 1, false));
        assertUnbound(() -> AddonTools.matches(null, AddonTool.WRENCH));
    }

    private static void assertUnbound(Executable call) {
        var failure = assertThrows(IllegalStateException.class, call);
        assertEquals("GregTech addon platform API is not installed", failure.getMessage());
    }
}
