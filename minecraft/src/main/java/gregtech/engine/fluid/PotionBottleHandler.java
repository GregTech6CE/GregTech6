package gregtech.engine.fluid;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.content.fluid.VanillaPotionBottling;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

/** Native finite bottle capability shared by faucets, tanks and automatic container transfers. */
public final class PotionBottleHandler implements GTFluidHandlerItem {
    private ItemStack container;

    public PotionBottleHandler(ItemStack container) {
        this.container = container;
    }

    public static boolean acceptsItem(Item item) {
        return item instanceof gregtech.content.item.BottleItem
                || item == Items.HONEY_BOTTLE
                || item == Items.GLASS_BOTTLE
                || item == Items.POTION
                || item == Items.SPLASH_POTION
                || item == Items.LINGERING_POTION
                || BuiltInRegistries.ITEM
                        .getKey(item)
                        .equals(ResourceLocation.fromNamespaceAndPath("gt6ce", "bottle_empty"));
    }

    public static ItemStack filled(FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty() || !fluid.isPlain()) return ItemStack.EMPTY;
        if (fluid.fluid() == Fluids.WATER) return FluidCompat.waterBottle();
        if (fluid.fluid() == gregtech.content.food.GTDrinks.fluidForField("Honey"))
            return new ItemStack(Items.HONEY_BOTTLE);
        var bottles = gregtech.content.data.generated.GTBottlesGen.ENTRIES;
        for (int i = 0; i < bottles.length; i += 3) {
            var item = gregtech.content.food.GTFoodItems.itemOrNull(bottles[i]);
            if (item instanceof gregtech.content.item.BottleItem bottle && bottle.fluid() == fluid.fluid())
                return new ItemStack(item);
        }
        return ItemStack.EMPTY;
    }

    /** The portion a filled container holds: one mercury unit (144 mB) or a 250 mB drink. */
    private static int portion(ItemStack stack) {
        return stack.getItem() instanceof gregtech.content.item.BottleItem bottle
                ? bottle.amount()
                : VanillaPotionBottling.AMOUNT;
    }

    /** Reject custom effects/names/components: draining must not silently discard potion data. */
    public static FluidAmount contents(ItemStack stack) {
        if (stack.is(Items.HONEY_BOTTLE)) {
            var honey = gregtech.content.food.GTDrinks.fluidForField("Honey");
            return honey == null ? FluidAmount.EMPTY : FluidAmount.of(honey, VanillaPotionBottling.AMOUNT);
        }
        if (stack.getItem() instanceof gregtech.content.item.BottleItem bottle) {
            var fluid = bottle.fluid();
            return fluid == null ? FluidAmount.EMPTY : FluidAmount.of(fluid, bottle.amount());
        }
        if (!FluidCompat.isWaterPotion(stack)) return FluidAmount.EMPTY;
        return FluidAmount.of(Fluids.WATER, VanillaPotionBottling.AMOUNT);
    }

    @Override
    public ItemStack getContainer() {
        return container;
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return tank == 0 ? contents(container) : FluidAmount.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank == 0 ? portion(container) : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return tank == 0 && !filled(stack).isEmpty();
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        if (container.getCount() != 1
                || container.getItem() instanceof gregtech.content.item.BottleItem
                || container.is(Items.POTION)
                || container.is(Items.SPLASH_POTION)
                || container.is(Items.LINGERING_POTION)
                || container.is(Items.HONEY_BOTTLE)) return 0;
        var result = filled(resource);
        if (result.isEmpty()) return 0;
        int amount = portion(result);
        if (resource.amount() < amount) return 0;
        if (action.execute()) container = result;
        return amount;
    }

    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        var stored = contents(container);
        if (!stored.sameFluid(resource)) return FluidAmount.EMPTY;
        return drain(resource.amountInt(), action);
    }

    @Override
    public FluidAmount drain(int amount, FluidAction action) {
        if (container.getCount() != 1) return FluidAmount.EMPTY;
        var stored = contents(container);
        if (stored.isEmpty() || amount < stored.amount()) return FluidAmount.EMPTY;
        if (action.execute())
            container = container.getItem() instanceof gregtech.content.item.BottleItem
                    ? gregtech.content.item.BottleItem.emptyBottle()
                    : new ItemStack(Items.GLASS_BOTTLE);
        return stored;
    }
}
