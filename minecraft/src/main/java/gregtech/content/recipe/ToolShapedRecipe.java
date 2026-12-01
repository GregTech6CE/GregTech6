package gregtech.content.recipe;

import gregtech.content.item.GTToolItem;
import gregtech.engine.stack.StackCompat;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
//? if >=1.21.1 {
/*import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
*///?} else {
import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//?}

/** Normal shaped crafting, with usable GT tools returned with the specified GT6 durability cost. */
public class ToolShapedRecipe extends GTShapedCraftingRecipe implements gregtech.engine.recipe.AutocraftableCraftingRecipe {
    private final boolean autocraftable;
    private final String constructionColor;
    private final boolean allowMirror;
    private final boolean requireEmptyFluidContainers;
//? if >=1.21.1 {
    /*private final long requiredSlots;
*///?}

    @Override
    public boolean isAutocraftableByGT() {
        return autocraftable;
    }

    public ToolShapedRecipe(ShapedRecipe base) {
        this(base, true);
    }

    public ToolShapedRecipe(ShapedRecipe base, boolean allowMirror) {
        this(base, allowMirror, false);
    }

    public ToolShapedRecipe(ShapedRecipe base, boolean allowMirror, boolean requireEmptyFluidContainers) {
        this(base, allowMirror, requireEmptyFluidContainers, true);
    }

    public ToolShapedRecipe(ShapedRecipe base, boolean allowMirror, boolean requireEmptyFluidContainers, boolean autocraftable) {
        this(base, allowMirror, requireEmptyFluidContainers, autocraftable, "");
    }

    public ToolShapedRecipe(ShapedRecipe base, boolean allowMirror, boolean requireEmptyFluidContainers, boolean autocraftable,
            String constructionColor) {
        this(base, allowMirror, requireEmptyFluidContainers, autocraftable, constructionColor,
                !(base instanceof ToolShapedRecipe));
    }

    /** {@code expandTools} stays off for a base that already carries expanded GT tool ingredients. */
    private ToolShapedRecipe(ShapedRecipe base, boolean allowMirror, boolean requireEmptyFluidContainers, boolean autocraftable,
            String constructionColor, boolean expandTools) {
        super(base);
        if (expandTools) getIngredients().replaceAll(CraftingTools::expand);
        this.allowMirror = allowMirror;
        this.requireEmptyFluidContainers = requireEmptyFluidContainers;
        this.autocraftable = autocraftable;
        this.constructionColor = constructionColor;
        displayConstructionColor();
//? if >=1.21.1 {
        /*requiredSlots = getIngredients().stream().filter(ingredient -> !ingredient.isEmpty()).count();
*///?}
    }

    private static boolean coloredConstruction(ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.world.item.BlockItem item
                && (item.getBlock() instanceof gregtech.content.block.misc.FixedConstructionColor
                    || item.getBlock().defaultBlockState().hasProperty(gregtech.content.block.misc.ColoredConstructionBlock.COLOR));
    }

