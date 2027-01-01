package gregtech.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.StackData;
import gregtech.compat.dynamic.DynamicLookupRegistry;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.machine.families.ArcWelderMachineFamily;
import gregtech.compat.dynamic.machine.families.MachineFamilySupport;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.Recipe;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link MachineEmiFocusLookup} concrete replacement, family isolation, and filter respect. */
final class MachineEmiFocusLookupTest {
    private record FakeRecipe(String label, String templateFamily) {}

    @BeforeAll
    static void initBootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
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
    void concreteMachineFocusReplacesOnlyOwnFamilyTemplatesAndRespectsFilteredCategories() {
        Recipe ironCo2 = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 160, 16);
        Recipe ironInert = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 80, 16);
        Recipe copperCo2 = weldRecipe(new ItemStack(Items.COPPER_INGOT, 2), new ItemStack(Items.COPPER_BLOCK), 120, 16);

        var arcLookup = new MachineEmiFocusLookup<>(
                ArcWelderMachineFamily.FAMILY_ID,
                FakeRecipe.class,
                query -> MachineFamilySupport.resolveQuery(
                        query,
                        out -> out.is(Items.IRON_BLOCK) ? List.of(ironCo2, ironInert) : List.of(),
                        in -> {
                            if (in.is(Items.IRON_INGOT)) return List.of(ironCo2, ironInert);
                            if (in.is(Items.COPPER_INGOT)) return List.of(copperCo2);
                            return List.of();
                        },
                        fluid -> fluid.fluid() == Fluids.WATER ? List.of(ironCo2) : List.of()),
                r -> ArcWelderMachineFamily.FAMILY_ID.equals(r.templateFamily()),
                (recipe, idx) -> new FakeRecipe(
                        "concrete:" + recipe.durationTicks + "t@" + recipe.energyPerTick + "#" + idx, null));

        var registry = new DynamicLookupRegistry();
        registry.registerCategoryLookup(arcLookup);

        var crafting = new FakeRecipe("crafting:anvil", null);
        var staticWall = new FakeRecipe("arc_welder:static_wall", null);
        var otherMachineTemplate = new FakeRecipe("other_machine:template", "other_machine");
        var templateA = new FakeRecipe("arc_welder:template_co2", ArcWelderMachineFamily.FAMILY_ID);
        var templateB = new FakeRecipe("arc_welder:template_inert", ArcWelderMachineFamily.FAMILY_ID);
        var furnace = new FakeRecipe("smelting:iron", null);
        List<FakeRecipe> current = List.of(crafting, staticWall, otherMachineTemplate, templateA, furnace, templateB);

        // Focused output replaces only own family templates while preserving static wall and other families.
        List<FakeRecipe> onOutput = registry.applyCategoryLookups(
                FocusQuery.outputItem(new ItemStack(Items.IRON_BLOCK)), null, FakeRecipe.class, current);
        assertEquals(
                List.of(
                        crafting,
                        staticWall,
                        otherMachineTemplate,
                        new FakeRecipe("concrete:160t@16#0", null),
                        new FakeRecipe("concrete:80t@16#1", null),
                        furnace),
                onOutput);

        // Focused input replaces own cycling templates cleanly too.
        List<FakeRecipe> onInput = registry.applyCategoryLookups(
                FocusQuery.inputItem(new ItemStack(Items.IRON_INGOT)), null, FakeRecipe.class, current);
        assertEquals(onOutput, onInput);

        // Focused fluid replaces own cycling templates with matching fluid recipes.
        List<FakeRecipe> onFluid = registry.applyCategoryLookups(
                FocusQuery.inputFluid(FluidAmount.of(Fluids.WATER, 1000)), null, FakeRecipe.class, current);
        assertEquals(
                List.of(
                        crafting,
                        staticWall,
                        otherMachineTemplate,
                        new FakeRecipe("concrete:160t@16#0", null),
                        furnace),
                onFluid);

        // Resource pack filtered out own family templates (even if another family's template survived): must NOT
        // inject.
        List<FakeRecipe> templatesFilteredOut = List.of(crafting, staticWall, otherMachineTemplate, furnace);
        assertSame(
                templatesFilteredOut,
                registry.applyCategoryLookups(
                        FocusQuery.outputItem(new ItemStack(Items.IRON_BLOCK)),
                        null,
                        FakeRecipe.class,
                        templatesFilteredOut));

        // Unrelated focus leaves the cycling templates and list completely intact.
        assertSame(
                current,
                registry.applyCategoryLookups(
                        FocusQuery.outputItem(new ItemStack(Items.DIRT)), null, FakeRecipe.class, current));

        // Broad multi-material input focus does not narrow to one material -> leaves cycling templates intact.
        assertSame(
                current,
                registry.applyCategoryLookups(
                        FocusQuery.inputItems(
                                List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.COPPER_INGOT))),
                        null,
                        FakeRecipe.class,
                        current));

        // Aliased multi-item focus resolving to the same recipe set narrows and deduplicates cleanly.
        List<FakeRecipe> onAliases = registry.applyCategoryLookups(
                FocusQuery.inputItems(List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT))),
                null,
                FakeRecipe.class,
                current);
        assertEquals(onOutput, onAliases);

        // Empty focus leaves list untouched.
        assertSame(
                current,
                registry.applyCategoryLookups(
                        FocusQuery.empty(FocusQuery.Role.INPUT), null, FakeRecipe.class, current));
    }

    @Test
    void dynamicRecipeIdsAreDeterministicUniqueAndUseSyntheticLeadingSlash() {
        Recipe co2 = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 160, 16);
        Recipe inert = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 80, 16);

        ResourceLocation id0 = MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, co2, 0);
        ResourceLocation id0Again = MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, co2, 0);
        ResourceLocation id1 = MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, inert, 1);

        assertEquals(id0, id0Again);
        assertNotEquals(id0, id1);
        assertEquals("gt6ce", id0.getNamespace());
        assertTrue(id0.getPath().startsWith("/arc_welder/focus/iron_block/0_"));
        assertTrue(id1.getPath().startsWith("/arc_welder/focus/iron_block/1_"));

        // Empty fluid output arrays must match null fluid outputs, while distinct output chances must stay distinct.
        Recipe withEmptyFluidOut = new Recipe(
                new ItemStack[] {new ItemStack(Items.IRON_INGOT, 2)},
                new ItemStack[] {new ItemStack(Items.IRON_BLOCK)},
                null,
                new FluidAmount[] {FluidAmount.of(Fluids.WATER, 200)},
                new FluidAmount[] {FluidAmount.EMPTY},
                160,
                16,
                0);
        Recipe withHalfChance = new Recipe(
                new ItemStack[] {new ItemStack(Items.IRON_INGOT, 2)},
                new ItemStack[] {new ItemStack(Items.IRON_BLOCK)},
                new long[] {5000L},
                new FluidAmount[] {FluidAmount.of(Fluids.WATER, 200)},
                null,
                160,
                16,
                0);
        assertEquals(
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, co2, 0),
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, withEmptyFluidOut, 0));
        assertNotEquals(
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, co2, 0),
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, withHalfChance, 0));
        assertEquals(
                2,
                MachineFamilySupport.deduplicate(List.of(co2, withEmptyFluidOut, withHalfChance))
                        .size());

        // Distinct stack data and distinct item/fluid input choices must never collide during deduplication.
        var taggedA = new ItemStack(Items.IRON_INGOT, 2);
        StackData.putString(taggedA, "variant", "a");
        var taggedB = new ItemStack(Items.IRON_INGOT, 2);
        StackData.putString(taggedB, "variant", "b");
        Recipe dataA = weldRecipe(taggedA, new ItemStack(Items.IRON_BLOCK), 160, 16);
        Recipe dataB = weldRecipe(taggedB, new ItemStack(Items.IRON_BLOCK), 160, 16);
        assertEquals(2, MachineFamilySupport.deduplicate(List.of(dataA, dataB)).size());
        assertNotEquals(
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, dataA, 0),
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, dataB, 0));

        Recipe withItemTagA = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 160, 16)
                .withItemTagInput(0, Mc.id("forge", "ingots/iron"));
        Recipe withItemTagB = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 160, 16)
                .withItemTagInput(0, Mc.id("forge", "ingots/steel"));
        Recipe withFluidTag = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 160, 16)
                .withFluidTagInput(0, Mc.id("forge", "inert_gases"));
        assertEquals(
                4,
                MachineFamilySupport.deduplicate(List.of(co2, withItemTagA, withItemTagB, withFluidTag))
                        .size());
        assertNotEquals(
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, withItemTagA, 0),
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, withItemTagB, 0));
        assertNotEquals(
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, co2, 0),
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, withFluidTag, 0));

        // Recipes differing only in specialValue (e.g. fusion startup energy) must remain distinct.
        Recipe special1000 = new Recipe(
                new ItemStack[] {new ItemStack(Items.IRON_INGOT, 2)},
                new ItemStack[] {new ItemStack(Items.IRON_BLOCK)},
                null,
                new FluidAmount[] {FluidAmount.of(Fluids.WATER, 200)},
                null,
                160,
                16,
                1000L);
        Recipe special2000 = new Recipe(
                new ItemStack[] {new ItemStack(Items.IRON_INGOT, 2)},
                new ItemStack[] {new ItemStack(Items.IRON_BLOCK)},
                null,
                new FluidAmount[] {FluidAmount.of(Fluids.WATER, 200)},
                null,
                160,
                16,
                2000L);
        assertEquals(
                2,
                MachineFamilySupport.deduplicate(List.of(special1000, special2000))
                        .size());
        assertNotEquals(
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, special1000, 0),
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, special2000, 0));

        // Equivalent InputChoices with reversed insertion order must both deduplicate to 1 and produce the same ID
        // without altering the original display iteration order on either recipe.
        var ironThenGold = new LinkedHashSet<Item>();
        ironThenGold.add(Items.IRON_INGOT);
        ironThenGold.add(Items.GOLD_INGOT);
        var goldThenIron = new LinkedHashSet<Item>();
        goldThenIron.add(Items.GOLD_INGOT);
        goldThenIron.add(Items.IRON_INGOT);
        var waterThenLava = new LinkedHashSet<Fluid>();
        waterThenLava.add(Fluids.WATER);
        waterThenLava.add(Fluids.LAVA);
        var lavaThenWater = new LinkedHashSet<Fluid>();
        lavaThenWater.add(Fluids.LAVA);
        lavaThenWater.add(Fluids.WATER);

        Recipe orderAB = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 160, 16)
                .withItemChoices(0, new InputChoices<>(ironThenGold, Set.of()))
                .withFluidChoices(0, new InputChoices<>(waterThenLava, Set.of()));
        Recipe orderBA = weldRecipe(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_BLOCK), 160, 16)
                .withItemChoices(0, new InputChoices<>(goldThenIron, Set.of()))
                .withFluidChoices(0, new InputChoices<>(lavaThenWater, Set.of()));
        assertEquals(
                1, MachineFamilySupport.deduplicate(List.of(orderAB, orderBA)).size());
        assertEquals(
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, orderAB, 0),
                MachineFamilySupport.dynamicRecipeId(ArcWelderMachineFamily.FAMILY_ID, orderBA, 0));
        assertEquals(
                List.of(Items.IRON_INGOT, Items.GOLD_INGOT),
                List.copyOf(orderAB.itemChoices(0).values()));
        assertEquals(
                List.of(Items.GOLD_INGOT, Items.IRON_INGOT),
                List.copyOf(orderBA.itemChoices(0).values()));
    }
}
