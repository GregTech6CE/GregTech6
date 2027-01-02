package gregtech.content.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTShapelessCraftingRecipe;
import java.util.Objects;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Per-template dynamic shapeless crafting recipe replacing per-rock tile variant cycles and
 * vine-moss masonry rows from {@link StoneCraftingRecipeInjector}.
 *
 * <p>Extends {@link GTShapelessCraftingRecipe} with {@code isSpecial() == true} so vanilla recipe
 * book and viewer vanilla plugins skip raw templates, while AE2 crafting patterns and native
 * ingredient consumers read per-slot template {@link #getIngredients()} without Mixins. Template
 * identity and {@code ingredientCount} are validated against
 * {@link StoneCraftingRules#templateSpec(String)} at decode and construction time so activation,
 * native ingredients, dimension checks, and runtime matching share one source of truth.</p>
 */
public final class StoneShapelessCraftingRecipe extends GTShapelessCraftingRecipe {
    public record Payload(CraftingBookCategory category, String templateId, int ingredientCount) {
        public Payload {
            category = Objects.requireNonNull(category, "category");
            templateId = Objects.requireNonNull(templateId, "templateId");
            if (ingredientCount < 1 || ingredientCount > 9) {
                throw new IllegalArgumentException("Invalid stone shapeless ingredient count: " + ingredientCount);
            }
        }
    }

    static final MapCodec<Payload> PAYLOAD_CODEC = RecordCodecBuilder.<Payload>mapCodec(instance -> instance.group(
                            CraftingBookCategory.CODEC
                                    .optionalFieldOf("category", CraftingBookCategory.BUILDING)
                                    .forGetter(Payload::category),
                            Codec.STRING.fieldOf("template").forGetter(Payload::templateId),
                            Codec.intRange(1, 9).fieldOf("ingredient_count").forGetter(Payload::ingredientCount))
                    .apply(instance, Payload::new))
            .flatXmap(StoneShapelessCraftingRecipe::validatePayload, StoneShapelessCraftingRecipe::validatePayload);

    public static final RecipeSerializer<StoneShapelessCraftingRecipe> SERIALIZER =
            CraftingRecipeCompat.codecSerializer(
                    StoneCraftingRules.templateRecipeId("unknown"),
                    PAYLOAD_CODEC,
                    StoneShapelessCraftingRecipe::payload,
                    StoneShapelessCraftingRecipe::fromPayload,
                    StoneShapelessCraftingRecipe::writeNetwork,
                    StoneShapelessCraftingRecipe::readNetwork);

    private final String templateId;
    private final int ingredientCount;

    public StoneShapelessCraftingRecipe(
            @Nullable ResourceLocation id, CraftingBookCategory category, String templateId, int ingredientCount) {
        super(
                id != null ? id : StoneCraftingRules.templateRecipeId(templateId),
                "",
                category,
                ItemStack.EMPTY,
                NonNullList.withSize(ingredientCount, Ingredient.EMPTY));
        String error = StoneCraftingRules.validateShapelessDeclaration(
                Objects.requireNonNull(templateId, "templateId"), ingredientCount);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        this.templateId = templateId;
        this.ingredientCount = ingredientCount;
    }

    private static DataResult<Payload> validatePayload(Payload payload) {
        String error = StoneCraftingRules.validateShapelessDeclaration(payload.templateId(), payload.ingredientCount());
        return error == null ? DataResult.success(payload) : DataResult.error(() -> error);
    }

    private static StoneShapelessCraftingRecipe fromPayload(ResourceLocation id, Payload payload) {
        return new StoneShapelessCraftingRecipe(
                id, payload.category(), payload.templateId(), payload.ingredientCount());
    }

    private Payload payload() {
        return new Payload(category(), templateId, ingredientCount);
    }

    private static void writeNetwork(FriendlyByteBuf buffer, Payload payload) {
        buffer.writeEnum(payload.category());
        buffer.writeUtf(payload.templateId());
        buffer.writeVarInt(payload.ingredientCount());
    }

    private static Payload readNetwork(FriendlyByteBuf buffer) {
        CraftingBookCategory category = buffer.readEnum(CraftingBookCategory.class);
        String templateId = buffer.readUtf();
        int ingredientCount = buffer.readVarInt();
        return new Payload(category, templateId, ingredientCount);
    }

    public String templateId() {
        return templateId;
    }

    public int ingredientCount() {
        return ingredientCount;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean isIncomplete() {
        return false;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return StoneCraftingRules.shapelessTemplateIngredients(templateId, ingredientCount);
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return StoneCraftingRules.matchShapelessTemplate(templateId, grid) != null;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider lookup) {
        StoneCraftingRules.Entry entry = StoneCraftingRules.matchShapelessTemplate(templateId, grid);
        return entry == null ? ItemStack.EMPTY : entry.output().copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= ingredientCount;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}