    private void displayConstructionColor() {
        if (constructionColor.isEmpty()) return;
        var dye = net.minecraft.world.item.DyeColor.byName(constructionColor, null);
        if (dye == null) throw new IllegalArgumentException("Unknown construction color "+constructionColor);
        // Do not resolve tag ingredients here: recipe parsing precedes native tag binding.
        // Peeking at all getItems() arrays would cache empty screw tags for this reload.
        getIngredients().replaceAll(ingredient -> {
            var json = CraftingRecipeCompat.ingredientToJson(ingredient);
            if (!json.isJsonObject() || !json.getAsJsonObject().has("item")) return ingredient;
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(
                    json.getAsJsonObject().get("item").getAsString()));
            var sample = new ItemStack(item);
            return coloredConstruction(sample)
                    ? Ingredient.of(gregtech.content.block.misc.ConcreteBlock.coloredItem(((net.minecraft.world.item.BlockItem) item).getBlock(),
                    dye)) : ingredient;
        });
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        if (matchPlacement(grid) == null) return false;
        if (!constructionColor.isEmpty()) {
            boolean color = false;
            for (int i = 0; i < grid.size(); i++) {
                if (coloredConstruction(grid.getItem(i))) {
                    color |= constructionColor.equals(
                            gregtech.content.block.misc.ColoredConstructionBlock.itemColor(grid.getItem(i)).getName());
                }
            }
            if (!color) return false;
        }
        return toolsUsable(grid);
    }

    /** Every GT tool in the grid has to be a usable tool of its own type. */
    protected boolean toolsUsable(CraftingGridView grid) {
        for (int slot = 0; slot < grid.size(); slot++) if (!allowsGridItem(grid.getItem(slot))) return false;
        return true;
    }

    public final boolean allowsGridItem(ItemStack stack) {
        if (!gregtech.content.item.behavior.BehaviorLighter.usableForCrafting(stack)) return false;
        if (requireEmptyFluidContainers && (gregtech.engine.material.ItemMaterialRegistry.hasStoredContents(stack)
                || !StackCompat.fluidContained(stack).isEmpty())) return false;
        return !(stack.getItem() instanceof GTToolItem || stack.getItem() instanceof gregtech.content.item.ElectricToolItem)
                || GTToolHelper.matchesTool(stack, GTToolHelper.getType(stack));
    }

    private CraftingGridView.ShapedPlacement matchPlacement(CraftingGridView grid) {
//? if >=1.21.1 {
        /*if (allowMirror && (grid.occupiedCount() != requiredSlots
                || grid.width() != getWidth() || grid.height() != getHeight())) return null;
*///?}
        return CraftingGridView.ShapedPlacement.find(this, grid.width(), grid.height(), grid::getItem);
    }

    @Override
    protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
        var result = super.onGetRemainingItems(grid);
        for (int slot = 0; slot < grid.size(); slot++) {
            var original = grid.getItem(slot);
            if (original.getItem() instanceof gregtech.content.item.ElectricToolItem electric) {
                var copy = original.copyWithCount(1);
                electric.consumeInteractionEnergy(
                        copy, gregtech.content.tool.ElectricToolWear.craftEnergy(electric), null);
                result.set(slot, gregtech.content.tool.ElectricToolWear.broken(electric, copy) ? ItemStack.EMPTY : copy);
                continue;
            }
            int cost = GTToolHelper.craftDamage(original);
            if (cost <= 0) continue;
            var copy = original.copyWithCount(1);
            long damage = (long) copy.getDamageValue() + cost;
            if (damage >= copy.getMaxDamage()) result.set(slot, ItemStack.EMPTY);
            else {
                copy.setDamageValue((int) damage);
                result.set(slot, copy);
            }
        }
        drainFiniteIngredients(grid, result);
        return result;
    }

    /** Return finite vessels only from the matched slots, including offsets and permitted mirrors. */
    private void drainFiniteIngredients(CraftingGridView grid, NonNullList<ItemStack> remains) {
        if (getIngredients().stream().noneMatch(FiniteFluidCraftingIngredient::contains))
            return;
        var placement = matchPlacement(grid);
        if (placement == null) return;
        for (int y = 0; y < getHeight(); y++) {
            for (int x = 0; x < getWidth(); x++) {
                int slot = placement.gridSlot(x, y, getWidth(), grid.width());
                var stack = grid.getItem(slot);
                var finite = FiniteFluidCraftingIngredient.matched(getIngredients().get(x + y * getWidth()), stack);
                if (finite != null) remains.set(slot, finite.drainOne(stack));
            }
        }
    }

    public String constructionColor() {
        return constructionColor;
    }

    /** GT6's {@code CR.MIR} for this row: false for every row the original did not opt in to. */
    public boolean allowMirror() {
        return allowMirror;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }

//? if >=1.21.1 {
    /*public static final MapCodec<ToolShapedRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            new ShapedRecipe.Serializer().codec().forGetter((ToolShapedRecipe recipe) -> recipe),
            Codec.BOOL.optionalFieldOf("allow_mirror", false).forGetter((ToolShapedRecipe recipe) -> recipe.allowMirror),
            Codec.BOOL.optionalFieldOf("require_empty_fluid_containers",
                    false).forGetter((ToolShapedRecipe recipe) -> recipe.requireEmptyFluidContainers),
            Codec.BOOL.optionalFieldOf("gregtech_autocraftable", true).forGetter((ToolShapedRecipe recipe) -> recipe.autocraftable),
            Codec.STRING.optionalFieldOf("construction_color", "").forGetter((ToolShapedRecipe recipe) -> recipe.constructionColor)
    ).apply(instance, ToolShapedRecipe::new));

    public static final RecipeSerializer<ToolShapedRecipe> SERIALIZER = new RecipeSerializer<>() {
        @Override
        public MapCodec<ToolShapedRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ToolShapedRecipe> streamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());
        }
    };
*///?} else {
    public static final RecipeSerializer<ToolShapedRecipe> SERIALIZER = new RecipeSerializer<>() {
        private final ShapedRecipe.Serializer vanilla = new ShapedRecipe.Serializer();

        @Override
        public ToolShapedRecipe fromJson(ResourceLocation id, JsonObject json) {
            return new ToolShapedRecipe(vanilla.fromJson(id, json), json.has("allow_mirror") && json.get("allow_mirror").getAsBoolean(),
                    json.has("require_empty_fluid_containers") && json.get("require_empty_fluid_containers").getAsBoolean(),
                    !json.has("gregtech_autocraftable") || json.get("gregtech_autocraftable").getAsBoolean(),
                    json.has("construction_color") ? json.get("construction_color").getAsString() : "");
        }

        @Override
        public ToolShapedRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
            return new ToolShapedRecipe(vanilla.fromNetwork(id, buffer), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                    buffer.readUtf(), false); // The packet already contains the authoritative resolved ingredients.
        }

        @Override
        public void toNetwork(FriendlyByteBuf buffer, ToolShapedRecipe recipe) {
            vanilla.toNetwork(buffer, recipe);
            buffer.writeBoolean(recipe.allowMirror);
            buffer.writeBoolean(recipe.requireEmptyFluidContainers);
            buffer.writeBoolean(recipe.autocraftable);
            buffer.writeUtf(recipe.constructionColor);
        }
    };
//?}
}
