package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import gregtech.bridge.platform.Mc;
import gregtech.content.block.stone.StoneType;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link StoneCraftingRules} template metadata and payload invariants. */
final class StoneCraftingRulesTest {
    @BeforeAll
    static void init() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void templateIdRoundTripAndUnrelatedPrefixRejection() {
        var cobbleId = StoneCraftingRules.templateRecipeId("rocks_to_cobble");
        assertEquals("gt6ce:stone_crafting/rocks_to_cobble", cobbleId.toString());
        assertEquals("rocks_to_cobble", StoneCraftingRules.templateIdFromRecipeId(cobbleId));
        assertNull(StoneCraftingRules.templateIdFromRecipeId(Mc.gregtechId("stone/stone_marble/rocks_to_cobble")));
        assertNull(StoneCraftingRules.templateIdFromRecipeId(null));
    }

    @Test
    void payloadValidationRejectsOutOfRangeDimensionsAndCounts() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new StoneShapedCraftingRecipe.Payload(CraftingBookCategory.BUILDING, "bad", 0, 1, false));
        assertThrows(
                IllegalArgumentException.class,
                () -> new StoneShapedCraftingRecipe.Payload(CraftingBookCategory.BUILDING, "bad", 4, 1, false));
        assertThrows(
                IllegalArgumentException.class,
                () -> new StoneShapelessCraftingRecipe.Payload(CraftingBookCategory.BUILDING, "bad", 0));
        assertThrows(
                IllegalArgumentException.class,
                () -> new StoneShapelessCraftingRecipe.Payload(CraftingBookCategory.BUILDING, "bad", 10));
    }

    @Test
    void putEntryRejectsDuplicateRulePathsAtWriteTime() {
        var rows = new LinkedHashMap<String, StoneCraftingRules.Entry>();
        var first = new StoneCraftingRules.Entry(
                Mc.gregtechId("stone/stone_marble/rocks_to_cobble"),
                "stone_marble/rocks_to_cobble",
                "rocks_to_cobble",
                StoneType.MARBLE,
                false,
                false,
                2,
                2,
                List.of(
                        new StoneCraftingRules.SlotMatcher.ExactItem(Items.COBBLESTONE),
                        StoneCraftingRules.SlotMatcher.EMPTY,
                        StoneCraftingRules.SlotMatcher.EMPTY,
                        StoneCraftingRules.SlotMatcher.EMPTY),
                1,
                0,
                false,
                new ItemStack(Items.COBBLESTONE));
        var duplicate = new StoneCraftingRules.Entry(
                Mc.gregtechId("stone/stone_marble/rocks_to_cobble"),
                "stone_marble/rocks_to_cobble",
                "rocks_to_cobble",
                StoneType.MARBLE,
                false,
                false,
                2,
                2,
                List.of(
                        new StoneCraftingRules.SlotMatcher.ExactItem(Items.COBBLESTONE),
                        StoneCraftingRules.SlotMatcher.EMPTY,
                        StoneCraftingRules.SlotMatcher.EMPTY,
                        StoneCraftingRules.SlotMatcher.EMPTY),
                1,
                0,
                false,
                new ItemStack(Items.COBBLESTONE, 2));

        StoneCraftingRules.putEntry(rows, first);
        var error = assertThrows(IllegalStateException.class, () -> StoneCraftingRules.putEntry(rows, duplicate));
        assertEquals("Duplicate stone_crafting rule path: stone_marble/rocks_to_cobble", error.getMessage());
        assertEquals(1, rows.size());
    }
}
