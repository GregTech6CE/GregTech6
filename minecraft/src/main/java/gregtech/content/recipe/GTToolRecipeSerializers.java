package gregtech.content.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.engine.tool.GTToolType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * Serializers for the tool crafting rows, so they can be synced to the client like any other recipe.
 *
 * <p>The rows themselves are built from {@link GTToolRecipes} at server start
 * ({@code Loader_ToolCraftingRecipes}); the JSON form exists for completeness and for pack authors who
 * want to re-add a single row ({@code {"type":"gt6ce:tool_crafting","tool":"wrench","pattern":0}}).</p>
 */
public final class GTToolRecipeSerializers {
    private GTToolRecipeSerializers() {}

    /** {@code gt6ce:tool_assembly} */
    public static final ResourceLocation ASSEMBLY_ID = Mc.gregtechId("tool_assembly");
    /** {@code gt6ce:tool_crafting} */
    public static final ResourceLocation CRAFTING_ID = Mc.gregtechId("tool_crafting");
    /** {@code gt6ce:tool_head} */
    public static final ResourceLocation HEAD_ID = Mc.gregtechId("tool_head");

    private static final Codec<GTToolType> TYPE = Codec.STRING.xmap(GTToolType::byId, GTToolType::id);
    private static final ResourceLocation CODEC_ID = Mc.gregtechId("tools/codec");

    private record PatternSpec(GTToolType type, int pattern) {}

    private static final MapCodec<PatternSpec> PATTERN_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    TYPE.fieldOf("tool").forGetter(PatternSpec::type),
                    Codec.INT.optionalFieldOf("pattern", 0).forGetter(PatternSpec::pattern))
            .apply(instance, PatternSpec::new));

    /** Head + handle assembly (GT6 {@code AdvancedCraftingTool}), shapeless. */
    public static final RecipeSerializer<GTToolAssemblyRecipe> ASSEMBLY = CraftingRecipeCompat.codecSerializer(
            CODEC_ID,
            TYPE.fieldOf("tool"),
            GTToolAssemblyRecipe::toolType,
            GTToolAssemblyRecipe::new,
            (buffer, type) -> buffer.writeUtf(type.id()),
            buffer -> GTToolType.byId(buffer.readUtf()));

    /** Shaped one-piece tool row (GT6 {@code OreProcessing_Tool} recipes). */
    public static final RecipeSerializer<GTToolPatternRecipe> CRAFTING = CraftingRecipeCompat.codecSerializer(
            CODEC_ID,
            PATTERN_CODEC,
            recipe -> new PatternSpec(recipe.toolType(), recipe.patternIndex()),
            (id, spec) -> spec.type() == GTToolType.FLINT_AND_TINDER
                    ? new GTFlintAndTinderRecipe(id)
                    : new GTToolCraftingRecipe(id, spec.type(), spec.pattern()),
            GTToolRecipeSerializers::writePattern,
            GTToolRecipeSerializers::readPattern);

    /** Shaped tool head row (GT6 {@code mToolHeadRecipes}). */
    public static final RecipeSerializer<GTToolHeadRecipe> HEAD = CraftingRecipeCompat.codecSerializer(
            CODEC_ID,
            PATTERN_CODEC,
            recipe -> new PatternSpec(recipe.toolType(), recipe.patternIndex()),
            (id, spec) -> new GTToolHeadRecipe(id, spec.type(), spec.pattern()),
            GTToolRecipeSerializers::writePattern,
            GTToolRecipeSerializers::readPattern);

    private static void writePattern(FriendlyByteBuf buffer, PatternSpec spec) {
        buffer.writeUtf(spec.type().id());
        buffer.writeVarInt(spec.pattern());
    }

    private static PatternSpec readPattern(FriendlyByteBuf buffer) {
        return new PatternSpec(GTToolType.byId(buffer.readUtf()), buffer.readVarInt());
    }
}
