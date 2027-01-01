package gregtech.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.compat.dynamic.DynamicLookupRegistry;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.machine.DynamicMachineFamily;
import gregtech.compat.dynamic.machine.MachineDisplaySpec;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link JeiMachineLookup} multi-family aggregation, deduplication, and fault isolation. */
final class JeiMachineLookupTest {
    @BeforeAll
    static void init() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private static Recipe sample(ItemStack in, ItemStack out, long ticks) {
        return new Recipe(new ItemStack[] {in}, new ItemStack[] {out}, null, null, null, ticks, 16, 0);
    }

    @Test
    void lookupAggregatesDeduplicatesAndIsolatesFamilyFailures() {
        Recipe r1 = sample(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_BLOCK), 100);
        Recipe r1Duplicate = sample(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_BLOCK), 100);
        Recipe r2 = sample(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_BLOCK), 50);
        var calls = new AtomicInteger();

        DynamicMachineFamily healthyA = new DynamicMachineFamily() {
            @Override
            public String familyId() {
                return "a";
            }

            @Override
            public RecipeMap recipeMap() {
                return MachineRecipeMaps.ArcWelder;
            }

            @Override
            public List<MachineDisplaySpec> viewerTemplates() {
                return List.of();
            }

            @Override
            public List<Recipe> lookup(FocusQuery query) {
                calls.incrementAndGet();
                return List.of(r1);
            }
        };
        DynamicMachineFamily failing = new DynamicMachineFamily() {
            @Override
            public String familyId() {
                return "failing";
            }

            @Override
            public RecipeMap recipeMap() {
                return MachineRecipeMaps.ArcWelder;
            }

            @Override
            public List<MachineDisplaySpec> viewerTemplates() {
                return List.of();
            }

            @Override
            public List<Recipe> lookup(FocusQuery query) {
                throw new IllegalStateException("boom");
            }
        };
        DynamicMachineFamily healthyB = new DynamicMachineFamily() {
            @Override
            public String familyId() {
                return "b";
            }

            @Override
            public RecipeMap recipeMap() {
                return MachineRecipeMaps.ArcWelder;
            }

            @Override
            public List<MachineDisplaySpec> viewerTemplates() {
                return List.of();
            }

            @Override
            public List<Recipe> lookup(FocusQuery query) {
                return List.of(r1Duplicate, r2);
            }
        };

        List<Recipe> resolved = JeiMachineLookup.lookup(
                List.of(healthyA, failing, healthyB), FocusQuery.inputItem(new ItemStack(Items.IRON_INGOT)));
        assertEquals(List.of(r1, r2), resolved);
        assertEquals(1, calls.get());
        assertTrue(JeiMachineLookup.lookup(List.of(healthyA), FocusQuery.empty(FocusQuery.Role.INPUT))
                .isEmpty());

        var registry = new DynamicLookupRegistry();
        registry.registerMachineFamily(new DynamicMachineFamily() {
            @Override
            public String familyId() {
                return "rep_ok";
            }

            @Override
            public RecipeMap recipeMap() {
                return MachineRecipeMaps.ArcWelder;
            }

            @Override
            public List<MachineDisplaySpec> viewerTemplates() {
                return List.of();
            }

            @Override
            public List<Recipe> representativeRecipes() {
                return List.of(r1);
            }

            @Override
            public List<Recipe> lookup(FocusQuery query) {
                return List.of();
            }
        });
        registry.registerMachineFamily(new DynamicMachineFamily() {
            @Override
            public String familyId() {
                return "rep_broken";
            }

            @Override
            public RecipeMap recipeMap() {
                return MachineRecipeMaps.ArcWelder;
            }

            @Override
            public List<MachineDisplaySpec> viewerTemplates() {
                return List.of();
            }

            @Override
            public List<Recipe> representativeRecipes() {
                throw new IllegalStateException("rep boom");
            }

            @Override
            public List<Recipe> lookup(FocusQuery query) {
                return List.of();
            }
        });
        var plugin = new JeiMachineLookup(registry, MachineRecipeMaps.ArcWelder);
        assertEquals(List.of(r1), plugin.getAllRecipes());
    }
}
