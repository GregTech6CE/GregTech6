package gregtech.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.mod.ModData;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.OreGenerationSummary;
import gregtech.content.worldgen.OreSourceCatalog;
import gregtech.content.worldgen.WorldgenDatapackConfig;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class GregTechJEIPluginPagesTest {
    @BeforeAll
    static void initMaterials() {
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this JVM already bound loader presence.
        }
        gregtech.content.data.MaterialPrefixes.bootstrap();
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
    }

    @Test
    void atlasPagesRebuildWhenCatalogChangesEvenWithIdenticalSummary() {
        var summary = new OreGenerationSummary(
                Map.of(
                        OreVeinDeclaration.OVERWORLD,
                        new OreGenerationSummary.Dimension(new HeightRange(-64, 319), true, true)),
                Map.of(),
                100,
                Map.of(),
                100);
        var ops = new ArrayList<String>();
        var builds = new AtomicInteger();
        var type = RecipeType.create("gt6ce", "test_atlas_pages", String.class);
        var pages = new GregTechJEIPlugin.Pages<GregTechJEIPlugin.AtlasKey, String>(
                type, key -> List.of("v" + builds.incrementAndGet()));

        BiConsumer<RecipeType<String>, List<String>> registerAdd = (t, list) -> ops.add("register:" + list);
        BiConsumer<RecipeType<String>, List<String>> hide = (t, list) -> ops.add("hide:" + list);
        BiConsumer<RecipeType<String>, List<String>> unhide = (t, list) -> ops.add("unhide:" + list);
        BiConsumer<RecipeType<String>, List<String>> add = (t, list) -> ops.add("add:" + list);

        var firstCatalog = OreSourceCatalog.current();
        try {
            var firstKey = new GregTechJEIPlugin.AtlasKey(summary, firstCatalog);
            pages.register(registerAdd, firstKey);
            pages.show(hide, unhide, add, new GregTechJEIPlugin.AtlasKey(summary, firstCatalog));
            assertEquals(1, builds.get());

            OreSourceCatalog.reloadDatapack();
            var reloadedCatalog = OreSourceCatalog.current();
            var reloadedKey = new GregTechJEIPlugin.AtlasKey(summary, reloadedCatalog);
            pages.show(hide, unhide, add, reloadedKey);
            assertEquals(2, builds.get());

            pages.show(hide, unhide, add, firstKey);
            assertEquals(2, builds.get());
            assertEquals(List.of("register:[v1]", "hide:[v1]", "add:[v2]", "hide:[v2]", "unhide:[v1]"), ops);
        } finally {
            WorldgenDatapackConfig.resetToDefaults();
            OreSourceCatalog.reloadDatapack();
        }
    }

    @Test
    void removeHiddenIngredientsSkipsJeiCallWhenNothingToHide() {
        VanillaTestBootstrap.ensureBootstrapped();
        var ingredients = mock(IIngredientManager.class);
        when(ingredients.getAllIngredients(VanillaTypes.ITEM_STACK))
                .thenReturn(List.of(new ItemStack(Items.IRON_INGOT)));

        GregTechJEIPlugin.removeHiddenIngredients(ingredients);

        verify(ingredients, never()).removeIngredientsAtRuntime(any(), any());
    }
}
