package gregtech.content.recipe;

import gregtech.bridge.recipe.GTCustomIngredient;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/** Matches block items against a block tag, not a similarly named item tag. */
public final class BlockTagCraftingIngredient extends GTCustomIngredient {
    public static final Type<BlockTagCraftingIngredient> TYPE = Type.of(
            ResourceLocation.fromNamespaceAndPath("gt6ce", "block_tag"),
            TagKey.codec(Registries.BLOCK)
                    .xmap(BlockTagCraftingIngredient::new, ingredient -> ingredient.tag)
                    .fieldOf("tag"),
            buffer -> new BlockTagCraftingIngredient(TagKey.create(Registries.BLOCK, buffer.readResourceLocation())),
            (buffer, ingredient) -> buffer.writeResourceLocation(ingredient.tag.location()));

    private final TagKey<Block> tag;

    public BlockTagCraftingIngredient(TagKey<Block> tag) {
        this.tag = tag;
    }

    @Override
    protected Type<BlockTagCraftingIngredient> ingredientType() {
        return TYPE;
    }

    @Override
    public boolean test(@Nullable ItemStack stack) {
        return stack != null
                && !stack.isEmpty()
                && stack.getItem() instanceof BlockItem item
                && item.getBlock().defaultBlockState().is(tag);
    }

    @Override
    protected Stream<ItemStack> displayItems() {
        return StreamSupport.stream(BuiltInRegistries.BLOCK.getTagOrEmpty(tag).spliterator(), false)
                .map(holder -> new ItemStack(holder.value()))
                .filter(stack -> !stack.isEmpty());
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof BlockTagCraftingIngredient ingredient && tag.equals(ingredient.tag);
    }

    @Override
    public int hashCode() {
        return tag.hashCode();
    }
}
