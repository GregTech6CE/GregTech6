package gregtech.compat.dynamic.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import gregtech.bridge.platform.Mc;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.recipe.Recipe;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class MachineDisplaySpecTest {
    @BeforeAll
    static void init() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private static Recipe sample(ItemStack in, ItemStack out) {
        return new Recipe(new ItemStack[] {in}, new ItemStack[] {out}, null, null, null, 20, 16, 0);
    }

    @Test
    void enforcesNonEmptyVariantsDefensiveCopyAndFixedCountCycle() {
        var r1 = sample(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_NUGGET));
        var r2 = sample(new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.GOLD_NUGGET));
        var mutable = new ArrayList<>(List.of(r1, r2));

        var spec = new MachineDisplaySpec(
                Mc.gregtechId("/test/template"), "test_machine", MachineRecipeMaps.ArcWelder, mutable);
        mutable.clear();

        assertEquals(2, spec.frameCount());
        assertSame(r1, spec.representative());
        assertEquals(new CycleSpec.FixedCount(2), spec.cycleSpec());

        assertThrows(
                IllegalArgumentException.class,
                () -> new MachineDisplaySpec(
                        Mc.gregtechId("/test/empty"), "test_machine", MachineRecipeMaps.ArcWelder, List.of()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new MachineDisplaySpec(
                        Mc.gregtechId("/test/blank"), "   ", MachineRecipeMaps.ArcWelder, List.of(r1)));
    }
}
