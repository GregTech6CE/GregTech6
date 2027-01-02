package gregtech.compat.common.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.platform.Mc;
import gregtech.content.data.MaterialPrefixes;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class DynamicLookupRegistryTest {
    @BeforeAll
    static void init() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
    }

    private static CraftingDisplaySpec spec(String path, String familyId) {
        return new CraftingDisplaySpec(
                Mc.gregtechId(path),
                familyId,
                GridShape.shapeless(1),
                List.of(SlotSpec.Exact.of(new ItemStack(Items.IRON_INGOT))),
                new ItemStack(Items.IRON_NUGGET, 9),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                null);
    }

    private static DynamicRecipeFamily stubFamily(
            String id,
            @Nullable ResourceLocation hiddenId,
            List<CraftingDisplaySpec> statics,
            DynamicRecipeFamily.LookupResult lookupResult,
            @Nullable AtomicInteger invalidations) {
        return new DynamicRecipeFamily() {
            @Override
            public String familyId() {
                return id;
            }

            @Override
            public boolean hidesNativeRecipe(ResourceLocation recipeId, @Nullable RecipeManager manager) {
                return hiddenId != null && hiddenId.equals(recipeId);
            }

            @Override
            public void invalidateCache() {
                if (invalidations != null) invalidations.incrementAndGet();
            }

            @Override
            public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
                return statics;
            }

            @Override
            public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
                return lookupResult;
            }
        };
    }

    @Test
    void craftingDispatchAggregatesSpecsReplaceSummariesAndInvalidatesCaches() {
        var registry = new DynamicLookupRegistry();
        var s1 = spec("family_a/exact", "family_a");
        var s2 = spec("family_b/append", "family_b");
        var hiddenNative = Mc.gregtechId("tool_heads/axe");
        var invalidations = new AtomicInteger();

        registry.registerFamily(stubFamily(
                "family_a",
                hiddenNative,
                List.of(spec("family_a/summary", "family_a")),
                DynamicRecipeFamily.LookupResult.exact(List.of(s1)),
                invalidations));
        registry.registerFamily(
                stubFamily("family_b", null, List.of(), DynamicRecipeFamily.LookupResult.append(List.of(s2)), null));
        registry.registerFamily(
                stubFamily("family_c", null, List.of(), new DynamicRecipeFamily.LookupResult(List.of(), true), null));

        assertTrue(registry.hidesNativeRecipe(hiddenNative, null));
        assertFalse(registry.hidesNativeRecipe(Mc.gregtechId("other"), null));
        assertEquals(1, registry.staticEmiSpecs(null).size());

        long epochBefore = registry.cacheEpoch();
        registry.invalidateCaches();
        assertEquals(1, invalidations.get());
        assertTrue(registry.cacheEpoch() > epochBefore);

        var emptyBatch = registry.lookupCrafting(FocusQuery.empty(FocusQuery.Role.OUTPUT), null);
        assertTrue(emptyBatch.isEmpty());

        var batch = registry.lookupCrafting(FocusQuery.outputItem(new ItemStack(Items.IRON_NUGGET)), null);
        assertEquals(List.of(s1, s2), batch.specs());
        assertEquals(Set.of("family_a"), batch.replacedFamilyIds());

        var staticCompleteSpec = spec("family_static/exact", "family_static");
        registry.registerFamily(new DynamicRecipeFamily() {
            @Override
            public String familyId() {
                return "family_static";
            }

            @Override
            public boolean staticSpecsAreComplete() {
                return true;
            }

            @Override
            public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
                return List.of(staticCompleteSpec);
            }

            @Override
            public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
                return LookupResult.exact(List.of(staticCompleteSpec));
            }
        });
        var allBatch = registry.lookupCrafting(FocusQuery.outputItem(new ItemStack(Items.IRON_NUGGET)), null, false);
        assertEquals(List.of(s1, s2, staticCompleteSpec), allBatch.specs());
        var skippedBatch = registry.lookupCrafting(FocusQuery.outputItem(new ItemStack(Items.IRON_NUGGET)), null, true);
        assertEquals(List.of(s1, s2), skippedBatch.specs());

        assertTrue(registry.unregisterFamily("family_a"));
        assertFalse(registry.hidesNativeRecipe(hiddenNative, null));
    }

    @Test
    void categoryLookupsRunInPriorityThenRegistrationOrderAndIsolateFailures() {
        var registry = new DynamicLookupRegistry();
        var log = new ArrayList<String>();

        registry.registerCategoryLookup(new DynamicCategoryLookup<String>() {
            @Override
            public String lookupId() {
                return "late_default";
            }

            @Override
            public int priority() {
                return 0;
            }

            @Override
            public Class<String> recipeType() {
                return String.class;
            }

            @Override
            public List<String> transform(
                    FocusQuery query, @Nullable RecipeManager manager, List<String> currentRecipes) {
                log.add("late_default");
                var copy = new ArrayList<>(currentRecipes);
                java.util.Collections.reverse(copy);
                return copy;
            }
        });

        registry.registerCategoryLookup(new DynamicCategoryLookup<String>() {
            @Override
            public String lookupId() {
                return "early_high_priority";
            }

            @Override
            public int priority() {
                return -10;
            }

            @Override
            public Class<String> recipeType() {
                return String.class;
            }

            @Override
            public List<String> transform(
                    FocusQuery query, @Nullable RecipeManager manager, List<String> currentRecipes) {
                log.add("early_high_priority");
                return currentRecipes;
            }
        });

        registry.registerCategoryLookup(new DynamicCategoryLookup<String>() {
            @Override
            public String lookupId() {
                return "broken_hook";
            }

            @Override
            public int priority() {
                return -5;
            }

            @Override
            public Class<String> recipeType() {
                return String.class;
            }

            @Override
            public List<String> transform(
                    FocusQuery query, @Nullable RecipeManager manager, List<String> currentRecipes) {
                log.add("broken_hook");
                throw new IllegalStateException("simulated failure");
            }
        });

        var result = registry.applyCategoryLookups(
                FocusQuery.outputItem(new ItemStack(Items.REDSTONE)),
                null,
                String.class,
                List.of("cinnabar", "redstone"));

        assertEquals(List.of("early_high_priority", "broken_hook", "late_default"), log);
        assertEquals(List.of("redstone", "cinnabar"), result);

        registry.clear();
        assertTrue(registry.families().isEmpty());
        assertTrue(registry.categoryLookups().isEmpty());
    }
}
