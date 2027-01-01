package gregtech.content.recipe;

import com.mojang.serialization.Codec;
import gregtech.bridge.recipe.GTCustomIngredient;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.food.GTDrinks;
import gregtech.content.item.BottleItem;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

/** The original container250 torch ingredient consumes one finite quarter-bucket portion. */
public final class QuarterFluidCraftingIngredient extends GTCustomIngredient {
    private static volatile @Nullable Map<Fluid, List<Item>> bottlesByFluid;
    public static final Type<QuarterFluidCraftingIngredient> TYPE = Type.of(
            ResourceLocation.fromNamespaceAndPath("gt6ce", "finite_fluid_container_250"),
            Codec.STRING
                    .xmap(QuarterFluidCraftingIngredient::new, value -> value.fluidKey)
                    .fieldOf("fluid"),
            buffer -> new QuarterFluidCraftingIngredient(buffer.readUtf()),
            (buffer, ingredient) -> buffer.writeUtf(ingredient.fluidKey));

    private final String fluidKey;

    public QuarterFluidCraftingIngredient(String fluidKey) {
        this.fluidKey = fluidKey;
    }

    @Override
    protected Type<QuarterFluidCraftingIngredient> ingredientType() {
        return TYPE;
    }

    @Override
    public boolean test(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || CreativeFluidTankData.isCreativeTank(stack)) return false;
        var wanted = GTDrinks.fluidForField(fluidKey);
        if (wanted == null) return false;
        if (stack.getItem() instanceof BottleItem bottle) return bottle.fluid() == wanted;
        var handler = StackCompat.fluidHandler(stack.copyWithCount(1));
        if (handler == null) return false;
        var before = StackCompat.fluidContained(handler.getContainer());
        if (before.isEmpty() || before.fluid() != wanted || before.amount() != 250) return false;
        var requested = FluidAmount.of(wanted, 250);
        var taken = handler.drain(requested, GTFluidHandler.FluidAction.EXECUTE);
        if (!StackCompat.sameFluid(taken, requested) || taken.amount() != 250) return false;
        var after = StackCompat.fluidContained(handler.getContainer());
        return before.amount() - after.amount() == 250;
    }

    public ItemStack drainOne(ItemStack stack) {
        if (!test(stack)) throw new IllegalStateException("Invalid finite 250 mB crafting ingredient");
        if (stack.getItem() instanceof BottleItem) return BottleItem.emptyBottle();
        var handler = StackCompat.fluidHandlerOrThrow(stack.copyWithCount(1));
        var drained = handler.drain(
                FluidAmount.of(GTDrinks.fluidForField(fluidKey), 250), GTFluidHandler.FluidAction.EXECUTE);
        if (drained.amount() != 250) throw new IllegalStateException("Torch recipe did not drain 250 mB");
        return handler.getContainer();
    }

    @Override
    protected Stream<ItemStack> displayItems() {
        var fluid = GTDrinks.fluidForField(fluidKey);
        var bottles = fluid == null
                ? Stream.<ItemStack>empty()
                : bottlesByFluid().getOrDefault(fluid, List.of()).stream().map(ItemStack::new);
        return Stream.concat(bottles, FiniteCraftingVessels.examples(250, fluid).stream());
    }

    static void clearCache() {
        bottlesByFluid = null;
    }

    private static Map<Fluid, List<Item>> bottlesByFluid() {
        var cached = bottlesByFluid;
        if (cached != null) return cached;
        var index = new IdentityHashMap<Fluid, List<Item>>();
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof BottleItem bottle && bottle.fluid() != null) {
                index.computeIfAbsent(bottle.fluid(), ignored -> new ArrayList<>())
                        .add(item);
            }
        }
        var frozen = new IdentityHashMap<Fluid, List<Item>>(index.size());
        index.forEach((fluid, items) -> frozen.put(fluid, List.copyOf(items)));
        if (!frozen.isEmpty()) bottlesByFluid = frozen;
        return frozen;
    }

    @Override
    protected boolean isDisplayEmpty() {
        return false;
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof QuarterFluidCraftingIngredient that && Objects.equals(fluidKey, that.fluidKey);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(fluidKey);
    }
}
