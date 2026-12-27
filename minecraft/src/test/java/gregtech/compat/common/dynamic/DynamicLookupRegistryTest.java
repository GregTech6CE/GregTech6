package gregtech.compat.common.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.platform.Mc;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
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
        DynamicTestBootstrap.ensureBootstrapped();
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
            DynamicRecipeFamily.LookupResult lookupResult) {
        return new DynamicRecipeFamily() {
            @Override
            public String familyId() {
                return id;
            }

            @Override
            public Tier tier() {
                return Tier.TIER_2_FOCUS_EXACT;
            }

            @Override
            public boolean hidesNativeRecipe(ResourceLocation recipeId) {
                return hiddenId != null && hiddenId.equals(recipeId);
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
    void craftingDispatchAggregatesSpecsAndReplaceStaticSummaries() {
        var registry = new DynamicLookupRegistry();
        var s1 = spec("family_a/exact", "family_a");
        var s2 = spec("family_b/append", "family_b");
        var hiddenNative = Mc.gregtechId("tool_heads/axe");

        registry.registerFamily(stubFamily(
                "family_a",
                hiddenNative,
                List.of(spec("family_a/summary", "family_a")),
                DynamicRecipeFamily.LookupResult.exact(List.of(s1))));
        registry.registerFamily(
                stubFamily("family_b", null, List.of(), DynamicRecipeFamily.LookupResult.append(List.of(s2))));
        registry.registerFamily(
                stubFamily("family_c", null, List.of(), new DynamicRecipeFamily.LookupResult(List.of(), true)));

        assertTrue(registry.hidesNativeRecipe(hiddenNative));
        assertFalse(registry.hidesNativeRecipe(Mc.gregtechId("other")));
        assertEquals(1, registry.staticEmiSpecs(null).size());

        var emptyBatch = registry.lookupCrafting(FocusQuery.empty(FocusQuery.Role.OUTPUT), null);
        assertTrue(emptyBatch.isEmpty());

        var batch = registry.lookupCrafting(FocusQuery.outputItem(new ItemStack(Items.IRON_NUGGET)), null);
        assertEquals(List.of(s1, s2), batch.specs());
        assertEquals(Set.of("family_a"), batch.replacedFamilyIds());

        assertTrue(registry.unregisterFamily("family_a"));
        assertFalse(registry.hidesNativeRecipe(hiddenNative));
    }

    @Test
    void categoryLookupsRunInPriorityThenRegistrationOrderAndIsolateFailures() {
        var registry = new DynamicLookupRegistry();
        var log = new ArrayList<String>();

        registry.registerCategoryLookup(new DynamicCategoryLookup() {
            @Override
            public String lookupId() {
                return "late_default";
            }

            @Override
            public int priority() {
                return 0;
            }

            @Override
            public <R> List<R> transform(
                    FocusQuery query, @Nullable RecipeManager manager, ViewerKind viewerKind, List<R> currentRecipes) {
                log.add("late_default");
                var copy = new ArrayList<>(currentRecipes);
                java.util.Collections.reverse(copy);
                return copy;
            }
        });

        registry.registerCategoryLookup(new DynamicCategoryLookup() {
            @Override
            public String lookupId() {
                return "early_high_priority";
            }

            @Override
            public int priority() {
                return -10;
            }

            @Override
            public <R> List<R> transform(
                    FocusQuery query, @Nullable RecipeManager manager, ViewerKind viewerKind, List<R> currentRecipes) {
                log.add("early_high_priority");
                return currentRecipes;
            }
        });

        registry.registerCategoryLookup(new DynamicCategoryLookup() {
            @Override
            public String lookupId() {
                return "broken_hook";
            }

            @Override
            public int priority() {
                return -5;
            }

            @Override
            public <R> List<R> transform(
                    FocusQuery query, @Nullable RecipeManager manager, ViewerKind viewerKind, List<R> currentRecipes) {
                log.add("broken_hook");
                throw new IllegalStateException("simulated failure");
            }
        });

        var result = registry.applyCategoryLookups(
                FocusQuery.outputItem(new ItemStack(Items.REDSTONE)),
                null,
                DynamicCategoryLookup.ViewerKind.EMI,
                List.of("cinnabar", "redstone"));

        assertEquals(List.of("early_high_priority", "broken_hook", "late_default"), log);
        assertEquals(List.of("redstone", "cinnabar"), result);

        registry.clear();
        assertTrue(registry.families().isEmpty());
        assertTrue(registry.categoryLookups().isEmpty());
    }
}
