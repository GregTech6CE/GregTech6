package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;

import gregtech.api.mod.ModData;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.material.Materials;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for lazy building, invalidation, and thread safety of {@link ShapelessRecipeTooltipIndex}. */
final class ShapelessRecipeTooltipIndexTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this worker may already have bound loader presence.
        }
        MaterialPrefixes.bootstrap();
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
    }

    @Test
    void rebuildDefersWorkUntilFirstQueryAndClearsRecipeDerivedEntriesOnReset() {
        var iron = Materials.Iron.resolve();
        var ingotForm = FormIdentity.item(MaterialPrefix.ingot, iron);
        var nuggetForm = FormIdentity.item(MaterialPrefix.nugget, iron);

        var working = CraftingRecipeCompat.newScratchRecipeManager(RegistryAccess.EMPTY);
        var recipeId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/shapeless_tooltip_iron_nugget");
        var inputs = NonNullList.of(Ingredient.EMPTY, Ingredient.of(new ItemStack(Items.IRON_INGOT, 3)));
        var batch = RecipeLookupCompat.MutableBatch.empty();
        batch.add(
                recipeId,
                RecipeLookupCompat.shapeless(
                        recipeId, "", CraftingBookCategory.MISC, new ItemStack(Items.IRON_NUGGET, 1), inputs));
        batch.replaceUnique(working);

        try (var equivalence = mockStatic(MaterialEquivalence.class)) {
            equivalence
                    .when(() -> MaterialEquivalence.pureForm(any(ItemStack.class)))
                    .thenAnswer(inv -> {
                        ItemStack stack = inv.getArgument(0);
                        if (stack.is(Items.IRON_INGOT)) return ingotForm;
                        if (stack.is(Items.IRON_NUGGET)) return nuggetForm;
                        return null;
                    });

            ShapelessRecipeTooltipIndex.rebuild(working, RegistryAccess.EMPTY);
            assertFalse(ShapelessRecipeTooltipIndex.isBuilt(), "rebuild must defer scanning until first read");

            // Built-in prefix chain (1) and recipe-derived shapeless count (3) both materialize on first read.
            assertEquals(List.of(1, 3), ShapelessRecipeTooltipIndex.inputAmounts(MaterialPrefix.nugget, iron));
            assertTrue(ShapelessRecipeTooltipIndex.isBuilt(), "first query must materialize the index");
            assertTrue(ShapelessRecipeTooltipIndex.inputAmounts(null, iron).isEmpty());
            assertTrue(ShapelessRecipeTooltipIndex.inputAmounts(MaterialPrefix.nugget, null)
                    .isEmpty());

            var view = ShapelessRecipeTooltipIndex.debugView();
            assertFalse(view.isEmpty());
            assertThrows(UnsupportedOperationException.class, () -> view.put("x", List.of(1)));

            // Resetting to null clears recipe-derived entries while keeping built-in chains intact.
            ShapelessRecipeTooltipIndex.rebuild(null, null);
            assertFalse(ShapelessRecipeTooltipIndex.isBuilt(), "resetting must clear materialized snapshot");
            assertEquals(List.of(1), ShapelessRecipeTooltipIndex.inputAmounts(MaterialPrefix.nugget, iron));
        } finally {
            ShapelessRecipeTooltipIndex.rebuild(null, null);
        }
    }

    @Test
    void concurrentRebuildAndQueriesNeverObserveTransientEmptyMap() throws InterruptedException {
        var emptyManager = CraftingRecipeCompat.newScratchRecipeManager(RegistryAccess.EMPTY);
        var start = new CountDownLatch(1);
        var failed = new AtomicBoolean(false);
        var iron = Materials.Iron.resolve();
        var writer = new Thread(() -> {
            try {
                start.await();
                for (int i = 0; i < 40; i++) {
                    ShapelessRecipeTooltipIndex.rebuild(emptyManager, RegistryAccess.EMPTY);
                    ShapelessRecipeTooltipIndex.rebuild(null, null);
                }
            } catch (Throwable t) {
                failed.set(true);
            }
        });
        var reader = new Thread(() -> {
            try {
                start.await();
                for (int i = 0; i < 200; i++) {
                    var amounts = ShapelessRecipeTooltipIndex.inputAmounts(MaterialPrefix.nugget, iron);
                    if (!amounts.equals(List.of(1))) {
                        failed.set(true);
                        break;
                    }
                }
            } catch (Throwable t) {
                failed.set(true);
            }
        });
        try {
            ShapelessRecipeTooltipIndex.rebuild(emptyManager, RegistryAccess.EMPTY);
            writer.start();
            reader.start();
            start.countDown();
            writer.join(10_000);
            reader.join(10_000);
            assertFalse(failed.get(), "reader must never observe a transient empty snapshot during concurrent rebuild");
        } finally {
            ShapelessRecipeTooltipIndex.rebuild(null, null);
        }
    }
}
