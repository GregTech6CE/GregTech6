package gregtech.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

import gregtech.compat.common.dynamic.DynamicCategoryLookup;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.Recipe;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.util.flag.FeatureFlagLoader;
*///?} else {
import net.minecraftforge.network.NetworkHooks;
//?}

/** Unit tests for {@link ArcWelderEmiFocusLookup} concrete recipe replacement and fallback semantics. */
final class ArcWelderEmiFocusLookupTest {
    private static volatile boolean bootstrapped;

    private record FakeRecipe(String label, boolean template) {}

    @BeforeAll
    static void initBootstrap() {
        if (bootstrapped) {
            return;
        }
        synchronized (ArcWelderEmiFocusLookupTest.class) {
            if (bootstrapped) {
                return;
            }
            SharedConstants.tryDetectVersion();
//? if >=1.21.1 {
            /*try (var ignored = mockStatic(FeatureFlagLoader.class)) {
                Bootstrap.bootStrap();
            }
*///?} else {
            try (var ignored = mockStatic(NetworkHooks.class)) {
                Bootstrap.bootStrap();
            }
//?}
            bootstrapped = true;
        }
    }

    private static Recipe weldRecipe(ItemStack input, ItemStack output, long ticks, long eut) {
        return new Recipe(
                new ItemStack[] {input},
                new ItemStack[] {output},
                null,
                new FluidAmount[] {FluidAmount.of(Fluids.WATER, 200)},
                null,
                ticks,
                eut,
                0);
    }

    @Test
    void concreteWeldableFocusReplacesCyclingTemplatesAndPreservesOtherRecipes() {
        Recipe ironCo2 = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 160, 16);
        Recipe ironInert = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 80, 16);
        Recipe copperCo2 =
                weldRecipe(new ItemStack(Items.COPPER_INGOT, 2), new ItemStack(Items.COPPER_BLOCK), 120, 16);

        var lookup = new ArcWelderEmiFocusLookup(
                query -> ArcWelderEmiFocusLookup.resolveQuery(
                        query,
                        out -> out.is(Items.IRON_BLOCK) ? List.of(ironCo2, ironInert) : List.of(),
                        in -> {
                            if (in.is(Items.IRON_INGOT)) return List.of(ironCo2, ironInert);
                            if (in.is(Items.COPPER_INGOT)) return List.of(copperCo2);
                            return List.of();
                        },
                        fluid -> fluid.fluid() == Fluids.WATER ? List.of(ironCo2) : List.of()),
                recipe -> ((FakeRecipe) recipe).template(),
                (recipe, idx) -> new FakeRecipe(
                        "concrete:" + recipe.durationTicks + "t@" + recipe.energyPerTick + "#" + idx, false));

        var registry = new DynamicLookupRegistry();
        registry.registerCategoryLookup(lookup);

        var crafting = new FakeRecipe("crafting:anvil", false);
        var staticWall = new FakeRecipe("arc_welder:static_wall", false);
        var templateA = new FakeRecipe("arc_welder:template_co2", true);
        var templateB = new FakeRecipe("arc_welder:template_inert", true);
        var furnace = new FakeRecipe("smelting:iron", false);
        List<FakeRecipe> current = List.of(crafting, staticWall, templateA, furnace, templateB);

        // Focused weldable output replaces cycling templates at first template slot while keeping static wall & others.
        List<FakeRecipe> onOutput = registry.applyCategoryLookups(
                FocusQuery.outputItem(new ItemStack(Items.IRON_BLOCK)),
                null,
                DynamicCategoryLookup.ViewerKind.EMI,
                current);
        assertEquals(
                List.of(
                        crafting,
                        staticWall,
                        new FakeRecipe("concrete:160t@16#0", false),
                        new FakeRecipe("concrete:80t@16#1", false),
                        furnace),
                onOutput);

        // Focused weldable input replaces cycling templates cleanly too.
        List<FakeRecipe> onInput = registry.applyCategoryLookups(
                FocusQuery.inputItem(new ItemStack(Items.IRON_INGOT)),
                null,
                DynamicCategoryLookup.ViewerKind.EMI,
                current);
        assertEquals(onOutput, onInput);

        // Focused shielding gas fluid replaces cycling templates with matching gas recipes.
        List<FakeRecipe> onFluid = registry.applyCategoryLookups(
                FocusQuery.inputFluid(FluidAmount.of(Fluids.WATER, 1000)),
                null,
                DynamicCategoryLookup.ViewerKind.EMI,
                current);
        assertEquals(
                List.of(crafting, staticWall, new FakeRecipe("concrete:160t@16#0", false), furnace), onFluid);

        // Unrelated focus leaves the cycling templates and list completely intact.
        assertSame(
                current,
                registry.applyCategoryLookups(
                        FocusQuery.outputItem(new ItemStack(Items.DIRT)),
                        null,
                        DynamicCategoryLookup.ViewerKind.EMI,
                        current));

        // Broad multi-material input focus does not narrow to one material -> leaves cycling templates intact.
        assertSame(
                current,
                registry.applyCategoryLookups(
                        FocusQuery.inputItems(
                                List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.COPPER_INGOT))),
                        null,
                        DynamicCategoryLookup.ViewerKind.EMI,
                        current));

        // Aliased multi-item focus resolving to the same recipe set narrows and deduplicates cleanly.
        List<FakeRecipe> onAliases = registry.applyCategoryLookups(
                FocusQuery.inputItems(List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT))),
                null,
                DynamicCategoryLookup.ViewerKind.EMI,
                current);
        assertEquals(onOutput, onAliases);

        // Non-EMI viewer kind and empty focus leave list untouched.
        assertSame(
                current,
                registry.applyCategoryLookups(
                        FocusQuery.outputItem(new ItemStack(Items.IRON_BLOCK)),
                        null,
                        DynamicCategoryLookup.ViewerKind.JEI,
                        current));
        assertSame(
                current,
                registry.applyCategoryLookups(
                        FocusQuery.empty(FocusQuery.Role.INPUT),
                        null,
                        DynamicCategoryLookup.ViewerKind.EMI,
                        current));
    }

    @Test
    void dynamicRecipeIdsAreDeterministicUniqueAndUseSyntheticLeadingSlash() {
        Recipe co2 = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 160, 16);
        Recipe inert = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 80, 16);

        ResourceLocation id0 = ArcWelderEmiFocusLookup.dynamicRecipeId(co2, 0);
        ResourceLocation id0Again = ArcWelderEmiFocusLookup.dynamicRecipeId(co2, 0);
        ResourceLocation id1 = ArcWelderEmiFocusLookup.dynamicRecipeId(inert, 1);

        assertEquals(id0, id0Again);
        assertNotEquals(id0, id1);
        assertEquals("gt6ce", id0.getNamespace());
        assertTrue(id0.getPath().startsWith("/arc_welder/focus/iron_block/0_"));
        assertTrue(id1.getPath().startsWith("/arc_welder/focus/iron_block/1_"));
    }
}
