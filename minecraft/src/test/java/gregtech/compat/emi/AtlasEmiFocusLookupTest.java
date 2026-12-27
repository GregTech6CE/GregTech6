package gregtech.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

import gregtech.GregTechConfig;
import gregtech.compat.common.MaterialAtlas;
import gregtech.compat.common.dynamic.DynamicCategoryLookup;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.emi.AtlasEmiFocusLookup.PageKey;
import gregtech.compat.emi.AtlasEmiFocusLookup.PageSource;
import gregtech.engine.fluid.FluidAmount;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.util.flag.FeatureFlagLoader;
*///?} else {
import net.minecraftforge.network.NetworkHooks;
//?}

/** Unit tests for {@link AtlasEmiFocusLookup} primary-ore reordering and host-rock lazy matching. */
final class AtlasEmiFocusLookupTest {
    private static volatile boolean bootstrapped;

    private record FakeRecipe(String id, @Nullable PageKey atlasPage) {}

    @BeforeAll
    static void initBootstrap() {
        if (bootstrapped) {
            return;
        }
        synchronized (AtlasEmiFocusLookupTest.class) {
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

    @AfterEach
    void resetHookState() {
        EmiFocusHook.setHookInstalledForTesting(false);
        GregTechConfig.overrideEmiFocusLookupForTesting(null);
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
        Map<PageKey, FakeRecipe> byPage = Map.of(
                redstoneOre, redstoneOreRecipe,
                glowstoneOre, glowstoneOreRecipe,
                cinnabarOre, cinnabarOreRecipe,
                redstoneMat, redstoneMatRecipe);

        var lookup = new AtlasEmiFocusLookup(
                new PageSource() {
                    @Override
                    public List<PageKey> orePagesForOutput(ItemStack stack) {
                        return oreByOutput.getOrDefault(stack.getItem(), List.of());
                    }

                    @Override
                    public List<PageKey> orePagesForFluidOutput(FluidAmount fluid) {
                        return List.of();
                    }

                    @Override
                    public @Nullable PageKey variantPage(MaterialAtlas.Kind kind, ItemStack stack) {
                        return null;
                    }
                },
                recipe -> ((FakeRecipe) recipe).atlasPage(),
                byPage::get);

        var registry = new DynamicLookupRegistry();
        registry.registerCategoryLookup(lookup);

        // Static EMI order has Redstone first, Glowstone second, Cinnabar third, interleaved with non-atlas entries.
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
                FocusQuery.outputItem(new ItemStack(Items.REDSTONE)),
                null,
                DynamicCategoryLookup.ViewerKind.EMI,
                staticOrder);
        assertSame(staticOrder, forRedstone);

        // Querying Glowstone: Glowstone ore route ranks #1 among ORE pages; non-atlas recipes stay in exact order.
        List<FakeRecipe> forGlowstone = registry.applyCategoryLookups(
                FocusQuery.outputItem(new ItemStack(Items.GLOWSTONE_DUST)),
                null,
                DynamicCategoryLookup.ViewerKind.EMI,
                staticOrder);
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
                FocusQuery.outputItem(new ItemStack(Items.BLAZE_POWDER)),
                null,
                DynamicCategoryLookup.ViewerKind.EMI,
                staticOrder);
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
    }

