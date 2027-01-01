package gregtech.content.recipe;

import com.mojang.serialization.DataResult;
import gregtech.bridge.recipe.GTCustomIngredient;
import gregtech.content.block.OreBlock;
import gregtech.engine.material.ItemMaterialForms;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** A furnace row accepts any valid host of one registered ore, never a different ore or a malformed host. */
public final class NativeOreIngredient extends GTCustomIngredient {
    public static final Type<NativeOreIngredient> TYPE = Type.of(
            ResourceLocation.fromNamespaceAndPath("gt6ce", "native_ore"),
            ResourceLocation.CODEC
                    .flatXmap(
                            id -> {
                                var ingredient = resolve(id);
                                return ingredient == null
                                        ? DataResult.<NativeOreIngredient>error(() -> "Invalid native ore: " + id)
                                        : DataResult.success(ingredient);
                            },
                            ingredient -> DataResult.success(ingredient.id()))
                    .fieldOf("item"),
            buffer -> {
                var id = buffer.readResourceLocation();
                var ingredient = resolve(id);
                if (ingredient == null) throw new IllegalArgumentException("Invalid native ore: " + id);
                return ingredient;
            },
            (buffer, ingredient) -> buffer.writeResourceLocation(ingredient.id()));

    private final BlockItem item;

    private NativeOreIngredient(BlockItem item) {
        this.item = item;
    }

    static @Nullable NativeOreIngredient resolve(ResourceLocation id) {
        var candidate = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (!(candidate instanceof BlockItem item)
                || !(item.getBlock() instanceof OreBlock)
                || !ItemMaterialForms.isNative(item)) return null;
        var ingredient = new NativeOreIngredient(item);
        return ingredient.test(new ItemStack(item)) ? ingredient : null;
    }

    private ResourceLocation id() {
        return BuiltInRegistries.ITEM.getKey(item);
    }

    @Override
    protected Type<NativeOreIngredient> ingredientType() {
        return TYPE;
    }

    @Override
    public boolean test(@Nullable ItemStack stack) {
        return stack != null && stack.is(item) && ItemMaterialForms.usableFormOf(stack) != null;
    }

    @Override
    protected Stream<ItemStack> displayItems() {
        return Stream.of(new ItemStack(item));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof NativeOreIngredient that && item == that.item;
    }

    @Override
    public int hashCode() {
        return item.hashCode();
    }
}
