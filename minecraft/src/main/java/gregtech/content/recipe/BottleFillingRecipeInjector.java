package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.food.BottleFillingRows;
import gregtech.content.food.GTDrinks;
import gregtech.content.item.BottleItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.material.Fluid;

/**
 * GT6's bottle filling rows ({@code MultiItemBottles}): one 1000 mB container plus N empty bottles
 * gives N filled bottles.
 */
public final class BottleFillingRecipeInjector {
    private static final List<String> REGISTERED = new ArrayList<>();

    private BottleFillingRecipeInjector() {}

    /** Recipe ids the last server start added, for tests and reports. */
    public static List<String> registeredIds() {
        return List.copyOf(REGISTERED);
    }

    static int add(GeneratedCraftingSink sink) {
        REGISTERED.clear();
        int added = 0;
        var families = BottleFillingRows.all();
        for (var family : families) added += fill(sink, family);
        Mc.logger().info("Registered {} GT6 bottle filling rows for {} families", added, families.size());
        return added;
    }

    private static int fill(GeneratedCraftingSink sink, BottleFillingRows.Family family) {
        boolean lubricant = "Lubricant".equals(family.fluidKey());
        Item bottle = BuiltInRegistries.ITEM.get(ResourceLocation.parse(family.itemId()));
        if (bottle == Items.AIR) {
            if (lubricant) throw new IllegalStateException("GT6 lubricant bottle item is not registered");
            Mc.logger()
                    .debug(
                            "[gregtech] bottle filling row skipped: {} has no registered bottle item",
                            family.bottleId());
            return 0;
        }
        if (!lubricant) {
            Fluid fluid = GTDrinks.fluidForField(family.fluidKey());
            if (fluid == null) {
                Mc.logger()
                        .debug(
                                "[gregtech] bottle filling row skipped: {} has no registered fluid for {}",
                                family.bottleId(),
                                family.fluidKey());
                return 0;
            }
        }
        ItemStack empty = bottle == Items.HONEY_BOTTLE ? new ItemStack(Items.GLASS_BOTTLE) : BottleItem.emptyBottle();
        if (lubricant && empty.isEmpty()) {
            throw new IllegalStateException("GT6 empty bottle item is not registered");
        }
        Ingredient container = FiniteBottleFillingRecipe.containerIngredient(family.fluidKey());
        Ingredient emptyIngredient = Ingredient.of(empty);
        int added = 0;
        for (int count = 4; count >= 1; count--) {
            NonNullList<Ingredient> ingredients = NonNullList.createWithCapacity(count + 1);
            ingredients.add(container);
            for (int i = 0; i < count; i++) ingredients.add(emptyIngredient);
            ResourceLocation id = Mc.gregtechId("bottles/" + family.bottleId() + "_x" + count);
            ShapelessRecipe base = RecipeLookupCompat.shapeless(
                    id, "gt.bottles", CraftingBookCategory.MISC, new ItemStack(bottle, count), ingredients);
            sink.custom(id, new FiniteBottleFillingRecipe(base));
            REGISTERED.add(id.toString());
            added++;
        }
        return added;
    }
}
