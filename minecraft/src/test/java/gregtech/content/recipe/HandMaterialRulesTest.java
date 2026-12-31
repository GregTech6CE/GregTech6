package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.compat.common.dynamic.DynamicTestBootstrap;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link HandMaterialRules} write-time rule invariants. */
final class HandMaterialRulesTest {
    @BeforeAll
    static void init() {
        DynamicTestBootstrap.ensureBootstrapped();
    }

    @Test
    void emptyRequiredCandidateListSuppressesTheWholeRule() {
        var rows = new LinkedHashMap<String, HandMaterialRules.Entry>();
        var choice = new HandMaterialRules.SlotMatcher.Choice(null, Items.IRON_INGOT, List.of(), null);
        HandMaterialRules.putEntry(
                rows,
                new HandMaterialRules.Entry(
                        Mc.gregtechId("hand_material/craft/test/iron"),
                        "craft/test/iron",
                        "craft/test",
                        new GTMaterial(1, "Iron", "Iron", 0xFFFFFF),
                        true,
                        2,
                        1,
                        List.of(new HandMaterialRules.SlotMatcher.ExactItem(Items.STICK), choice),
                        2,
                        0,
                        false,
                        new ItemStack(Items.IRON_NUGGET)));
        assertEquals(0, rows.size());
    }

    @Test
    void putEntryRejectsDuplicateRulePathsAtWriteTime() {
        var rows = new LinkedHashMap<String, HandMaterialRules.Entry>();
        var iron = new GTMaterial(1, "Iron", "Iron", 0xFFFFFF);
        var first = new HandMaterialRules.Entry(
                Mc.gregtechId("hand_material/craft/test/iron"),
                "craft/test/iron",
                "craft/test",
                iron,
                false,
                0,
                0,
                List.of(new HandMaterialRules.SlotMatcher.ExactItem(Items.IRON_INGOT)),
                1,
                0,
                false,
                new ItemStack(Items.IRON_NUGGET));
        var duplicate = new HandMaterialRules.Entry(
                Mc.gregtechId("hand_material/craft/test/iron"),
                "craft/test/iron",
                "craft/test",
                iron,
                false,
                0,
                0,
                List.of(new HandMaterialRules.SlotMatcher.ExactItem(Items.IRON_INGOT)),
                1,
                0,
                false,
                new ItemStack(Items.IRON_NUGGET, 2));

        HandMaterialRules.putEntry(rows, first);
        var error = assertThrows(IllegalStateException.class, () -> HandMaterialRules.putEntry(rows, duplicate));
        assertEquals("Duplicate hand_material rule path: craft/test/iron", error.getMessage());
        assertEquals(1, rows.size());
    }
}
