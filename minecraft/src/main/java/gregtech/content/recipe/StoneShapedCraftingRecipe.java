package gregtech.content.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTShapedCraftingRecipe;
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
 * Per-template dynamic shaped crafting recipe replacing per-rock masonry rows from
 * {@link StoneCraftingRecipeInjector}.
 *
 * <p>Extends {@link GTShapedCraftingRecipe} with {@code isSpecial() == true} so vanilla recipe book
 * and viewer vanilla plugins skip raw templates, while AE2 crafting patterns and native ingredient
 * consumers read per-slot template {@link #getIngredients()} (expanded GT tool families and all
 * rock/variant candidates) without Mixins. Template dimensions and {@code allowMirror} are
 * validated against {@link StoneCraftingRules#templateSpec(String)} at decode and construction time
 * so activation, native ingredients, dimension checks, and runtime matching share one source of
 * truth.</p>
 */
public final class StoneShapedCraftingRecipe extends GTShapedCraftingRecipe {
    public record Payload(
            CraftingBookCategory category, String templateId, int width, int height, boolean allowMirror) {
        public Payload {
            category = Objects.requireNonNull(category, "category");
            templateId = Objects.requireNonNull(templateId, "templateId");
            if (width < 1 || width > 3 || height < 1 || height > 3) {
                throw new IllegalArgumentException("Invalid stone template dimensions: " + width + "x" + height);
            }
        }
    }

    static final MapCodec<Payload> PAYLOAD_CODEC = RecordCodecBuilder.<Payload>mapCodec(instance -> instance.group(
                            CraftingBookCategory.CODEC
                                    .optionalFieldOf("category", CraftingBookCategory.BUILDING)
                                    .forGetter(Payload::category),
                            Codec.STRING.fieldOf("template").forGetter(Payload::templateId),
                            Codec.intRange(1, 3).fieldOf("width").forGetter(Payload::width),
                            Codec.intRange(1, 3).fieldOf("height").forGetter(Payload::height),
                            Codec.BOOL.optionalFieldOf("allow_mirror", false).forGetter(Payload::allowMirror))
                    .apply(instance, Payload::new))
            .flatXmap(StoneShapedCraftingRecipe::validatePayload, StoneShapedCraftingRecipe::validatePayload);

    public static final RecipeSerializer<StoneShapedCraftingRecipe> SERIALIZER = CraftingRecipeCompat.codecSerializer(
            StoneCraftingRules.templateRecipeId("unknown"),
            PAYLOAD_CODEC,
            StoneShapedCraftingRecipe::payload,
            StoneShapedCraftingRecipe::fromPayload,
            StoneShapedCraftingRecipe::writeNetwork,
            StoneShapedCraftingRecipe::readNetwork);

    private final String templateId;
    private final int templateWidth;
    private final int templateHeight;
    private final boolean allowMirror;

    public StoneShapedCraftingRecipe(
            @Nullable ResourceLocation id,
            CraftingBookCategory category,
            String templateId,
            int width,
            int height,
            boolean allowMirror) {
        super(GTShapedCraftingRecipe.shaped(
                id != null ? id : StoneCraftingRules.templateRecipeId(templateId),
                "",
                category,
                width,
                height,
                NonNullList.withSize(width * height, Ingredient.EMPTY),
                ItemStack.EMPTY));
        String error = StoneCraftingRules.validateShapedDeclaration(
                Objects.requireNonNull(templateId, "templateId"), width, height, allowMirror);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        this.templateId = templateId;
        this.templateWidth = width;
        this.templateHeight = height;
        this.allowMirror = allowMirror;
    }

    private static DataResult<Payload> validatePayload(Payload payload) {
        String error = StoneCraftingRules.validateShapedDeclaration(
                payload.templateId(), payload.width(), payload.height(), payload.allowMirror());
        return error == null ? DataResult.success(payload) : DataResult.error(() -> error);
    }

    private static StoneShapedCraftingRecipe fromPayload(ResourceLocation id, Payload payload) {
        return new StoneShapedCraftingRecipe(
                id, payload.category(), payload.templateId(), payload.width(), payload.height(), payload.allowMirror());
    }

    private Payload payload() {
        return new Payload(category(), templateId, templateWidth, templateHeight, allowMirror);
    }

    private static void writeNetwork(FriendlyByteBuf buffer, Payload payload) {
        buffer.writeEnum(payload.category());
        buffer.writeUtf(payload.templateId());
        buffer.writeVarInt(payload.width());
        buffer.writeVarInt(payload.height());
        buffer.writeBoolean(payload.allowMirror());
    }

    private static Payload readNetwork(FriendlyByteBuf buffer) {
        CraftingBookCategory category = buffer.readEnum(CraftingBookCategory.class);
        String templateId = buffer.readUtf();
        int width = buffer.readVarInt();
        int height = buffer.readVarInt();
        boolean allowMirror = buffer.readBoolean();
        return new Payload(category, templateId, width, height, allowMirror);
    }

    public String templateId() {
        return templateId;
    }

    public boolean allowMirror() {
        return allowMirror;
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
        return StoneCraftingRules.shapedTemplateIngredients(templateId, templateWidth, templateHeight);
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return StoneCraftingRules.matchShapedTemplate(templateId, grid) != null;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider lookup) {
        StoneCraftingRules.Entry entry = StoneCraftingRules.matchShapedTemplate(templateId, grid);
        return entry == null ? ItemStack.EMPTY : entry.output().copy();
    }

    @Override
    protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
        var remaining = super.onGetRemainingItems(grid);
        CraftingTools.applyCraftingToolRemainders(grid, remaining);
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width >= templateWidth && height >= templateHeight;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}
