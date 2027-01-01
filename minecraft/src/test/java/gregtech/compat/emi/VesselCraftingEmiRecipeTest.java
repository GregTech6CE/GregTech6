package gregtech.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTShapelessCraftingRecipe;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.recipe.RecipeLookupCompat.CraftingEntry;
import gregtech.bridge.stack.StackData;
import gregtech.content.recipe.FiniteBottleFillingRecipe;
import gregtech.content.recipe.QuarterFluidCraftingIngredient;
import gregtech.content.recipe.ToolShapedRecipe;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

final class VesselCraftingEmiRecipeTest {
    static boolean emiAvailable() {
        return VesselCraftingEmiRecipeTest.class.getResource("/dev/emi/emi/api/stack/EmiStack.class") != null;
    }

    @BeforeAll
    static void init() {
        UnifiedCraftingEmiAdapterTest.initBootstrap();
    }

    @Test
    void mapsTopLeft2x2SlotsToCroppedCraftingInput() {
        // 3x3 slots 0, 1, 3, 4 crop to a 2x2 CraftingInput (length 4) at left=0, top=0.
        assertEquals(0, CraftingRecipeCompat.croppedSlotIndex(0, 3, 0, 0, 2, 2));
        assertEquals(1, CraftingRecipeCompat.croppedSlotIndex(1, 3, 0, 0, 2, 2));
        assertEquals(2, CraftingRecipeCompat.croppedSlotIndex(3, 3, 0, 0, 2, 2));
        assertEquals(3, CraftingRecipeCompat.croppedSlotIndex(4, 3, 0, 0, 2, 2));
        assertEquals(-1, CraftingRecipeCompat.croppedSlotIndex(2, 3, 0, 0, 2, 2));
        assertEquals(-1, CraftingRecipeCompat.croppedSlotIndex(5, 3, 0, 0, 2, 2));
    }

    @Test
    void mapsOffsetCroppedSlotsAndRejectsOutOfBounds() {
        // 2x2 recipe shifted to bottom-right (left=1, top=1): 3x3 slots 4, 5, 7, 8 -> 0, 1, 2, 3.
        assertEquals(0, CraftingRecipeCompat.croppedSlotIndex(4, 3, 1, 1, 2, 2));
        assertEquals(1, CraftingRecipeCompat.croppedSlotIndex(5, 3, 1, 1, 2, 2));
        assertEquals(2, CraftingRecipeCompat.croppedSlotIndex(7, 3, 1, 1, 2, 2));
        assertEquals(3, CraftingRecipeCompat.croppedSlotIndex(8, 3, 1, 1, 2, 2));
        assertEquals(-1, CraftingRecipeCompat.croppedSlotIndex(0, 3, 1, 1, 2, 2));
        assertEquals(-1, CraftingRecipeCompat.croppedSlotIndex(3, 3, 1, 1, 2, 2));
    }

    @Test
    void matchesVesselStackRespectsItemAndSubtypeKey() {
        var waterBucket = new ItemStack(Items.WATER_BUCKET);
        var lavaBucket = new ItemStack(Items.LAVA_BUCKET);
        assertTrue(EmiDynamicSupport.matchesVesselStack(waterBucket, new ItemStack(Items.WATER_BUCKET)));
        assertFalse(EmiDynamicSupport.matchesVesselStack(waterBucket, lavaBucket));
        assertFalse(EmiDynamicSupport.matchesVesselStack(ItemStack.EMPTY, waterBucket));

        var taggedA = new ItemStack(Items.BUCKET);
        var tagA = new CompoundTag();
        tagA.putString("fluid", "water");
        StackData.write(taggedA, tagA);
        var taggedB = new ItemStack(Items.BUCKET);
        var tagB = new CompoundTag();
        tagB.putString("fluid", "oil");
        StackData.write(taggedB, tagB);
        assertTrue(EmiDynamicSupport.matchesVesselStack(taggedA, taggedA.copy()));
        assertFalse(EmiDynamicSupport.matchesVesselStack(taggedA, taggedB));
    }

    @Test
    @EnabledIf("emiAvailable")
    void bottleFillingReusesCachedVesselRemaindersWithoutAliasingAndSkipsBottleSlots() {
        WithEmi.checkBottleFillingCacheReuseAndIsolation();
    }

    @Test
    @EnabledIf("emiAvailable")
    void toolShapedRecipeDoesNotPoisonSubsequentRecipesSharingQuarterFluidIngredient() {
        WithEmi.checkToolShapedNonPoisoning();
    }

    @Test
    @EnabledIf("emiAvailable")
    void unknownCustomCraftingRecipePreservesNonVesselCustomRemainders() {
        WithEmi.checkUnknownCustomRecipeRemainderPreserved();
    }

