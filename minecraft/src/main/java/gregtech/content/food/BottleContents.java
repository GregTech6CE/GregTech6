package gregtech.content.food;

import gregtech.content.item.BottleItem;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.stack.StackCompat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.material.Fluids;

/** Actual crate contents. Unknown/custom empty payloads are never invented as water. */
public final class BottleContents {
    private BottleContents() {}

    public static FluidAmount resolve(ItemStack stack) {
        if (stack.isEmpty()
                || stack.is(Items.GLASS_BOTTLE)
                || stack.is(BottleItem.emptyBottle().getItem())) return FluidAmount.EMPTY;
        if (stack.getItem() instanceof BottleItem bottle) {
            var fluid = bottle.fluid();
            return fluid == null ? FluidAmount.EMPTY : FluidAmount.of(fluid, bottle.amount());
        }
        // Preserve third-party fluid stack tags/components for texture and tint extensions.
        var contained = StackCompat.fluidContained(stack);
        if (!contained.isEmpty()) return contained;
        String field = stack.is(Items.HONEY_BOTTLE) ? "Honey" : stack.is(Items.DRAGON_BREATH) ? "Dragon_Breath" : null;
        if (field != null) {
            var fluid = GTDrinks.fluidForField(field);
            return fluid == null ? FluidAmount.EMPTY : FluidAmount.of(fluid, BottleItem.BOTTLE_AMOUNT);
        }
        // Experience bottles keep a liquid inset; the crate renderer supplies the original green.
        if (stack.is(Items.EXPERIENCE_BOTTLE)) return FluidAmount.of(Fluids.WATER, BottleItem.BOTTLE_AMOUNT);
        // Vanilla normal/splash/lingering potions intentionally use water plus their potion tint.
        return stack.getItem() instanceof PotionItem
                ? FluidAmount.of(Fluids.WATER, BottleItem.BOTTLE_AMOUNT)
                : FluidAmount.EMPTY;
    }
}
