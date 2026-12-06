package gregtech.mixin;

import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the tag key of a vanilla tag value without resolving tag contents or serializing JSON. */
@Mixin(Ingredient.TagValue.class)
public interface IngredientTagValueAccessor {
    @Accessor("tag")
    TagKey<Item> gt6ce$tag();
}
