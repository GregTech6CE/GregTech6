package gregtech.client;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.client.BakedQuadCompat;
import gregtech.bridge.client.GTBakedModel;
import gregtech.bridge.client.GTBakedModelWrapper;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.platform.ModelValues;
import gregtech.content.block.TwigMaterials;
import gregtech.content.registry.GTBlocks;
import gregtech.content.worldgen.SurfaceTwigSkins;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Dynamic wood-specific textures and tints for natural {@link GTBlocks#TWIGS} without a BlockEntity. */
public final class SurfaceTwigModels {
    private static final ModelValues.Key<String> MATERIAL = ModelValues.key();

    private SurfaceTwigModels() {}

    public static void colors(ClientRegistrar.BlockColors colors) {
        colors.register(SurfaceTwigModels::color, GTBlocks.TWIGS.get());
    }

    private static int color(BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int index) {
        if (index == 0 && pos != null) {
            String name = TwigMaterials.tryMaterialName(resolveLevel(level), pos);
            if (name != null && SurfaceTwigSkins.forMaterial(name).tinted()) {
                var material = TwigMaterials.resolveMaterial(name);
                if (material.isValid()) return 0xFF000000 | (material.getColor() & 0xFFFFFF);
            }
        }
        return 0xFFFFFFFF;
    }

    public static void bake(BakedModelMap models) {
        var block = GTBlocks.TWIGS.get();
        var id = Mc.gregtechId("twigs");
        var palette = new Palette();
        for (var state : block.getStateDefinition().getPossibleStates()) {
            var original = models.getState(id, state);
            if (original != null) {
                models.putState(id, state, new TwigModel(original, palette));
            }
        }
    }

    /** Chunk meshing passes RenderChunkRegion/LevelSlice instead of ClientLevel; fall back to the active client level. */
    @Nullable
    private static Level resolveLevel(@Nullable BlockAndTintGetter level) {
        if (level instanceof Level actual) return actual;
        return Minecraft.getInstance().level;
    }

    private record Skin(@Nullable TextureAtlasSprite sprite, int tint) {
        static final Skin DEFAULT = new Skin(null, -1);
    }

    /** One palette per model bake; cleared automatically on resource reload. */
    private static final class Palette {
        private final Map<SurfaceTwigSkins.Skin, Skin> skins = new ConcurrentHashMap<>();
        private final Cache<Faces, List<BakedQuad>> quads =
                CacheBuilder.newBuilder().maximumSize(256).build();

        private record Faces(List<BakedQuad> source, TextureAtlasSprite sprite, int tint) {}

        private Skin select(@Nullable ModelValues data) {
            if (data == null) return Skin.DEFAULT;
            String name = data.get(MATERIAL);
            if (name == null) return Skin.DEFAULT;
            var spec = SurfaceTwigSkins.forMaterial(name);
            if (spec.isDefaultOak()) return Skin.DEFAULT;
            if (spec.tinted() && !TwigMaterials.resolveMaterial(name).isValid()) return Skin.DEFAULT;
            return skins.computeIfAbsent(spec, this::load);
        }

        private Skin load(SurfaceTwigSkins.Skin spec) {
            var sprite = Minecraft.getInstance()
                    .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(ResourceLocation.parse(spec.texture()));
            if (sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation())) return Skin.DEFAULT;
            return new Skin(sprite, spec.tinted() ? 0 : -1);
        }

        private List<BakedQuad> reskin(List<BakedQuad> source, @Nullable TextureAtlasSprite sprite, int tint) {
            if (source.isEmpty() || sprite == null) return source;
            return quads.asMap()
                    .computeIfAbsent(
                            new Faces(source, sprite, tint),
                            faces -> faces.source().stream()
                                    .map(q -> BakedQuadCompat.retexture(q, faces.sprite(), faces.tint()))
                                    .toList());
        }
    }

    private static final class TwigModel extends GTBakedModelWrapper<BakedModel> {
        private final Palette palette;

        private TwigModel(BakedModel original, Palette palette) {
            super(original);
            this.palette = palette;
        }

        @Override
        protected ModelValues modelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelValues data) {
            String material = TwigMaterials.tryMaterialName(resolveLevel(level), pos);
            if (material == null || SurfaceTwigSkins.forMaterial(material).isDefaultOak()) return data;
            return ModelValues.builder().with(MATERIAL, material).build();
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
            return quads(state, side, random, ModelValues.EMPTY, null);
        }

        @Override
        protected List<BakedQuad> quads(
                @Nullable BlockState state,
                @Nullable Direction side,
                RandomSource random,
                ModelValues data,
                @Nullable RenderType layer) {
            var faces = GTBakedModel.quadsOf(originalModel, state, side, random, data, layer);
            var skin = palette.select(data);
            return palette.reskin(faces, skin.sprite(), skin.tint());
        }

        @Override
        protected TextureAtlasSprite particleIcon(ModelValues data) {
            var skin = palette.select(data);
            return skin.sprite() == null ? GTBakedModel.particleIcon(originalModel, data) : skin.sprite();
        }
    }
}
