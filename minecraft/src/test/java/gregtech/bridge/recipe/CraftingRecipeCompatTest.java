package gregtech.bridge.recipe;

import static gregtech.bridge.recipe.CraftingRecipeCompat.inspectPlainIngredient;
import static gregtech.bridge.recipe.CraftingRecipeCompat.plainCandidates;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.bridge.recipe.CraftingRecipeCompat.PlainIngredientKind;
import gregtech.bridge.stack.StackData;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CraftingRecipeCompatTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void inspectsAnUnboundTagWithoutQueryingEmptinessOrCandidates() {
        var tag = ItemTags.create(ResourceLocation.parse("test:unbound"));
        var ingredient = spy(Ingredient.of(tag));

        assertEquals(
                new PlainIngredientKind.SingleTag(tag.location()), inspectPlainIngredient(ingredient, id -> false));
        verify(ingredient, never()).isEmpty();
        verify(ingredient, never()).getItems();
        assertNull(plainCandidates(ingredient));
    }

    @Test
    void distinguishesSingleItemsFromMixedDeclarations() {
        var stick = ResourceLocation.withDefaultNamespace("stick");
        var mixed = Ingredient.fromValues(Stream.of(
                new Ingredient.TagValue(ItemTags.PLANKS), new Ingredient.ItemValue(new ItemStack(Items.STICK))));

        assertEquals(
                new PlainIngredientKind.Items(true), inspectPlainIngredient(Ingredient.of(Items.STICK), stick::equals));
        assertEquals(new PlainIngredientKind.Items(false), inspectPlainIngredient(mixed, stick::equals));
        assertEquals(new PlainIngredientKind.None(), inspectPlainIngredient(mixed, id -> false));
    }

    @Test
    void onlyAnExplicitBlankCanBeSkipped() {
        var blank = Ingredient.of();
        assertEquals(new PlainIngredientKind.None(), inspectPlainIngredient(blank, id -> true));
        assertEquals(Set.of(), plainCandidates(blank));

        var unresolved = mock(Ingredient.class);
        when(unresolved.isSimple()).thenReturn(true);
        when(unresolved.getItems()).thenReturn(new ItemStack[0]);
        assertNull(plainCandidates(unresolved));

        var marked = new ItemStack(Items.STICK);
        StackData.putString(marked, "sample", "marked");
        assertNull(plainCandidates(Ingredient.of(marked)));
        assertEquals(Set.of(Items.STICK), plainCandidates(Ingredient.of(Items.STICK)));
    }
}
