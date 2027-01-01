package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.compat.common.dynamic.DynamicTestBootstrap;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link OriginalHandCraftingRules} write-time rule invariants and template metadata. */
final class OriginalHandCraftingRulesTest {
    @BeforeAll
    static void init() {
        DynamicTestBootstrap.ensureBootstrapped();
    }

    @Test
    void templateIdRoundTripAndDisabledMaterialNormalization() {
        var wireId = OriginalHandCraftingRules.templateRecipeId("wire");
        assertEquals("gt6ce:original_hand_crafting/wire", wireId.toString());
        assertEquals("wire", OriginalHandCraftingRules.templateIdFromRecipeId(wireId));
        assertNull(OriginalHandCraftingRules.templateIdFromRecipeId(Mc.gregtechId("hand/wire/copper")));
        assertTrue(OriginalHandCraftingRules.isElectricToolHeadTemplate("tool_head/chainsaw"));
        assertTrue(OriginalHandCraftingRules.isElectricToolHeadTemplate("tool_head/drill/plate"));
        assertFalse(OriginalHandCraftingRules.isElectricToolHeadTemplate("wire"));

        var disabled = OriginalHandCraftingRules.normalizeDisabledMaterials(List.of(" Bronze ", "", "Steel"));
        var bronze = new GTMaterial(1, "Bronze", "Bronze", 0xFFFFFF);
        var copper = new GTMaterial(2, "Copper", "Copper", 0xFFFFFF);
        assertTrue(OriginalHandCraftingRules.isMaterialDisabled(bronze, disabled));
        assertFalse(OriginalHandCraftingRules.isMaterialDisabled(copper, disabled));
    }

    @Test
    void putEntryRejectsDuplicateRulePathsAtWriteTime() {
        var rows = new LinkedHashMap<String, OriginalHandCraftingRules.Entry>();
        var iron = new GTMaterial(1, "Iron", "Iron", 0xFFFFFF);
        var first = new OriginalHandCraftingRules.Entry(
                Mc.gregtechId("hand/rod/ingot/iron"),
                "rod/ingot/iron",
                "rod/ingot",
                iron,
                2,
                2,
                List.of(
                        new OriginalHandCraftingRules.SlotMatcher.ExactItem(Items.IRON_INGOT),
                        OriginalHandCraftingRules.SlotMatcher.EMPTY,
                        OriginalHandCraftingRules.SlotMatcher.EMPTY,
                        OriginalHandCraftingRules.SlotMatcher.EMPTY),
                1,
                0,
                false,
                new ItemStack(Items.STICK));
        var duplicate = new OriginalHandCraftingRules.Entry(
                Mc.gregtechId("hand/rod/ingot/iron"),
                "rod/ingot/iron",
                "rod/ingot",
                iron,
                2,
                2,
                List.of(
                        new OriginalHandCraftingRules.SlotMatcher.ExactItem(Items.IRON_INGOT),
                        OriginalHandCraftingRules.SlotMatcher.EMPTY,
                        OriginalHandCraftingRules.SlotMatcher.EMPTY,
                        OriginalHandCraftingRules.SlotMatcher.EMPTY),
                1,
                0,
                false,
                new ItemStack(Items.STICK, 2));

        OriginalHandCraftingRules.putEntry(rows, first);
        var error =
                assertThrows(IllegalStateException.class, () -> OriginalHandCraftingRules.putEntry(rows, duplicate));
        assertEquals("Duplicate original_hand_crafting rule path: rod/ingot/iron", error.getMessage());
        assertEquals(1, rows.size());
    }
}