    // JUnit verifies the outer class before evaluating @EnabledIf, even without EMI installed.
    private static final class WithEmi {
        private static final class RecordingRegistry {
            final List<VesselCraftingEmiRecipe> added = new ArrayList<>();
            final EmiRegistry proxy = (EmiRegistry) Proxy.newProxyInstance(
                    EmiRegistry.class.getClassLoader(),
                    new Class<?>[] {EmiRegistry.class},
                    (p, method, args) -> switch (method.getName()) {
                        case "addRecipe" -> {
                            added.add((VesselCraftingEmiRecipe) args[0]);
                            yield null;
                        }
                        case "removeRecipes" -> null;
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }

        private static final class TestToolShapedRecipe extends ToolShapedRecipe {
            private final boolean drainVessel;
            int remainingCalls;

            TestToolShapedRecipe(ShapedRecipe base, boolean drainVessel) {
                super(base, false);
                this.drainVessel = drainVessel;
            }

            @Override
            protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
                remainingCalls++;
                var remains = NonNullList.withSize(grid.size(), ItemStack.EMPTY);
                if (drainVessel && !grid.getItem(0).isEmpty()) {
                    remains.set(0, new ItemStack(Items.BUCKET));
                }
                return remains;
            }
        }

        private static final class UnknownCustomVesselRecipe extends GTShapelessCraftingRecipe {
            UnknownCustomVesselRecipe(ShapelessRecipe base) {
                super(base);
            }

            @Override
            protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
                var remains = NonNullList.withSize(grid.size(), ItemStack.EMPTY);
                if (!grid.getItem(0).isEmpty()) {
                    remains.set(0, new ItemStack(Items.BUCKET));
                }
                if (grid.getItem(1).is(Items.STICK)) {
                    remains.set(1, new ItemStack(Items.BAMBOO));
                }
                return remains;
            }

            @Override
            public RecipeSerializer<?> getSerializer() {
                return RecipeSerializer.SHAPELESS_RECIPE;
            }
        }

        static void checkBottleFillingCacheReuseAndIsolation() {
            var vesselIng = Ingredient.of(Items.WATER_BUCKET, Items.LAVA_BUCKET);
            var bottleIng = Ingredient.of(Items.GLASS_BOTTLE);
            var custom = new FiniteBottleFillingRecipe.ContainerIngredient("Water");

            var id1 = Mc.gregtechId("test/bottle_fill_x1");
            var id2 = Mc.gregtechId("test/bottle_fill_x2");
            var base1 = RecipeLookupCompat.shapeless(
                    id1,
                    "",
                    CraftingBookCategory.MISC,
                    new ItemStack(Items.POTION, 1),
                    NonNullList.of(Ingredient.EMPTY, vesselIng, bottleIng));
            var base2 = RecipeLookupCompat.shapeless(
                    id2,
                    "",
                    CraftingBookCategory.MISC,
                    new ItemStack(Items.POTION, 2),
                    NonNullList.of(Ingredient.EMPTY, vesselIng, bottleIng, bottleIng));

            var calls1 = new AtomicInteger();
            var calls2 = new AtomicInteger();
            var recipe1 = spy(new FiniteBottleFillingRecipe(base1));
            var recipe2 = spy(new FiniteBottleFillingRecipe(base2));
            doAnswer(inv -> {
                        calls1.incrementAndGet();
                        var remains = NonNullList.withSize(9, ItemStack.EMPTY);
                        remains.set(0, new ItemStack(Items.BUCKET));
                        return remains;
                    })
                    .when(recipe1)
                    .getRemainingItems(any());
            doAnswer(inv -> {
                        calls2.incrementAndGet();
                        var remains = NonNullList.withSize(9, ItemStack.EMPTY);
                        remains.set(0, new ItemStack(Items.BUCKET));
                        return remains;
                    })
                    .when(recipe2)
                    .getRemainingItems(any());

            var registry = new RecordingRegistry();
            try (var compat = mockStatic(CraftingRecipeCompat.class, CALLS_REAL_METHODS)) {
                compat.when(() -> CraftingRecipeCompat.customIngredientOf(vesselIng))
                        .thenReturn(custom);
                VesselCraftingEmiRecipe.registerEntries(
                        registry.proxy,
                        List.of(new CraftingEntry(id1, recipe1), new CraftingEntry(id2, recipe2)),
                        RegistryAccess.EMPTY);
            }

            assertEquals(2, registry.added.size());
            // Recipe 1 probes only the 2 vessel candidates (skipping the glass bottle slot);
            // recipe 2 reuses the cached vessel stacks and skips all bottle slots completely.
            assertEquals(2, calls1.get(), "First bottle-filling recipe should only probe vessel candidates");
            assertEquals(0, calls2.get(), "Second bottle-filling recipe should hit reload-scoped vessel cache");

            var slot1 = registry.added.get(0).getInputs().get(0);
            var slot2 = registry.added.get(1).getInputs().get(0);
            assertEquals(2, slot1.getEmiStacks().size());
            assertEquals(2, slot2.getEmiStacks().size());
            for (int i = 0; i < 2; i++) {
                EmiStack s1 = slot1.getEmiStacks().get(i);
                EmiStack s2 = slot2.getEmiStacks().get(i);
                assertNotSame(s1, s2, "Cached EmiStacks must be copied per recipe");
                assertTrue(s1.getRemainder().getItemStack().is(Items.BUCKET));
                assertTrue(s2.getRemainder().getItemStack().is(Items.BUCKET));
            }
            slot1.getEmiStacks().get(0).setAmount(7);
            assertEquals(1, slot2.getEmiStacks().get(0).getAmount(), "Mutating one recipe's EmiStack must not alias");
        }

