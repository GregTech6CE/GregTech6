package gregtech.content.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gregtech.api.material.GTMaterial;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTShapedCraftingRecipe;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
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
 * Per-template dynamic shaped crafting recipe replacing material-templated
 * {@code OriginalHandCraftingRows} recipes (raw tool heads, machine casings, rods, circular saw
 * blades, electric tool heads, metal storage, 1x wires, and material anvils).
 *
 * <p>Extends {@link GTShapedCraftingRecipe} with {@code isSpecial() == true} so vanilla recipe book
 * and viewer vanilla plugins skip raw templates, while AE2 crafting patterns and native ingredient
 * consumers read per-slot template {@link #getIngredients()} (expanded tool families, shared
 * tags/unions, and all enabled material candidates) without Mixins. Also carries server-authoritative
 * {@code disabledHeadMaterials} over recipe sync so multiplayer clients match server eligibility.</p>
 */
public final class OriginalHandCraftingRecipe extends GTShapedCraftingRecipe {
    public record Payload(
            CraftingBookCategory category,
            String templateId,
            int width,
            int height,
            List<String> disabledHeadMaterials) {
        public Payload {
            category = Objects.requireNonNull(category, "category");
            templateId = Objects.requireNonNull(templateId, "templateId");
            if (width < 1 || width > 3 || height < 1 || height > 3) {
                throw new IllegalArgumentException("Invalid template dimensions: " + width + "x" + height);
            }
            disabledHeadMaterials = disabledHeadMaterials == null ? List.of() : List.copyOf(disabledHeadMaterials);
        }
    }

    private static final MapCodec<Payload> PAYLOAD_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    CraftingBookCategory.CODEC
                            .optionalFieldOf("category", CraftingBookCategory.MISC)
                            .forGetter(Payload::category),
                    Codec.STRING.fieldOf("template").forGetter(Payload::templateId),
                    Codec.intRange(1, 3).fieldOf("width").forGetter(Payload::width),
                    Codec.intRange(1, 3).fieldOf("height").forGetter(Payload::height),
                    Codec.STRING
                            .listOf()
                            .optionalFieldOf("disabled_head_materials", List.of())
                            .forGetter(Payload::disabledHeadMaterials))
            .apply(instance, Payload::new));

    public static final RecipeSerializer<OriginalHandCraftingRecipe> SERIALIZER = CraftingRecipeCompat.codecSerializer(
            OriginalHandCraftingRules.templateRecipeId("unknown"),
            PAYLOAD_CODEC,
            OriginalHandCraftingRecipe::payload,
            OriginalHandCraftingRecipe::fromPayload,
            OriginalHandCraftingRecipe::writeNetwork,
            OriginalHandCraftingRecipe::readNetwork);

    private final String templateId;
    private final int templateWidth;
    private final int templateHeight;
    private final List<String> disabledHeadMaterials;
    private final Set<String> disabledHeadMaterialSet;

    public OriginalHandCraftingRecipe(
            @Nullable ResourceLocation id,
            CraftingBookCategory category,
            String templateId,
            int width,
            int height,
            List<String> disabledHeadMaterials) {
        super(GTShapedCraftingRecipe.shaped(
                id != null ? id : OriginalHandCraftingRules.templateRecipeId(templateId),
                "",
                category,
                width,
                height,
                NonNullList.withSize(width * height, Ingredient.EMPTY),
                ItemStack.EMPTY));
        this.templateId = Objects.requireNonNull(templateId, "templateId");
        this.templateWidth = width;
        this.templateHeight = height;
        this.disabledHeadMaterials = disabledHeadMaterials == null ? List.of() : List.copyOf(disabledHeadMaterials);
        this.disabledHeadMaterialSet = OriginalHandCraftingRules.normalizeDisabledMaterials(this.disabledHeadMaterials);
    }

    private static OriginalHandCraftingRecipe fromPayload(ResourceLocation id, Payload payload) {
        return new OriginalHandCraftingRecipe(
                id,
                payload.category(),
                payload.templateId(),
                payload.width(),
                payload.height(),
                payload.disabledHeadMaterials());
    }

    private Payload payload() {
        return new Payload(category(), templateId, templateWidth, templateHeight, disabledHeadMaterials);
    }

    private static void writeNetwork(FriendlyByteBuf buffer, Payload payload) {
        buffer.writeEnum(payload.category());
        buffer.writeUtf(payload.templateId());
        buffer.writeVarInt(payload.width());
        buffer.writeVarInt(payload.height());
        buffer.writeVarInt(payload.disabledHeadMaterials().size());
        for (String name : payload.disabledHeadMaterials()) {
            buffer.writeUtf(name);
        }
    }

    private static Payload readNetwork(FriendlyByteBuf buffer) {
        CraftingBookCategory category = buffer.readEnum(CraftingBookCategory.class);
        String templateId = buffer.readUtf();
        int width = buffer.readVarInt();
        int height = buffer.readVarInt();
        int disabledCount = buffer.readVarInt();
        List<String> disabled;
        if (disabledCount <= 0) {
            disabled = List.of();
        } else {
            var list = new ArrayList<String>(disabledCount);
            for (int i = 0; i < disabledCount; i++) {
                list.add(buffer.readUtf());
            }
            disabled = List.copyOf(list);
        }
        return new Payload(category, templateId, width, height, disabled);
    }

    public String templateId() {
        return templateId;
    }

    public List<String> disabledHeadMaterials() {
        return disabledHeadMaterials;
    }

    public Set<String> disabledHeadMaterialSet() {
        return disabledHeadMaterialSet;
    }

    public boolean isMaterialDisabled(@Nullable GTMaterial material) {
        return OriginalHandCraftingRules.isMaterialDisabled(material, disabledHeadMaterialSet);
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
        return OriginalHandCraftingRules.templateIngredients(
                templateId, templateWidth, templateHeight, disabledHeadMaterialSet);
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return OriginalHandCraftingRules.matchTemplate(templateId, grid, disabledHeadMaterialSet) != null;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider lookup) {
        OriginalHandCraftingRules.Entry entry =
                OriginalHandCraftingRules.matchTemplate(templateId, grid, disabledHeadMaterialSet);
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