    @Test
    void lazyMatchesHostRockOreVariantsOnOutputAndInputWithoutDuplicatingExistingPages() {
        PageKey ironOre = new PageKey(MaterialAtlas.Kind.ORE, "iron");
        PageKey ironMat = new PageKey(MaterialAtlas.Kind.MATERIAL, "iron");

        var machine = new FakeRecipe("machine:crusher", null);
        var ironOreRecipe = new FakeRecipe("atlas:ore/iron", ironOre);
        var ironMatRecipe = new FakeRecipe("atlas:material/iron", ironMat);

        Map<PageKey, FakeRecipe> byPage = Map.of(ironOre, ironOreRecipe, ironMat, ironMatRecipe);
        var lookup = new AtlasEmiFocusLookup(
                new PageSource() {
                    @Override
                    public List<PageKey> orePagesForOutput(ItemStack stack) {
                        return stack.is(Items.DEEPSLATE_IRON_ORE) ? List.of(ironOre) : List.of();
                    }

                    @Override
                    public List<PageKey> orePagesForFluidOutput(FluidAmount fluid) {
                        return fluid.fluid() == Fluids.WATER ? List.of(ironOre) : List.of();
                    }

                    @Override
                    public @Nullable PageKey variantPage(MaterialAtlas.Kind kind, ItemStack stack) {
                        if (!stack.is(Items.DEEPSLATE_IRON_ORE)) {
                            return null;
                        }
                        return kind == MaterialAtlas.Kind.ORE ? ironOre : ironMat;
                    }
                },
                recipe -> ((FakeRecipe) recipe).atlasPage(),
                byPage::get);

        // OUTPUT focus on a host-rock variant not statically indexed injects both ORE and MATERIAL atlas pages.
        List<FakeRecipe> initial = List.of(machine);
        List<FakeRecipe> outputResult = lookup.transform(
                FocusQuery.outputItem(new ItemStack(Items.DEEPSLATE_IRON_ORE)),
                null,
                DynamicCategoryLookup.ViewerKind.EMI,
                initial);
        assertEquals(List.of(machine, ironOreRecipe, ironMatRecipe), outputResult);

        // INPUT focus on the same host-rock variant injects both MATERIAL and ORE atlas pages.
        List<FakeRecipe> inputResult = lookup.transform(
                FocusQuery.inputItem(new ItemStack(Items.DEEPSLATE_IRON_ORE)),
                null,
                DynamicCategoryLookup.ViewerKind.EMI,
                initial);
        assertEquals(List.of(machine, ironMatRecipe, ironOreRecipe), inputResult);

        // If both pages are already present, INPUT focus returns the list unchanged without duplicates.
        List<FakeRecipe> alreadyPresent = List.of(machine, ironMatRecipe, ironOreRecipe);
        assertSame(
                alreadyPresent,
                lookup.transform(
                        FocusQuery.inputItem(new ItemStack(Items.DEEPSLATE_IRON_ORE)),
                        null,
                        DynamicCategoryLookup.ViewerKind.EMI,
                        alreadyPresent));

        // Fluid OUTPUT focus resolves ore pages for fluids too.
        List<FakeRecipe> fluidResult = lookup.transform(
                FocusQuery.outputFluid(FluidAmount.of(Fluids.WATER, 1000)),
                null,
                DynamicCategoryLookup.ViewerKind.EMI,
                initial);
        assertEquals(List.of(machine, ironOreRecipe), fluidResult);

        // JEI viewer kind and empty queries are ignored.
        assertSame(
                initial,
                lookup.transform(
                        FocusQuery.outputItem(new ItemStack(Items.DEEPSLATE_IRON_ORE)),
                        null,
                        DynamicCategoryLookup.ViewerKind.JEI,
                        initial));
        assertSame(
                initial,
                lookup.transform(
                        FocusQuery.empty(FocusQuery.Role.OUTPUT),
                        null,
                        DynamicCategoryLookup.ViewerKind.EMI,
                        initial));
    }

    @Test
    void staticHostRockExpansionOnlyRunsWhenEmiFocusHookIsDisabled() {
        EmiFocusHook.setHookInstalledForTesting(false);
        assertTrue(AtlasEmiFocusLookup.shouldExpandOreHosts());

        EmiFocusHook.markHookInstalled();
        GregTechConfig.overrideEmiFocusLookupForTesting(true);
        assertFalse(AtlasEmiFocusLookup.shouldExpandOreHosts());

        GregTechConfig.overrideEmiFocusLookupForTesting(false);
        assertTrue(AtlasEmiFocusLookup.shouldExpandOreHosts());
    }
}
