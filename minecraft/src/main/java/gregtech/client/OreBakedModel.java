package gregtech.client;

import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.stone.StoneType;
import gregtech.util.BoundedCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;
*///?} else {
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.IDynamicBakedModel;
import net.minecraftforge.client.model.data.ModelData;
//?}
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dynamic ore model: a stone background chosen by the ore block's {@link OreBlock#STONE} block-state
 * property (or, for items, the {@code BlockStateTag}/{@code BlockEntityTag} the stack carries) plus
 * the material's icon-set ore overlay tinted with the material color (tint index 0).
 *
 * <p>The background comes from the ore block's state, not from model data, so no block entity is
 * involved in rendering it. Because it is a custom loader, the blockstate JSON stays the single
 * {@code ""} variant — the 39 host rocks need no asset expansion.
 *
 * <p>Quads are produced by UV-remapping the quads of a template cube model (vanilla stone)
 * onto the target sprites, cached per host rock.
 */
public final class OreBakedModel implements IDynamicBakedModel {
    /** Host-stone id → base texture, keyed by {@link OreHostStone#id()} (see {@code GTOreBlockResolver}). */
    private static final Map<String, ResourceLocation> STONE_TEXTURES = new HashMap<>();
    private static final Map<String, ResourceLocation> BROKEN_TEXTURES = new HashMap<>();
    /** Vanilla end sprites for hosts whose top and bottom differ from their sides, keyed by host id. */
    private record EndTextures(ResourceLocation top, ResourceLocation bottom) {}

    private static final Map<String, EndTextures> END_TEXTURES = Map.of(
            "deepslate",
                    new EndTextures(
                            ResourceLocation.fromNamespaceAndPath("minecraft", "block/deepslate_top"),
                            ResourceLocation.fromNamespaceAndPath("minecraft", "block/deepslate_top")),
            "sandstone",
                    new EndTextures(
                            ResourceLocation.fromNamespaceAndPath("minecraft", "block/sandstone_top"),
                            ResourceLocation.fromNamespaceAndPath("minecraft", "block/sandstone_bottom")));
    static {
        STONE_TEXTURES.put("stone", ResourceLocation.fromNamespaceAndPath("minecraft", "block/stone"));
        STONE_TEXTURES.put("granite", ResourceLocation.fromNamespaceAndPath("minecraft", "block/granite"));
        STONE_TEXTURES.put("diorite", ResourceLocation.fromNamespaceAndPath("minecraft", "block/diorite"));
        STONE_TEXTURES.put("andesite", ResourceLocation.fromNamespaceAndPath("minecraft", "block/andesite"));
        STONE_TEXTURES.put("deepslate", ResourceLocation.fromNamespaceAndPath("minecraft", "block/deepslate"));
        STONE_TEXTURES.put("tuff", ResourceLocation.fromNamespaceAndPath("minecraft", "block/tuff"));
        STONE_TEXTURES.put("netherrack", ResourceLocation.fromNamespaceAndPath("minecraft", "block/netherrack"));
        STONE_TEXTURES.put("end_stone", ResourceLocation.fromNamespaceAndPath("minecraft", "block/end_stone"));
        STONE_TEXTURES.put("sandstone", ResourceLocation.fromNamespaceAndPath("minecraft", "block/sandstone"));
        // Loose sediments — GT6's DUST_ORE hosts.
        STONE_TEXTURES.put("sand", ResourceLocation.fromNamespaceAndPath("minecraft", "block/sand"));
        STONE_TEXTURES.put("red_sand", ResourceLocation.fromNamespaceAndPath("minecraft", "block/red_sand"));
        STONE_TEXTURES.put("gravel", ResourceLocation.fromNamespaceAndPath("minecraft", "block/gravel"));
        STONE_TEXTURES.put("mud", ResourceLocation.fromNamespaceAndPath("minecraft", "block/mud"));
        // Bedrock deposits (unbreakable ores).
        STONE_TEXTURES.put("bedrock", ResourceLocation.fromNamespaceAndPath("minecraft", "block/bedrock"));
        BROKEN_TEXTURES.putAll(STONE_TEXTURES);
        BROKEN_TEXTURES.put("stone", ResourceLocation.fromNamespaceAndPath("minecraft", "block/cobblestone"));
        BROKEN_TEXTURES.put("deepslate", ResourceLocation.fromNamespaceAndPath("minecraft", "block/cobbled_deepslate"));
        for (StoneType type : StoneType.values()) {
            STONE_TEXTURES.put(type.registryId(),
                    ResourceLocation.fromNamespaceAndPath("gt6ce", "block/stones/" + type.textureFolder() + "/stone"));
            BROKEN_TEXTURES.put(type.registryId(),
                    ResourceLocation.fromNamespaceAndPath("gt6ce", "block/stones/" + type.textureFolder() + "/cobble"));
        }
    }

