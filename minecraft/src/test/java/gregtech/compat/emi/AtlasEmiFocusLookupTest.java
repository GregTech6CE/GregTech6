package gregtech.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import gregtech.compat.common.MaterialAtlas;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.emi.AtlasEmiFocusLookup.PageKey;
import gregtech.compat.emi.AtlasEmiFocusLookup.PageSource;
import gregtech.engine.fluid.FluidAmount;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link AtlasEmiFocusLookup} primary-ore reordering and filter preservation. */
final class AtlasEmiFocusLookupTest {
    private record FakeRecipe(String id, @Nullable PageKey atlasPage) {}

    @BeforeAll
    static void initBootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void mutuallyByproductOresEachRankFirstForOwnFocusAndPreserveNonAtlasOrder() {
        PageKey redstoneOre = new PageKey(MaterialAtlas.Kind.ORE, "redstone");
        PageKey glowstoneOre = new PageKey(MaterialAtlas.Kind.ORE, "glowstone");
        PageKey cinnabarOre = new PageKey(MaterialAtlas.Kind.ORE, "cinnabar");
        PageKey redstoneMat = new PageKey(MaterialAtlas.Kind.MATERIAL, "redstone");

        var crafting = new FakeRecipe("crafting:smelt", null);
        var crusher = new FakeRecipe("machine:crusher", null);
        var centrifuge = new FakeRecipe("machine:centrifuge", null);
        var redstoneMatRecipe = new FakeRecipe("atlas:material/redstone", redstoneMat);
        var redstoneOreRecipe = new FakeRecipe("atlas:ore/redstone", redstoneOre);
        var glowstoneOreRecipe = new FakeRecipe("atlas:ore/glowstone", glowstoneOre);
        var cinnabarOreRecipe = new FakeRecipe("atlas:ore/cinnabar", cinnabarOre);

        Map<Item, List<PageKey>> oreByOutput = Map.of(
                Items.REDSTONE, List.of(redstoneOre, glowstoneOre, cinnabarOre),
                Items.GLOWSTONE_DUST, List.of(glowstoneOre, redstoneOre, cinnabarOre),
                Items.BLAZE_POWDER, List.of(cinnabarOre, redstoneOre, glowstoneOre));

        var lookup = new AtlasEmiFocusLookup<>(
                FakeRecipe.class,
                new PageSource() {
                    @Override
                    public List<PageKey> orePagesForOutput(ItemStack stack) {
                        return oreByOutput.getOrDefault(stack.getItem(), List.of());
                    }

                    @Override
                    public List<PageKey> orePagesForFluidOutput(FluidAmount fluid) {
                        return fluid.fluid() == Fluids.WATER ? List.of(glowstoneOre, redstoneOre) : List.of();
                    }
                },
                FakeRecipe::atlasPage);

        var registry = new DynamicLookupRegistry();
        registry.registerCategoryLookup(lookup);

        List<FakeRecipe> staticOrder = List.of(
                crafting,
                redstoneOreRecipe,
                crusher,
                glowstoneOreRecipe,
                redstoneMatRecipe,
                cinnabarOreRecipe,
                centrifuge);

        // Querying Redstone: already ordered Redstone -> Glowstone -> Cinnabar; returns original list unchanged.
        List<FakeRecipe> forRedstone = registry.applyCategoryLookups(
                FocusQuery.outputItem(new ItemStack(Items.REDSTONE)), null, FakeRecipe.class, staticOrder);
        assertSame(staticOrder, forRedstone);

        // Querying Glowstone: Glowstone ore route ranks #1 among ORE pages; non-atlas recipes stay in exact order.
        List<FakeRecipe> forGlowstone = registry.applyCategoryLookups(
                FocusQuery.outputItem(new ItemStack(Items.GLOWSTONE_DUST)), null, FakeRecipe.class, staticOrder);
        assertEquals(
                List.of(
                        crafting,
                        glowstoneOreRecipe,
                        redstoneOreRecipe,
                        cinnabarOreRecipe,
                        crusher,
                        redstoneMatRecipe,
                        centrifuge),
                forGlowstone);

        // Querying Cinnabar proxy: Cinnabar ore route ranks #1 among ORE pages; non-atlas recipes stay in exact order.
        List<FakeRecipe> forCinnabar = registry.applyCategoryLookups(
                FocusQuery.outputItem(new ItemStack(Items.BLAZE_POWDER)), null, FakeRecipe.class, staticOrder);
        assertEquals(
                List.of(
                        crafting,
                        cinnabarOreRecipe,
                        redstoneOreRecipe,
                        glowstoneOreRecipe,
                        crusher,
                        redstoneMatRecipe,
                        centrifuge),
                forCinnabar);

        // Fluid output focus reorders surviving ORE pages as well.
        List<FakeRecipe> forFluid = registry.applyCategoryLookups(
                FocusQuery.outputFluid(FluidAmount.of(Fluids.WATER, 1000)), null, FakeRecipe.class, staticOrder);
        assertEquals(forGlowstone, forFluid);
    }

    @Test
    void neverReinjectsResourcePackFilteredOrePagesAndIgnoresInputOrEmptyFocus() {
        PageKey redstoneOre = new PageKey(MaterialAtlas.Kind.ORE, "redstone");
        PageKey glowstoneOre = new PageKey(MaterialAtlas.Kind.ORE, "glowstone");

        var machine = new FakeRecipe("machine:crusher", null);
        var redstoneOreRecipe = new FakeRecipe("atlas:ore/redstone", redstoneOre);

        var lookup = new AtlasEmiFocusLookup<>(
                FakeRecipe.class,
                new PageSource() {
                    @Override
                    public List<PageKey> orePagesForOutput(ItemStack stack) {
                        return List.of(glowstoneOre, redstoneOre);
                    }

                    @Override
                    public List<PageKey> orePagesForFluidOutput(FluidAmount fluid) {
                        return List.of(glowstoneOre, redstoneOre);
                    }
                },
                FakeRecipe::atlasPage);

        // Glowstone ore page was filtered out by a resource pack: must NOT be re-injected.
        List<FakeRecipe> filtered = List.of(machine, redstoneOreRecipe);
        assertSame(
                filtered, lookup.transform(FocusQuery.outputItem(new ItemStack(Items.GLOWSTONE_DUST)), null, filtered));

        // All ore pages filtered out: list stays untouched.
        List<FakeRecipe> noAtlas = List.of(machine);
        assertSame(
                noAtlas, lookup.transform(FocusQuery.outputItem(new ItemStack(Items.GLOWSTONE_DUST)), null, noAtlas));

        // INPUT and empty queries leave list untouched.
        assertSame(
                filtered, lookup.transform(FocusQuery.inputItem(new ItemStack(Items.GLOWSTONE_DUST)), null, filtered));
        assertSame(filtered, lookup.transform(FocusQuery.empty(FocusQuery.Role.OUTPUT), null, filtered));
    }
}
