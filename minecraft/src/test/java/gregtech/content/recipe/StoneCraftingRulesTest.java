package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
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

/** Unit tests for {@link StoneCraftingRules} template metadata, codec validation, and write-time invariants. */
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
    void shapedAndShapelessCodecsAcceptCanonicalDeclarationsAndRejectConflicts() {
        // Positive cases: canonical shaped (unmirrored & mirrored) and shapeless declarations decode cleanly.
        var validSmallBricks = shapedJson("smooth_to_small_bricks", 2, 2, false);
        var smallBricksParsed =
                StoneShapedCraftingRecipe.PAYLOAD_CODEC.codec().parse(JsonOps.INSTANCE, validSmallBricks);
        assertTrue(smallBricksParsed.result().isPresent(), "canonical smooth_to_small_bricks decodes");
        var smallBricksPayload = smallBricksParsed.result().orElseThrow();
        assertEquals("smooth_to_small_bricks", smallBricksPayload.templateId());
        assertEquals(2, smallBricksPayload.width());
        assertEquals(2, smallBricksPayload.height());
        assertFalse(smallBricksPayload.allowMirror());
        var smallBricksRecipe = new StoneShapedCraftingRecipe(
                StoneCraftingRules.templateRecipeId("smooth_to_small_bricks"),
                smallBricksPayload.category(),
                smallBricksPayload.templateId(),
                smallBricksPayload.width(),
                smallBricksPayload.height(),
                smallBricksPayload.allowMirror());
        assertTrue(smallBricksRecipe.canCraftInDimensions(2, 2));
        assertFalse(smallBricksRecipe.canCraftInDimensions(1, 2));

        var validStairs = shapedJson("rocks_to_stairs", 2, 2, true);
        var stairsParsed = StoneShapedCraftingRecipe.PAYLOAD_CODEC.codec().parse(JsonOps.INSTANCE, validStairs);
        assertTrue(stairsParsed.result().isPresent(), "canonical rocks_to_stairs decodes");
        assertTrue(stairsParsed.result().orElseThrow().allowMirror());

        var validMossy = shapelessJson("mossy_from_vine", 2);
        var mossyParsed = StoneShapelessCraftingRecipe.PAYLOAD_CODEC.codec().parse(JsonOps.INSTANCE, validMossy);
        assertTrue(mossyParsed.result().isPresent(), "canonical mossy_from_vine decodes");
        assertEquals(2, mossyParsed.result().orElseThrow().ingredientCount());

        // Negative cases: conflicting allow_mirror, dimensions, ingredient_count, wrong serializer kind, unknown id.
        assertTrue(
                StoneShapedCraftingRecipe.PAYLOAD_CODEC
                        .codec()
                        .parse(JsonOps.INSTANCE, shapedJson("smooth_to_small_bricks", 2, 2, true))
                        .error()
                        .isPresent(),
                "smooth_to_small_bricks with allow_mirror=true is rejected at decode");
        assertThrows(
                IllegalArgumentException.class,
                () -> new StoneShapedCraftingRecipe(
                        null, CraftingBookCategory.BUILDING, "smooth_to_small_bricks", 2, 2, true));

        assertTrue(
                StoneShapedCraftingRecipe.PAYLOAD_CODEC
                        .codec()
                        .parse(JsonOps.INSTANCE, shapedJson("smooth_to_small_bricks", 1, 1, false))
                        .error()
                        .isPresent(),
                "smooth_to_small_bricks with 1x1 dimensions is rejected at decode");
        assertThrows(
                IllegalArgumentException.class,
                () -> new StoneShapedCraftingRecipe(
                        null, CraftingBookCategory.BUILDING, "smooth_to_small_bricks", 1, 1, false));

        assertTrue(
                StoneShapelessCraftingRecipe.PAYLOAD_CODEC
                        .codec()
                        .parse(JsonOps.INSTANCE, shapelessJson("smooth_to_small_bricks", 2))
                        .error()
                        .isPresent(),
                "stone_shapeless_crafting overriding shaped template is rejected at decode");
        assertThrows(
                IllegalArgumentException.class,
                () -> new StoneShapelessCraftingRecipe(
                        null, CraftingBookCategory.BUILDING, "smooth_to_small_bricks", 2));

        assertTrue(
                StoneShapedCraftingRecipe.PAYLOAD_CODEC
                        .codec()
                        .parse(JsonOps.INSTANCE, shapedJson("mossy_from_vine", 2, 1, false))
                        .error()
                        .isPresent(),
                "stone_shaped_crafting overriding shapeless template is rejected at decode");
        assertThrows(
                IllegalArgumentException.class,
                () -> new StoneShapedCraftingRecipe(
                        null, CraftingBookCategory.BUILDING, "mossy_from_vine", 2, 1, false));

        assertTrue(
                StoneShapelessCraftingRecipe.PAYLOAD_CODEC
                        .codec()
                        .parse(JsonOps.INSTANCE, shapelessJson("mossy_from_vine", 3))
                        .error()
                        .isPresent(),
                "mossy_from_vine with mismatched ingredient_count=3 is rejected at decode");
        assertThrows(
                IllegalArgumentException.class,
                () -> new StoneShapelessCraftingRecipe(null, CraftingBookCategory.BUILDING, "mossy_from_vine", 3));

        assertTrue(
                StoneShapedCraftingRecipe.PAYLOAD_CODEC
                        .codec()
                        .parse(JsonOps.INSTANCE, shapedJson("unknown_template", 2, 2, false))
                        .error()
                        .isPresent(),
                "unknown shaped template id is rejected at decode");
        assertTrue(
                StoneShapelessCraftingRecipe.PAYLOAD_CODEC
                        .codec()
                        .parse(JsonOps.INSTANCE, shapelessJson("unknown_template", 1))
                        .error()
                        .isPresent(),
                "unknown shapeless template id is rejected at decode");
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
                        new CraftingTemplateSlots.SlotMatcher.ExactItem(Items.COBBLESTONE),
                        CraftingTemplateSlots.SlotMatcher.EMPTY,
                        CraftingTemplateSlots.SlotMatcher.EMPTY,
                        CraftingTemplateSlots.SlotMatcher.EMPTY),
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
                        new CraftingTemplateSlots.SlotMatcher.ExactItem(Items.COBBLESTONE),
                        CraftingTemplateSlots.SlotMatcher.EMPTY,
                        CraftingTemplateSlots.SlotMatcher.EMPTY,
                        CraftingTemplateSlots.SlotMatcher.EMPTY),
                1,
                0,
                false,
                new ItemStack(Items.COBBLESTONE, 2));

        StoneCraftingRules.putEntry(rows, first);
        var error = assertThrows(IllegalStateException.class, () -> StoneCraftingRules.putEntry(rows, duplicate));
        assertEquals("Duplicate stone_crafting rule path: stone_marble/rocks_to_cobble", error.getMessage());
        assertEquals(1, rows.size());
    }

    private static JsonObject shapedJson(String template, int width, int height, boolean allowMirror) {
        var json = new JsonObject();
        json.addProperty("category", "building");
        json.addProperty("template", template);
        json.addProperty("width", width);
        json.addProperty("height", height);
        json.addProperty("allow_mirror", allowMirror);
        return json;
    }

    private static JsonObject shapelessJson(String template, int ingredientCount) {
        var json = new JsonObject();
        json.addProperty("category", "building");
        json.addProperty("template", template);
        json.addProperty("ingredient_count", ingredientCount);
        return json;
    }
}