    private final BakedModel template;
    private final ResourceLocation overlayTexture;
    /** GT6 {@code oreDust} sprite for the loose sediment hosts; equals the normal overlay on fallback. */
    private final ResourceLocation sedimentOverlayTexture;
    private record StoneFace(OreHostStone stone, boolean broken, @Nullable Direction side) {}
    private final BoundedCache<StoneFace, List<BakedQuad>> quads = new BoundedCache<>(512);
    private record ModelHost(OreHostStone stone, boolean broken) {}
    /** One host-pinned model for each intact/broken host-rock view. */
    private final Map<ModelHost, BakedModel> stoneModels = new HashMap<>();
    private final ItemOverrides overrides = new ItemOverrides() {
        @Override
        public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable net.minecraft.client.multiplayer.ClientLevel level,
                                  @Nullable LivingEntity entity, int seed) {
            return stoneModel(OreBlock.stoneOfStack(stack), OreBlock.isBrokenStack(stack));
        }
    };

    public OreBakedModel(
            BakedModel template, ResourceLocation overlayTexture, ResourceLocation sedimentOverlayTexture) {
        this.template = template;
        this.overlayTexture = overlayTexture;
        this.sedimentOverlayTexture = sedimentOverlayTexture;
    }

    /**
     * The model to register for states (and to hand to item overrides) whose host rock is
     * {@code stone}: pinned, so the state-less {@code getQuads} and the break particle
     * ({@code BlockModelShaper#getParticleIcon(BlockState)} → {@code ModelData.EMPTY}) still pick
     * the right stone.
     */
    public BakedModel stoneModel(@Nullable OreHostStone stone) {
        return stoneModel(stone, false);
    }

    public BakedModel stoneModel(@Nullable OreHostStone stone, boolean broken) {
        OreHostStone key = stone == null ? OreHostStone.STONE : stone;
        return stoneModels.computeIfAbsent(new ModelHost(key, broken), StoneModel::new);
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand,
                                             @NotNull ModelData extraData, @Nullable RenderType renderType) {
        return quadsFor(OreBlock.stoneOf(state), OreBlock.isBroken(state), side);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        return quadsFor(OreBlock.stoneOf(state), OreBlock.isBroken(state), side);
    }

    private List<BakedQuad> quadsFor(OreHostStone stone, boolean broken, @Nullable Direction side) {
        OreHostStone key = stone == null ? OreHostStone.STONE : stone;
        return quads.computeIfAbsent(new StoneFace(key, broken, side),
                k -> List.copyOf(buildQuads(k.stone(), k.broken(), k.side())));
    }

    private List<BakedQuad> buildQuads(OreHostStone stone, boolean broken, @Nullable Direction side) {
        Map<String, ResourceLocation> textures = broken ? BROKEN_TEXTURES : STONE_TEXTURES;
        TextureAtlasSprite base = sprite(textures.getOrDefault(stone.id(),
                STONE_TEXTURES.get(OreHostStone.STONE.id())));
        // GT6 renders DUST_ORE hosts (sand, red sand, gravel, mud) with the oreDust icon set.
        TextureAtlasSprite overlay = sprite(stone.isSediment() ? sedimentOverlayTexture : overlayTexture);
        List<BakedQuad> source = template.getQuads(null, side, RandomSource.create(42L));
        List<BakedQuad> out = new ArrayList<>(source.size() * 2);
        // Vanilla deepslate and sandstone are columns: their ends use a different texture from
        // their sides, so their ore ends must use those too.
        EndTextures ends = broken ? null : END_TEXTURES.get(stone.id());
        for (BakedQuad quad : source) {
            TextureAtlasSprite faceBase = ends != null
                    ? switch (quad.getDirection()) {
                        case UP -> sprite(ends.top());
                        case DOWN -> sprite(ends.bottom());
                        default -> base;
                    }
                    : base;
            out.add(BakedQuadCompat.retexture(quad, faceBase, -1));
            out.add(BakedQuadCompat.retexture(quad, overlay, 0));
        }
        return out;
    }

    private static TextureAtlasSprite sprite(ResourceLocation texture) {
        return Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(texture);
    }

    private static TextureAtlasSprite stoneSprite(OreHostStone stone, boolean broken) {
        OreHostStone key = stone == null ? OreHostStone.STONE : stone;
        Map<String, ResourceLocation> textures = broken ? BROKEN_TEXTURES : STONE_TEXTURES;
        return sprite(textures.getOrDefault(key.id(), STONE_TEXTURES.get(OreHostStone.STONE.id())));
    }

    /** A model locked to one host rock (block-state view or item NBT variant). */
    private final class StoneModel implements IDynamicBakedModel {
        private final OreHostStone stone;
        private final boolean broken;

        StoneModel(ModelHost host) {
            this.stone = host.stone();
            this.broken = host.broken();
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
            return quadsFor(stone, broken, side);
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
                                        ModelData data, @Nullable RenderType renderType) {
            return quadsFor(stone, broken, side);
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource rand, @NotNull ModelData data) {
            return OreBakedModel.this.getRenderTypes(state, rand, data);
        }

        @Override
        public boolean useAmbientOcclusion() { return true; }
        @Override
        public boolean isGui3d() { return true; }
        @Override
        public boolean usesBlockLight() { return true; }
        @Override
        public boolean isCustomRenderer() { return false; }
        @Override
        public TextureAtlasSprite getParticleIcon() { return stoneSprite(stone, broken); }
        @Override
        public TextureAtlasSprite getParticleIcon(@NotNull ModelData data) { return stoneSprite(stone, broken); }
        @Override
        public ItemTransforms getTransforms() { return OreBakedModel.this.getTransforms(); }
        @Override
        public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource rand, @NotNull ModelData data) {
        return ChunkRenderTypeSet.of(RenderType.cutoutMipped());
    }

    @Override
    public boolean useAmbientOcclusion() { return true; }

    @Override
    public boolean isGui3d() { return true; }

    @Override
    public boolean usesBlockLight() { return true; }

    @Override
    public boolean isCustomRenderer() { return false; }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return stoneSprite(OreHostStone.STONE, false);
    }

    @Override
    public TextureAtlasSprite getParticleIcon(@NotNull ModelData data) {
        // BlockModelShaper#getParticleIcon(BlockState) passes ModelData.EMPTY: the stone is not in the
        // model data any more, and the per-state models (stoneModel) carry it instead.
        return stoneSprite(OreHostStone.STONE, false);
    }

    @Override
    public ItemTransforms getTransforms() {
        ItemTransforms block = BlockItemModelHelper.blockItemTransforms();
        return block != ItemTransforms.NO_TRANSFORMS ? block : template.getTransforms();
    }

    @Override
    public ItemOverrides getOverrides() {
        return overrides;
    }
}
