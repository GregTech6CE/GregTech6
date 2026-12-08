package gregtech.client;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import gregtech.content.block.TwigBlock;
import gregtech.content.registry.GTBlocks;
import gregtech.content.worldgen.SurfaceTwigSkins;
import gregtech.platform.Mc;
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
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
*///?} else {
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
//?}

/** Dynamic wood-specific textures and tints for natural {@link GTBlocks#TWIGS} without a BlockEntity. */
public final class SurfaceTwigModels {
    private static final ModelProperty<String> MATERIAL = new ModelProperty<>();

    private SurfaceTwigModels() {}

    public static void colors(RegisterColorHandlersEvent.Block event) {
        event.register(SurfaceTwigModels::color, GTBlocks.TWIGS.get());
    }

    private static int color(BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int index) {
        if (index == 0 && pos != null) {
            Level world = resolveLevel(level);
            if (world != null) {
                String name = TwigBlock.materialName(world, pos);
                if (SurfaceTwigSkins.forMaterial(name).tinted()) {
                    var material = TwigBlock.resolveMaterial(name);
                    if (material.isValid()) return 0xFF000000 | (material.getColor() & 0xFFFFFF);
                }
            }
        }
        return 0xFFFFFFFF;
    }

    public static void bake(ModelEvent.ModifyBakingResult event) {
        var models = BakedModelMap.of(event.getModels());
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

        private Skin select(@Nullable ModelData data) {
            if (data == null) return Skin.DEFAULT;
            String name = data.get(MATERIAL);
            if (name == null) return Skin.DEFAULT;
            var spec = SurfaceTwigSkins.forMaterial(name);
            if (spec.isDefaultOak()) return Skin.DEFAULT;
            if (spec.tinted() && !TwigBlock.resolveMaterial(name).isValid()) return Skin.DEFAULT;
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

    private static final class TwigModel extends BakedModelWrapper<BakedModel> {
        private final Palette palette;

        private TwigModel(BakedModel original, Palette palette) {
            super(original);
            this.palette = palette;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            Level world = resolveLevel(level);
            if (world == null) return data;
            String material = TwigBlock.materialName(world, pos);
            if (material == null || SurfaceTwigSkins.forMaterial(material).isDefaultOak()) return data;
            return ModelData.builder().with(MATERIAL, material).build();
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
            return getQuads(state, side, random, ModelData.EMPTY, null);
        }

        @Override
        public List<BakedQuad> getQuads(
                @Nullable BlockState state,
                @Nullable Direction side,
                RandomSource random,
                ModelData data,
                @Nullable RenderType layer) {
            var faces = originalModel.getQuads(state, side, random, data, layer);
            var skin = palette.select(data);
            return palette.reskin(faces, skin.sprite(), skin.tint());
        }

        @Override
        public TextureAtlasSprite getParticleIcon(ModelData data) {
            var skin = palette.select(data);
            return skin.sprite() == null ? originalModel.getParticleIcon(data) : skin.sprite();
        }
    }
}
