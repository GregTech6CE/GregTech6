package gregtech.testcompat;

import io.netty.buffer.Unpooled;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
//? if >=1.21.1 {
/*import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.network.connection.ConnectionType;
*///?} else {
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.TransientCraftingContainer;
//?}

/**
 * Test-only crafting, cooking, and recipe-serializer network compatibility helpers across
 * Forge 1.20.1 and NeoForge 1.21.1.
 */
public final class TestRecipeCompat {
    private TestRecipeCompat() {}

//? if >=1.21.1 {
    /*public static boolean matches(CraftingRecipe recipe, CraftingContainer grid, Level level) {
        return recipe.matches(grid.asCraftInput(), level);
    }

    public static boolean matches(
            CraftingRecipe recipe, int width, int height, List<ItemStack> items, Level level) {
        return recipe.matches(CraftingInput.of(width, height, items), level);
    }

    public static ItemStack assemble(CraftingRecipe recipe, CraftingContainer grid, RegistryAccess access) {
        return recipe.assemble(grid.asCraftInput(), access);
    }

    public static ItemStack assemble(
            CraftingRecipe recipe, int width, int height, List<ItemStack> items, RegistryAccess access) {
        return recipe.assemble(CraftingInput.of(width, height, items), access);
    }

    public static NonNullList<ItemStack> remainingItems(
            CraftingRecipe recipe, int width, int height, List<ItemStack> items) {
        return recipe.getRemainingItems(CraftingInput.of(width, height, items));
    }

    public static List<ResourceLocation> matchingCraftingIds(
            RecipeManager manager, CraftingContainer grid, Level level) {
        return manager.getRecipesFor(RecipeType.CRAFTING, grid.asCraftInput(), level).stream()
                .map(RecipeHolder::id)
                .toList();
    }

    public static List<ResourceLocation> matchingCraftingIds(
            RecipeManager manager, int width, int height, List<ItemStack> items, Level level) {
        return manager.getRecipesFor(RecipeType.CRAFTING, CraftingInput.of(width, height, items), level).stream()
                .map(RecipeHolder::id)
                .toList();
    }

    public static <T extends AbstractCookingRecipe> List<T> cookingRecipes(
            RecipeManager manager, RecipeType<T> type) {
        return manager.getAllRecipesFor(type).stream().map(RecipeHolder::value).toList();
    }

    public static ItemStack assembleCooking(
            RecipeManager manager,
            RecipeType<? extends AbstractCookingRecipe> type,
            ItemStack input,
            Level level) {
        var single = new SingleRecipeInput(input);
        return manager.getRecipeFor(type, single, level)
                .map(holder -> holder.value().assemble(single, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    public static boolean hasCookingRecipe(
            RecipeManager manager,
            RecipeType<? extends AbstractCookingRecipe> type,
            ItemStack input,
            Level level) {
        return manager.getRecipeFor(type, new SingleRecipeInput(input), level).isPresent();
    }

    public static <T extends Recipe<?>> T roundTripNetwork(
            RecipeSerializer<T> serializer, ResourceLocation id, T recipe, RegistryAccess access) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access, ConnectionType.NEOFORGE);
        serializer.streamCodec().encode(buf, recipe);
        return serializer.streamCodec().decode(buf);
    }

    public static ShapelessRecipe countingRejectShapeless(
            ResourceLocation id, AtomicInteger counter, ItemStack result, Ingredient... inputs) {
        NonNullList<Ingredient> list = NonNullList.create();
        Collections.addAll(list, inputs);
        return new ShapelessRecipe("", CraftingBookCategory.MISC, result, list) {
            @Override
            public boolean matches(CraftingInput input, Level level) {
                counter.incrementAndGet();
                return false;
            }
        };
    }
*///?} else {
    /** Evaluates {@code recipe.matches} against {@code grid}. */
    public static boolean matches(CraftingRecipe recipe, CraftingContainer grid, Level level) {
        return recipe.matches(grid, level);
    }

    /** Evaluates {@code recipe.matches} against an explicit {@code width x height} stack grid. */
    public static boolean matches(
            CraftingRecipe recipe, int width, int height, List<ItemStack> items, Level level) {
        return recipe.matches(container(width, height, items), level);
    }