        static void checkToolShapedNonPoisoning() {
            var vesselIng = Ingredient.of(Items.WATER_BUCKET, Items.LAVA_BUCKET);
            var stickIng = Ingredient.of(Items.STICK);
            var custom = new QuarterFluidCraftingIngredient("Oil_Olive");

            var idBad = Mc.gregtechId("test/torch_unmatched");
            var idGood = Mc.gregtechId("test/torch_matched");
            var baseBad = RecipeLookupCompat.shaped(
                    idBad,
                    "",
                    CraftingBookCategory.MISC,
                    2,
                    1,
                    NonNullList.of(Ingredient.EMPTY, vesselIng, stickIng),
                    new ItemStack(Items.TORCH, 2));
            var baseGood = RecipeLookupCompat.shaped(
                    idGood,
                    "",
                    CraftingBookCategory.MISC,
                    2,
                    1,
                    NonNullList.of(Ingredient.EMPTY, vesselIng, stickIng),
                    new ItemStack(Items.TORCH, 4));

            var bad = new TestToolShapedRecipe(baseBad, false);
            var good = new TestToolShapedRecipe(baseGood, true);

            var registry = new RecordingRegistry();
            try (var compat = mockStatic(CraftingRecipeCompat.class, CALLS_REAL_METHODS)) {
                compat.when(() -> CraftingRecipeCompat.customIngredientOf(vesselIng))
                        .thenReturn(custom);
                VesselCraftingEmiRecipe.registerEntries(
                        registry.proxy,
                        List.of(new CraftingEntry(idBad, bad), new CraftingEntry(idGood, good)),
                        RegistryAccess.EMPTY);
            }

            assertEquals(2, registry.added.size());
            assertTrue(bad.remainingCalls > 0);
            assertTrue(good.remainingCalls > 0, "ToolShapedRecipe must not reuse cached vessel remainders");
            var goodVessel = registry.added.get(1).getInputs().get(0);
            for (var stack : goodVessel.getEmiStacks()) {
                assertTrue(
                        stack.getRemainder().getItemStack().is(Items.BUCKET),
                        "Second ToolShapedRecipe must keep its drained vessel remainder");
            }
        }

        static void checkUnknownCustomRecipeRemainderPreserved() {
            var vesselIng = Ingredient.of(Items.WATER_BUCKET, Items.LAVA_BUCKET);
            var stickIng = Ingredient.of(Items.STICK);
            var custom = new FiniteBottleFillingRecipe.ContainerIngredient("Water");

            var id = Mc.gregtechId("test/unknown_custom_vessel");
            var base = RecipeLookupCompat.shapeless(
                    id,
                    "",
                    CraftingBookCategory.MISC,
                    new ItemStack(Items.TORCH, 1),
                    NonNullList.of(Ingredient.EMPTY, vesselIng, stickIng));
            var recipe = new UnknownCustomVesselRecipe(base);

            var registry = new RecordingRegistry();
            try (var compat = mockStatic(CraftingRecipeCompat.class, CALLS_REAL_METHODS)) {
                compat.when(() -> CraftingRecipeCompat.customIngredientOf(vesselIng))
                        .thenReturn(custom);
                VesselCraftingEmiRecipe.registerEntries(
                        registry.proxy, List.of(new CraftingEntry(id, recipe)), RegistryAccess.EMPTY);
            }

            assertEquals(1, registry.added.size());
            EmiRecipe registered = registry.added.get(0);
            var vesselSlot = registered.getInputs().get(0);
            var stickSlot = registered.getInputs().get(1);
            assertTrue(
                    vesselSlot
                            .getEmiStacks()
                            .get(0)
                            .getRemainder()
                            .getItemStack()
                            .is(Items.BUCKET),
                    "Vessel slot remainder must be preserved");
            assertTrue(
                    stickSlot
                            .getEmiStacks()
                            .get(0)
                            .getRemainder()
                            .getItemStack()
                            .is(Items.BAMBOO),
                    "Unknown custom CraftingRecipe subclass must not drop non-vessel custom remainders");
        }
    }
}
