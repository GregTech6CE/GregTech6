package gregtech.content.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTCustomIngredient;
import gregtech.bridge.recipe.GTShapelessCraftingRecipe;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.food.GTDrinks;
import gregtech.content.item.BottleItem;
import gregtech.content.item.FluidDisplayItemLike;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidDisplayBinding;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.mod.GregTechIdentity;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

/**
 * GT6 MultiItemBottles: one finite 1000 mB fluid container and one to four empty
 * bottles yield that many filled bottles. The whole 1000 mB is consumed regardless of
 * bottle count; the drained vessel returns in the crafting grid.
 */
public final class FiniteBottleFillingRecipe extends GTShapelessCraftingRecipe {
    public static final RecipeSerializer<FiniteBottleFillingRecipe> SERIALIZER =
            CraftingRecipeCompat.wrapShapelessSerializer(FiniteBottleFillingRecipe::new, r -> r);

    public FiniteBottleFillingRecipe(ShapelessRecipe base) {
        super(base);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }

    @Override
    protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
        var remains = super.onGetRemainingItems(grid);
        for (int slot = 0; slot < grid.size(); slot++) {
            var original = grid.getItem(slot);
            for (var ingredient : getIngredients()) {
                if (CraftingRecipeCompat.customIngredientOf(ingredient) instanceof ContainerIngredient container
                        && container.test(original)) {
                    remains.set(slot, ContainerIngredient.drainOne(original));
                    break;
                }
            }
        }
        return remains;
    }

    public static Ingredient containerIngredient(String fluidKey) {
        return containerIngredient(fluidKey, false);
    }

    public static Ingredient containerIngredient(String fluidKey, boolean allowLubricantBottle) {
        return new ContainerIngredient(fluidKey, allowLubricantBottle).asIngredient();
    }

    /** The lubricant recipe explicitly accepts both source fluids; other keys remain exact. */
    private static Fluid[] acceptedFluids(String fluidKey) {
        var primary = GTDrinks.fluidForField(fluidKey);
        // Not every container1000 key is a drink row: GT6's honey container names its fluid directly.
        if (primary == null) {
            var registered = GTFluids.still(fluidKey);
            primary = registered != null && GTFluids.isPresent(registered) ? registered.get() : null;
        }
        if (!"Lubricant".equals(fluidKey)) return new Fluid[] {primary};
        var alternate = GTFluids.still("Lubricant");
        var rotary = alternate != null && GTFluids.isPresent(alternate) ? alternate.get() : null;
        return new Fluid[] {primary, rotary};
    }

    /** Accepts only a drainable finite 1000 mB item, never the creative/display fluid item. */
    public static final class ContainerIngredient extends GTCustomIngredient {
        public static final MapCodec<ContainerIngredient> CODEC =
                RecordCodecBuilder.mapCodec(instance -> instance.group(
                                Codec.STRING.fieldOf("fluid").forGetter(ContainerIngredient::fluidKey),
                                Codec.BOOL
                                        .optionalFieldOf("allow_lubricant_bottle", false)
                                        .forGetter(ContainerIngredient::allowLubricantBottle))
                        .apply(instance, ContainerIngredient::new));

        public static final Type<ContainerIngredient> TYPE = Type.of(
                ResourceLocation.fromNamespaceAndPath(
                        GregTechIdentity.REGISTRY_NAMESPACE, "finite_fluid_container_1000"),
                CODEC,
                buffer -> new ContainerIngredient(buffer.readUtf(), buffer.readBoolean()),
                (buffer, ingredient) -> {
                    buffer.writeUtf(ingredient.fluidKey);
                    buffer.writeBoolean(ingredient.allowLubricantBottle);
                });

        private final String fluidKey;
        private final boolean allowLubricantBottle;

        public ContainerIngredient(String fluidKey, boolean allowLubricantBottle) {
            validate(fluidKey, allowLubricantBottle);
            this.fluidKey = fluidKey;
            this.allowLubricantBottle = allowLubricantBottle;
        }

        public ContainerIngredient(String fluidKey) {
            this(fluidKey, false);
        }

        private static void validate(String fluidKey, boolean allowLubricantBottle) {
            if (allowLubricantBottle && !"Lubricant".equals(fluidKey)) {
                throw new IllegalArgumentException("250mB bottle alternative is only valid for industrial lubricant");
            }
        }

        @Override
        protected Type<ContainerIngredient> ingredientType() {
            return TYPE;
        }

        public String fluidKey() {
            return fluidKey;
        }

        public boolean allowLubricantBottle() {
            return allowLubricantBottle;
        }

        public ItemStack example() {
            return FiniteCraftingVessels.examples(acceptedFluids(fluidKey)).get(0);
        }

        private static Stream<ItemStack> examplesStream(String fluidKey, boolean allowBottle) {
            Stream<ItemStack> vessels = FiniteCraftingVessels.examples(acceptedFluids(fluidKey)).stream();
            if (!allowBottle) return vessels;
            Item bottle = BuiltInRegistries.ITEM.get(
                    ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, "lubricant_bottle"));
            if (bottle == Items.AIR) throw new IllegalStateException("Missing industrial lubricant bottle");
            return Stream.concat(vessels, Stream.of(new ItemStack(bottle)));
        }

        @Override
        protected Stream<ItemStack> displayItems() {
            return examplesStream(fluidKey, allowLubricantBottle);
        }

        public boolean accepts(Fluid fluid) {
            Fluid expected = GTDrinks.fluidForField(fluidKey);
            if (expected != null && fluid == expected) return true;
            if (!"Lubricant".equals(fluidKey)) return false;
            // GT6's lubricant bottle lists both FL.Lubricant and FL.LubRoCant.
            var rotary = GTFluids.still("Lubricant");
            return rotary != null && GTFluids.isPresent(rotary) && fluid == rotary.get();
        }

        @Override
        public boolean test(@Nullable ItemStack input) {
            if (input == null
                    || input.isEmpty()
                    || input.getItem() instanceof FluidDisplayItemLike
                    || FluidDisplayBinding.hasPayload(input)) return false;
            if (allowLubricantBottle && input.getItem() instanceof BottleItem bottle) return accepts(bottle.fluid());
            var one = input.copyWithCount(1);
            var handler = StackCompat.fluidHandler(one);
            if (handler == null) return false;
            var before = StackCompat.fluidContained(one);
            if (before.isEmpty() || !accepts(before.fluid()) || before.amount() < 1000) return false;
            var requested = before.withAmount(1000);
            var taken = handler.drain(requested, GTFluidHandler.FluidAction.EXECUTE);
            if (!StackCompat.sameFluid(taken, requested) || taken.amount() != 1000) return false;
            var after = StackCompat.fluidContained(handler.getContainer());
            return before.amount() - after.amount() == 1000;
        }

        static ItemStack drainOne(ItemStack input) {
            if (input.getItem() instanceof BottleItem) return BottleItem.emptyBottle();
            var handler = StackCompat.fluidHandlerOrThrow(input.copyWithCount(1));
            var before = StackCompat.fluidContained(input);
            var drained = handler.drain(before.withAmount(1000), GTFluidHandler.FluidAction.EXECUTE);
            if (drained.amount() != 1000) {
                throw new IllegalStateException("Bottle filling recipe did not drain 1000 mB");
            }
            return handler.getContainer();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ContainerIngredient that
                    && allowLubricantBottle == that.allowLubricantBottle
                    && Objects.equals(fluidKey, that.fluidKey);
        }

        @Override
        public int hashCode() {
            return Objects.hash(fluidKey, allowLubricantBottle);
        }
    }
}
