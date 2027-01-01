package gregtech.compat.dynamic.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class SyntheticRecipeFactoryTest {
    @BeforeAll
    static void init() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void missingRequiredCandidatesNeverBecomeFreeSlots() {
        for (var missing : List.of(new SlotSpec.Candidates(List.of(), false), SlotSpec.Exact.of(ItemStack.EMPTY))) {
            var slots = List.<SlotSpec>of(SlotSpec.Exact.of(new ItemStack(Items.IRON_INGOT)), missing);
            for (GridShape shape : List.of(GridShape.shapeless(2), GridShape.shaped(2, 1))) {
                var spec = new CraftingDisplaySpec(
                        Mc.gregtechId("test/missing"),
                        "test",
                        shape,
                        shape instanceof GridShape.Shaped ? GridShape.toNineGrid(2, 1, slots, SlotSpec.EMPTY) : slots,
                        new ItemStack(Items.IRON_NUGGET),
                        List.of(),
                        TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                        false,
                        true,
                        null,
                        null);
                assertNull(SyntheticRecipeFactory.create(spec));
            }
        }
    }

    @Test
    void deduplicatesIndependentStacksButNotSynchronizedFrames() {
        var iron = new ItemStack(Items.IRON_INGOT);
        var pair = iron.copyWithCount(2);
        var marked = iron.copy();
        StackData.putString(marked, "sample", "marked");
        var seen = StackCompat.createTypeAndDataSet();
        assertTrue(seen.add(iron));
        assertFalse(seen.add(pair));
        assertTrue(seen.add(marked));

        var raw = List.of(ItemStack.EMPTY, iron, marked, iron.copy(), pair, pair.copy(), marked.copy());
        var expected = List.of(iron, marked, pair);
        var candidates = new SlotSpec.Candidates(raw, false);
        assertEquals(expected, candidates.stacks());
        assertEquals(expected, new SlotSpec.Tag(net.minecraft.tags.ItemTags.PLANKS, raw, false).previewStacks());
        assertEquals(expected, new SlotSpec.Cycled(0, raw, false).indexStacks());
        var frames = new CycleSpec.CorrelatedFrames(List.of(
                new CycleSpec.CorrelatedFrames.Frame(List.of(iron), new ItemStack(Items.IRON_NUGGET)),
                new CycleSpec.CorrelatedFrames.Frame(List.of(iron.copy()), new ItemStack(Items.IRON_BLOCK))));
        assertEquals(2, frames.frameCount());

        var spec = new CraftingDisplaySpec(
                Mc.gregtechId("test/unit_candidates"),
                "test",
                GridShape.shapeless(1),
                List.of(candidates),
                new ItemStack(Items.IRON_NUGGET),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                null);
        var backing = assertInstanceOf(ShapelessRecipe.class, SyntheticRecipeFactory.create(spec));
        var items = backing.getIngredients().get(0).getItems();
        assertEquals(2, items.length);
        assertTrue(ItemStack.matches(iron, items[0]));
        assertTrue(ItemStack.matches(marked, items[1]));
    }

    @Test
    void buildsCompactShapedAndFullGridShapedRecipesPreservingTagIngredients() {
        var stickTag = TagKey.create(Registries.ITEM, Mc.id("forge", "rods/wooden"));
        var compactGrid = GridShape.toNineGrid(
                2,
                2,
                List.of(
                        SlotSpec.Exact.of(new ItemStack(Items.IRON_INGOT)),
                        SlotSpec.EMPTY,
                        SlotSpec.EMPTY,
                        new SlotSpec.Tag(stickTag, List.of(new ItemStack(Items.STICK)), false)),
                SlotSpec.EMPTY);
        var compactSpec = new CraftingDisplaySpec(
                Mc.gregtechId("test/compact_shaped"),
                "manual_tools",
                GridShape.shaped(2, 2),
                compactGrid,
                new ItemStack(Items.IRON_HOE),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                null);

        var recipe = SyntheticRecipeFactory.create(compactSpec);
        var shaped = assertInstanceOf(ShapedRecipe.class, recipe);
        assertEquals(2, shaped.getWidth());
        assertEquals(2, shaped.getHeight());
        assertEquals(4, shaped.getIngredients().size());
        assertTrue(shaped.getIngredients().get(0).test(new ItemStack(Items.IRON_INGOT)));
        assertTrue(shaped.getIngredients().get(1).isEmpty());
        var tagKind = CraftingRecipeCompat.inspectPlainIngredient(
                shaped.getIngredients().get(3), id -> false);
        assertEquals(new CraftingRecipeCompat.PlainIngredientKind.SingleTag(stickTag.location()), tagKind);

        var pinnedGrid = new ArrayList<>(Collections.nCopies(9, SlotSpec.EMPTY));
        pinnedGrid.set(4, SlotSpec.Exact.of(new ItemStack(Items.IRON_BLOCK)));
        var pinnedSpec = new CraftingDisplaySpec(
                Mc.gregtechId("test/pinned_1toy"),
                "form_conversion",
                new GridShape.Shaped(1, 1, true),
                pinnedGrid,
                new ItemStack(Items.IRON_INGOT, 9),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                true,
                true,
                null,
                null);

        var pinned = assertInstanceOf(ShapedRecipe.class, SyntheticRecipeFactory.create(pinnedSpec));
        assertEquals(3, pinned.getWidth());
        assertEquals(3, pinned.getHeight());
        assertTrue(pinned.getIngredients().get(0).isEmpty());
        assertFalse(pinned.getIngredients().get(4).isEmpty());
        assertTrue(pinned.getIngredients().get(4).test(new ItemStack(Items.IRON_BLOCK)));
    }

    @Test
    void respectsTransferPoliciesAndDisplayOnlyMarkerContract() {
        var shapelessFull = new CraftingDisplaySpec(
                Mc.gregtechId("test/shapeless_full"),
                "manual_tools",
                GridShape.shapeless(2),
                List.of(
                        SlotSpec.Exact.of(new ItemStack(Items.IRON_INGOT)),
                        SlotSpec.Exact.of(new ItemStack(Items.STICK))),
                new ItemStack(Items.IRON_SHOVEL),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                null);
        var shapeless = assertInstanceOf(ShapelessRecipe.class, SyntheticRecipeFactory.create(shapelessFull));
        assertEquals(2, shapeless.getIngredients().size());

        var displayOnly = new CraftingDisplaySpec(
                Mc.gregtechId("test/display_only"),
                "electric_tools",
                GridShape.shapeless(1),
                List.of(SlotSpec.Exact.of(new ItemStack(Items.IRON_INGOT))),
                new ItemStack(Items.IRON_INGOT),
                List.of(),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                null,
                null);
        assertNull(SyntheticRecipeFactory.create(displayOnly));

        var marker = SyntheticRecipeFactory.createDisplayOnlyMarker(displayOnly.id());
        assertNotNull(marker);
        assertFalse(marker.canCraftInDimensions(3, 3));
        assertFalse(marker.canCraftInDimensions(2, 2));
        assertTrue(marker.getIngredients().isEmpty());
    }

    @Test
    void clampsShapedOriginWithin3x3BoundsForEdgeAlignedNonEmptySlots() {
        var bottomRightGrid = new ArrayList<>(Collections.nCopies(9, SlotSpec.EMPTY));
        bottomRightGrid.set(8, SlotSpec.Exact.of(new ItemStack(Items.DIAMOND)));
        var bottomRightSpec = new CraftingDisplaySpec(
                Mc.gregtechId("test/edge_bottom_right"),
                "manual_tools",
                GridShape.shaped(2, 2),
                bottomRightGrid,
                new ItemStack(Items.IRON_NUGGET),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                null);
        var bottomRightRecipe = assertInstanceOf(ShapedRecipe.class, SyntheticRecipeFactory.create(bottomRightSpec));
        assertEquals(2, bottomRightRecipe.getWidth());
        assertEquals(2, bottomRightRecipe.getHeight());
        assertTrue(bottomRightRecipe.getIngredients().get(0).isEmpty());
        assertTrue(bottomRightRecipe.getIngredients().get(1).isEmpty());
        assertTrue(bottomRightRecipe.getIngredients().get(2).isEmpty());
        assertTrue(bottomRightRecipe.getIngredients().get(3).test(new ItemStack(Items.DIAMOND)));

        var topRightGrid = new ArrayList<>(Collections.nCopies(9, SlotSpec.EMPTY));
        topRightGrid.set(2, SlotSpec.Exact.of(new ItemStack(Items.GOLD_INGOT)));
        var topRightSpec = new CraftingDisplaySpec(
                Mc.gregtechId("test/edge_top_right"),
                "manual_tools",
                GridShape.shaped(2, 2),
                topRightGrid,
                new ItemStack(Items.GOLD_NUGGET),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                null);
        var topRightRecipe = assertInstanceOf(ShapedRecipe.class, SyntheticRecipeFactory.create(topRightSpec));
        assertEquals(2, topRightRecipe.getWidth());
        assertEquals(2, topRightRecipe.getHeight());
        assertTrue(topRightRecipe.getIngredients().get(0).isEmpty());
        assertTrue(topRightRecipe.getIngredients().get(1).test(new ItemStack(Items.GOLD_INGOT)));
        assertTrue(topRightRecipe.getIngredients().get(2).isEmpty());
        assertTrue(topRightRecipe.getIngredients().get(3).isEmpty());
    }
}
