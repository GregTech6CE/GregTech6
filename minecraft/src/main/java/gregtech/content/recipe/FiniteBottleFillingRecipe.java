package gregtech.content.recipe;

import gregtech.content.food.GTDrinks;
import gregtech.content.item.BottleItem;
import gregtech.content.registry.GTFluids;
import gregtech.engine.mod.GregTechIdentity;
import java.util.ArrayList;
import java.util.stream.Stream;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.common.util.RecipeMatcher;
*///?} else {
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.crafting.AbstractIngredient;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.IIngredientSerializer;
import net.minecraftforge.common.util.RecipeMatcher;
//?}

/** Fills bottles from a finite 1000 mB vessel and returns the drained vessel. */
public final class FiniteBottleFillingRecipe extends GTShapelessCraftingRecipe {
    public static final RecipeSerializer<FiniteBottleFillingRecipe> SERIALIZER =
            CraftingRecipeCompat.wrapShapelessSerializer(FiniteBottleFillingRecipe::new, recipe -> recipe);

    public FiniteBottleFillingRecipe(ShapelessRecipe base) {
        super(base);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return matchIngredients(grid) != null;
    }

    private int[] matchIngredients(CraftingGridView grid) {
        var ingredients = getIngredients();
        if (grid.occupiedCount() != ingredients.size()) return null;
        var occupied = new ArrayList<ItemStack>(ingredients.size());
        for (ItemStack stack : grid.items()) if (!stack.isEmpty()) occupied.add(stack);
        return RecipeMatcher.findMatches(occupied, ingredients);
    }

    @Override
    protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
        var remains = super.onGetRemainingItems(grid);
        var matched = matchIngredients(grid);
        if (matched == null) return remains;
        for (int slot = 0, occupied = 0; slot < grid.size(); slot++) {
            var stack = grid.getItem(slot);
            if (stack.isEmpty()) continue;
            var finite = FiniteFluidCraftingIngredient.matched(getIngredients().get(matched[occupied++]), stack);
            if (finite != null) remains.set(slot, finite.drainOne(stack));
        }
        return remains;
    }

//? if <1.21.1 {
    private static final ResourceLocation CONTAINER_ID = ResourceLocation.fromNamespaceAndPath(
            GregTechIdentity.REGISTRY_NAMESPACE, "finite_fluid_container_1000");

    public static ContainerIngredient container(String fluidKey) {
        return new ContainerIngredient(fluidKey, false);
    }

    public static void registerIngredient() {
        CraftingHelper.register(CONTAINER_ID, ContainerIngredient.SERIALIZER);
    }
//?}

    /** Accepts a physical vessel that actually loses the required amount. */
//? if >=1.21.1 {
    /*public record ContainerIngredient(String fluidKey, boolean allowLubricantBottle)
            implements ICustomIngredient, FiniteFluidCraftingIngredient {
        public ContainerIngredient(String fluidKey) {
            this(fluidKey, false);
        }

        public static final MapCodec<ContainerIngredient> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.STRING.fieldOf("fluid").forGetter(ContainerIngredient::fluidKey),
                Codec.BOOL.optionalFieldOf("allow_lubricant_bottle", false)
                        .forGetter(ContainerIngredient::allowLubricantBottle))
                .apply(instance, ContainerIngredient::new));
*///?} else {
    public static final class ContainerIngredient extends AbstractIngredient implements FiniteFluidCraftingIngredient {
        private static final IIngredientSerializer<ContainerIngredient> SERIALIZER = new IIngredientSerializer<>() {
            @Override
            public ContainerIngredient parse(FriendlyByteBuf buffer) {
                return new ContainerIngredient(buffer.readUtf(), buffer.readBoolean());
            }

            @Override
            public ContainerIngredient parse(JsonObject json) {
                return new ContainerIngredient(json.get("fluid").getAsString(),
                        json.has("allow_lubricant_bottle") && json.get("allow_lubricant_bottle").getAsBoolean());
            }

            @Override
            public void write(FriendlyByteBuf buffer, ContainerIngredient ingredient) {
                buffer.writeUtf(ingredient.fluidKey);
                buffer.writeBoolean(ingredient.allowLubricantBottle);
            }
        };
//?}
//? if >=1.21.1 {
        /*public ContainerIngredient {
*///?} else {
        private final String fluidKey;
        private final boolean allowLubricantBottle;

        private ContainerIngredient(String fluidKey, boolean allowLubricantBottle) {
            super(examples(fluidKey, allowLubricantBottle).map(Ingredient.ItemValue::new));
//?}
            if (allowLubricantBottle && !"Lubricant".equals(fluidKey))
                throw new IllegalArgumentException("250mB bottle alternative is only valid for industrial lubricant");
//? if <1.21.1 {
            this.fluidKey = fluidKey;
            this.allowLubricantBottle = allowLubricantBottle;
//?}
        }

        private static Stream<ItemStack> examples(String fluidKey, boolean allowBottle) {
            var primary = primaryFluid(fluidKey);
            var vessels = ("Lubricant".equals(fluidKey)
                    ? FiniteCraftingVessels.examples(primary, registeredFluid("Lubricant"))
                    : FiniteCraftingVessels.examples(primary)).stream();
            if (!allowBottle) return vessels;
            var bottle = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                    GregTechIdentity.REGISTRY_NAMESPACE, "lubricant_bottle"));
            if (bottle == Items.AIR) throw new IllegalStateException("Missing industrial lubricant bottle");
            return Stream.concat(vessels, Stream.of(new ItemStack(bottle)));
        }

        private static @Nullable Fluid registeredFluid(String key) {
            var holder = GTFluids.still(key);
            return GTFluids.isPresent(holder) ? holder.get() : null;
        }

        private static @Nullable Fluid primaryFluid(String key) {
            var drink = GTDrinks.fluidForField(key);
            return drink != null ? drink : registeredFluid(key);
        }

        public boolean accepts(Fluid fluid) {
            return fluid != null && (fluid == primaryFluid(fluidKey)
                    || "Lubricant".equals(fluidKey) && fluid == registeredFluid("Lubricant"));
        }

        @Override
        public boolean test(@Nullable ItemStack input) {
            return remainder(input) != null;
        }

        @Override
        public @Nullable ItemStack remainder(@Nullable ItemStack input) {
            if (!FiniteFluidCraftingIngredient.physical(input)) return null;
            if (allowLubricantBottle && input.getItem() instanceof BottleItem bottle)
                return accepts(bottle.fluid()) ? BottleItem.emptyBottle() : null;
            return FiniteFluidCraftingIngredient.drainVessel(input, 1000, fluid -> accepts(fluid.getFluid()));
        }

        @Override
        public boolean isSimple() {
            return false;
        }

//? if >=1.21.1 {
        /*@Override
        public Stream<ItemStack> getItems() {
            return examples(fluidKey, allowLubricantBottle);
        }

        @Override
        public IngredientType<?> getType() {
            return NeoRecipeSerializers.FINITE_CONTAINER.get();
        }
*///?} else {
        @Override
        public IIngredientSerializer<? extends Ingredient> getSerializer() {
            return SERIALIZER;
        }

        @Override
        public JsonElement toJson() {
            JsonObject json = new JsonObject();
            json.addProperty("type", CONTAINER_ID.toString());
            json.addProperty("fluid", fluidKey);
            if (allowLubricantBottle) json.addProperty("allow_lubricant_bottle", true);
            return json;
        }
//?}
    }
}