    /** Evaluates {@code recipe.assemble} against {@code grid}. */
    public static ItemStack assemble(CraftingRecipe recipe, CraftingContainer grid, RegistryAccess access) {
        return recipe.assemble(grid, access);
    }

    /** Evaluates {@code recipe.assemble} against an explicit {@code width x height} stack grid. */
    public static ItemStack assemble(
            CraftingRecipe recipe, int width, int height, List<ItemStack> items, RegistryAccess access) {
        return recipe.assemble(container(width, height, items), access);
    }

    /** Evaluates {@code recipe.getRemainingItems} against an explicit {@code width x height} stack grid. */
    public static NonNullList<ItemStack> remainingItems(
            CraftingRecipe recipe, int width, int height, List<ItemStack> items) {
        return recipe.getRemainingItems(container(width, height, items));
    }

    /** Lists IDs of all crafting recipes matching {@code grid}. */
    public static List<ResourceLocation> matchingCraftingIds(
            RecipeManager manager, CraftingContainer grid, Level level) {
        return manager.getRecipesFor(RecipeType.CRAFTING, grid, level).stream()
                .map(CraftingRecipe::getId)
                .toList();
    }

    /** Lists IDs of all crafting recipes matching an explicit {@code width x height} stack grid. */
    public static List<ResourceLocation> matchingCraftingIds(
            RecipeManager manager, int width, int height, List<ItemStack> items, Level level) {
        return manager.getRecipesFor(RecipeType.CRAFTING, container(width, height, items), level).stream()
                .map(CraftingRecipe::getId)
                .toList();
    }

    /** Returns all registered cooking recipes of {@code type}, unwrapped from 1.21.1 {@code RecipeHolder}. */
    public static <T extends AbstractCookingRecipe> List<T> cookingRecipes(
            RecipeManager manager, RecipeType<T> type) {
        return manager.getAllRecipesFor(type);
    }

    /** Assembles the first matching cooking recipe of {@code type} for {@code input}, or returns {@link ItemStack#EMPTY}. */
    public static ItemStack assembleCooking(
            RecipeManager manager,
            RecipeType<? extends AbstractCookingRecipe> type,
            ItemStack input,
            Level level) {
        var container = new SimpleContainer(input);
        return manager.getRecipeFor(type, container, level)
                .map(recipe -> recipe.assemble(container, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    /** Returns whether any cooking recipe of {@code type} matches {@code input}. */
    public static boolean hasCookingRecipe(
            RecipeManager manager,
            RecipeType<? extends AbstractCookingRecipe> type,
            ItemStack input,
            Level level) {
        return manager.getRecipeFor(type, new SimpleContainer(input), level).isPresent();
    }

    /** Round-trips {@code recipe} through {@code serializer}'s network codec. */
    public static <T extends Recipe<?>> T roundTripNetwork(
            RecipeSerializer<T> serializer, ResourceLocation id, T recipe, RegistryAccess access) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        serializer.toNetwork(buf, recipe);
        return serializer.fromNetwork(id, buf);
    }

    /** Creates a probe shapeless recipe that increments {@code counter} on each {@code matches} call and returns false. */
    public static ShapelessRecipe countingRejectShapeless(
            ResourceLocation id, AtomicInteger counter, ItemStack result, Ingredient... inputs) {
        NonNullList<Ingredient> list = NonNullList.create();
        Collections.addAll(list, inputs);
        return new ShapelessRecipe(id, "", CraftingBookCategory.MISC, result, list) {
            @Override
            public boolean matches(CraftingContainer input, Level level) {
                counter.incrementAndGet();
                return false;
            }
        };
    }

    private static TransientCraftingContainer container(int width, int height, List<ItemStack> items) {
        var menu = new AbstractContainerMenu(MenuType.CRAFTING, 0) {
            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        var grid = new TransientCraftingContainer(menu, width, height);
        for (int i = 0; i < items.size(); i++) grid.setItem(i, items.get(i));
        return grid;
    }
//?}
}
