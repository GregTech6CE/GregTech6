package gregtech.mixin;

import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes vanilla ingredient value entries without round-tripping through JSON. */
@Mixin(Ingredient.class)
public interface IngredientValuesAccessor {
    @Accessor("values")
    Ingredient.Value[] gt6ce$values();
}
