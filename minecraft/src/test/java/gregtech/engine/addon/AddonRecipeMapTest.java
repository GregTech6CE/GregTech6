package gregtech.engine.addon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Snapshot isolation and input-choice validation on {@link AddonRecipeMap} and {@link AddonRecipes}. */
class AddonRecipeMapTest {
    private static final AddonFluidStack[] NO_ADDON_FLUIDS = new AddonFluidStack[0];

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void addonRecipeSnapshotsStayDetached() {
        String name = "gt.test.recipe.addon.snapshots";
        assertNull(RecipeMap.RECIPE_MAPS.get(name), "scratch map name is free: " + name);
        var host = new RecipeMap(RecipeMapSpec.builder(name, "Test", "textures/gui/test")
                .items(9, 9, 0)
                .fluids(9, 9, 0)
                .build());
        try {
            var api = new AddonRecipeMap(host);
            var input = new ItemStack(Items.IRON_INGOT, 2);
            var water = AddonFluidStack.of(Fluids.WATER, 100);
            var builder = AddonRecipes.Line.builder()
                    .itemInputs(input)
                    .fluidInputs(water)
                    .itemOutputs(new ItemStack(Items.GOLD_INGOT, 1))
                    .presenceFluidInputs(0);
            input.setCount(4);
            var largerWater = water.withAmount(200);
            var presence = builder.build();
            var consumed = builder.presenceFluidInputs().build();
            presence.itemInputs()[0].setCount(7);
            consumed.fluidInputs()[0] = AddonFluidStack.of(Fluids.LAVA, 3);
            assertEquals(2, presence.itemInputs()[0].getCount(), "builder reuse and getters preserve item snapshot");
            assertEquals(1, presence.fluidInputs()[0].amount(), "presence fluid amount stays 1");
            assertEquals(100, consumed.fluidInputs()[0].amount(), "consumed fluid snapshot stays detached");

            var added = api.add(consumed);
            assertNotNull(added, "addon row registered");
            added.itemOutputs()[0].setCount(9);
            var found = api.find(List.of(input), List.of(largerWater), false, 9, 9);
            assertNotNull(found, "registered row matches");
            assertEquals(1, found.itemOutputs()[0].getCount(), "stored outputs are isolated");

            var stored = AddonRecipes.Line.read(
                    new ItemStack[] {ItemStack.EMPTY},
                    consumed.itemOutputs(),
                    NO_ADDON_FLUIDS,
                    NO_ADDON_FLUIDS,
                    1,
                    0,
                    0,
                    null,
                    null);
            assertThrows(
                    IllegalArgumentException.class,
                    () -> api.add(stored),
                    "empty slots can be read but cannot be resubmitted");
            assertTrue(stored.itemInputs()[0].isEmpty(), "reading preserves an empty slot");

            var emptyFluid = AddonRecipes.Line.read(
                    consumed.itemInputs(),
                    consumed.itemOutputs(),
                    new AddonFluidStack[] {AddonFluidStack.EMPTY},
                    NO_ADDON_FLUIDS,
                    1,
                    0,
                    0,
                    null,
                    null);
            assertTrue(emptyFluid.fluidInputs()[0].isEmpty(), "reading preserves an empty fluid slot");
            var failure = assertThrows(
                    IllegalArgumentException.class,
                    () -> api.add(emptyFluid),
                    "an empty fluid slot cannot be resubmitted");
            assertTrue(failure.getMessage().contains("Fluid input 0"), "rejected the empty fluid input");

            api.addDynamic((items, fluids) -> {
                items.get(0).setCount(5);
                return null;
            });
            api.addDynamic((items, fluids) -> AddonRecipes.Line.builder()
                    .itemInputs(items.get(0))
                    .fluidInputs(fluids.get(0))
                    .itemOutputs(new ItemStack(Items.GOLD_INGOT, 1))
                    .build());
            var offered = new ItemStack(Items.DIAMOND, 1);
            var dynamic = host.findRecipe(List.of(offered), List.of(FluidAmount.of(Fluids.WATER, 200)), false, 9, 9);
            assertNotNull(dynamic, "dynamic provider matched");
            assertEquals(1, dynamic.itemInputs[0].getCount(), "dynamic providers receive independent machine inputs");
            assertEquals(1, offered.getCount(), "caller stack is not mutated by dynamic providers");
            assertEquals(200, dynamic.fluidInputs[0].amount(), "dynamic fluid input preserved");
            assertEquals(200, largerWater.amount(), "caller fluid snapshot unchanged");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void addonChoicesRejectEmptyIdentitiesAndMissingTagIds() {
        for (var values : List.of(
                Set.of(Items.AIR),
                Set.of(Items.AIR, Items.FEATHER),
                Set.of(Fluids.EMPTY),
                Set.of(Fluids.EMPTY, Fluids.WATER))) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new AddonRecipes.InputChoices<>(values, Set.of()),
                    "accepted an empty identity in " + values);
        }
        var line = AddonRecipes.Line.builder()
                .itemInputs(new ItemStack(Items.FEATHER, 1))
                .fluidInputs(AddonFluidStack.of(Fluids.WATER, 100))
                .build();
        var missing = Collections.<Integer, ResourceLocation>singletonMap(0, null);
        for (boolean item : new boolean[] {true, false}) {
            assertThrows(
                    NullPointerException.class,
                    () -> line.withInputTags(item ? missing : Map.of(), item ? Map.of() : missing),
                    "accepted a null " + (item ? "item" : "fluid") + " tag id");
        }
        var pending = Map.of(0, ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "pending"));
        var tagged = line.withInputTags(pending, pending);
        assertEquals(pending, tagged.itemTags(), "valid item tag ids survive before binding");
        assertEquals(pending, tagged.fluidTags(), "valid fluid tag ids survive before binding");
    }
}
