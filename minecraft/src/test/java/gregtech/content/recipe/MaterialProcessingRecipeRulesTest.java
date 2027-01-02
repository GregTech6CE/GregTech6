package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.recipe.SourceOreSiftingRules.GenericOutput;
import gregtech.engine.tool.GTToolHelper;
import gregtech.testjunit.VanillaTestBootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for pure sifting output resolution and wood tool-handle pass-through rules. */
class MaterialProcessingRecipeRulesTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void sifterUsesDeclaredFormAndCountBeforeGemFallback() {
        var material = new GTMaterial(1, "TestApatite", "Test Apatite", 0xFFFFFF);
        var gem = new ItemStack(Items.EMERALD, 1);
        SharedOreSiftingRows.FormStackResolver resolver = (prefix, target, count) ->
                prefix == MaterialPrefix.dustTiny ? new ItemStack(Items.SUGAR, count) : ItemStack.EMPTY;

        var fines = SharedOreSiftingRows.genericOutput(
                new GenericOutput(MaterialPrefix.dustTiny, 3, 0), material, gem, resolver);
        assertFalse(fines.isEmpty(), "declared form must resolve");
        assertTrue(
                ItemStack.matches(fines, new ItemStack(Items.SUGAR, 3)),
                "sifter must preserve the three tiny dusts from the rule, got " + fines);

        var fallback = SharedOreSiftingRows.genericOutput(
                new GenericOutput(MaterialPrefix.gemFlawless, 1, 2), material, gem, resolver);
        assertFalse(fallback.isEmpty(), "missing gem grade must fall back to ordinary gem");
        assertTrue(
                ItemStack.matches(fallback, new ItemStack(Items.EMERALD, 2)),
                "missing gem grade must use the declared fallback count, got " + fallback);
        assertEquals(1, gem.getCount(), "fallback must not mutate the sample gem stack");

        var absent = SharedOreSiftingRows.genericOutput(
                new GenericOutput(MaterialPrefix.gemExquisite, 1, 0), material, gem, resolver);
        assertTrue(absent.isEmpty(), "missing form with zero fallback count must stay empty");
    }

    @Test
    void woodenToolHeadDefaultsToItsOwnWoodHandle() {
        var wood = new GTMaterial(2, "TestWood", "Test Wood", 0x8B5A2B).put(MaterialProperty.WOOD);
        assertSame(wood, GTToolHelper.defaultHandle(wood), "wood tool heads default to their own wood handle");
    }
}
