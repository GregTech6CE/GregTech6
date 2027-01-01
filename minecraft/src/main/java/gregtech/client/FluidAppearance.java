package gregtech.client;

import com.mojang.blaze3d.platform.NativeImage;
import gregtech.bridge.client.ClientFluidVisuals;
import gregtech.bridge.platform.Mc;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.CreativeFluidTankTint;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTexturePolicy;
import gregtech.engine.fluid.FluidVisualPolicy;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/** Resource-pack-aware texture choice used by both world fluids and inventory previews. */
public final class FluidAppearance {
    private record Key(ResourceLocation preferred, FluidTexturePolicy.Kind kind) {}

    private static final Map<Key, ResourceLocation> CACHE = new ConcurrentHashMap<>();
    private static final Map<
                    gregtech.content.data.RegisteredFluids.FluidEntry, gregtech.engine.fluid.FluidVisualPolicy.Visual>
            VISUALS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Integer> SPRITE_AVG_RGB = new ConcurrentHashMap<>();
    private static ResourceManager resources;

    private FluidAppearance() {}

    public static synchronized void clearCache() {
        CACHE.clear();
        VISUALS.clear();
        SPRITE_AVG_RGB.clear();
        resources = null;
    }

    public static synchronized gregtech.engine.fluid.FluidVisualPolicy.Visual appearance(
            gregtech.content.data.RegisteredFluids.FluidEntry entry) {
        ResourceManager current = Minecraft.getInstance().getResourceManager();
        if (current != resources) {
            CACHE.clear();
            VISUALS.clear();
            resources = current;
        }
        return VISUALS.computeIfAbsent(
                entry,
                value -> gregtech.engine.fluid.FluidVisualPolicy.select(
                        value,
                        id -> current.getResource(ResourceLocation.fromNamespaceAndPath(
                                        id.getNamespace(), "textures/" + id.getPath() + ".png"))
                                .isPresent()));
    }

    public static synchronized ResourceLocation texture(ResourceLocation preferred, FluidTexturePolicy.Kind kind) {
        ResourceManager current = Minecraft.getInstance().getResourceManager();
        if (current != resources) {
            CACHE.clear();
            VISUALS.clear();
            resources = current;
        }
        return CACHE.computeIfAbsent(
                new Key(preferred, kind),
                key -> FluidTexturePolicy.select(
                        key.preferred(),
                        key.kind(),
                        id -> current.getResource(ResourceLocation.fromNamespaceAndPath(
                                        id.getNamespace(), "textures/" + id.getPath() + ".png"))
                                .isPresent()));
    }

    /** Returns whether {@code fluid} uses the animated rainbow sprite instead of a flat tint. */
    public static boolean isRainbowFluid(@Nullable FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return false;
        ResourceLocation id = Mc.fluidId(fluid.fluid());
        return id != null && CreativeFluidTankTint.isRainbowFluidId(id.toString());
    }

    /**
     * Resolves a fluid's representative ARGB color for tint-only surfaces (such as the creative
     * fluid tank emblem), avoiding the neutral {@code 0xFFFFFFFF} texture multiplier used by
     * pre-colored fluid sprites.
     */
    public static int representativeTint(@Nullable FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return 0xFFFFFFFF;
        Fluid rawFluid = fluid.fluid();
        if (rawFluid == Fluids.LAVA || rawFluid == Fluids.FLOWING_LAVA) {
            return Materials.Lava.getColor() | 0xFF000000;
        }
        var entry = GTFluids.entryForFluid(rawFluid);
        if (entry != null) {
            int raw = FluidVisualPolicy.rawTint(entry);
            if ((raw & 0xFFFFFF) != 0xFFFFFF) return raw;
        }
        int extTint = ClientFluidVisuals.tintColor(fluid);
        if ((extTint & 0xFFFFFF) != 0xFFFFFF) return extTint;
        ResourceLocation still = ClientFluidVisuals.stillTexture(fluid);
        if (still != null) {
            int sampled = spriteAverageRgb(still);
            if (sampled >= 0) return 0xFF000000 | sampled;
        }
        return extTint;
    }

    private static int spriteAverageRgb(ResourceLocation spriteId) {
        Integer cached = SPRITE_AVG_RGB.get(spriteId);
        if (cached != null) return cached;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getModelManager() == null) return -1;
        TextureAtlasSprite sprite =
                minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(spriteId);
        if (sprite == null) return -1;
        SpriteContents contents = sprite.contents();
        if (contents == null || MissingTextureAtlasSprite.getLocation().equals(contents.name())) return -1;
        NativeImage image = contents.getOriginalImage();
        if (image == null) return -1;
        int w = Math.min(contents.width(), image.getWidth());
        int h = Math.min(contents.height(), image.getHeight());
        if (w <= 0 || h <= 0) return -1;
        int[] pixels = new int[w * h];
        int index = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                pixels[index++] = image.getPixelRGBA(x, y);
            }
        }
        int rgb = CreativeFluidTankTint.averageAbgrPixels(pixels);
        if (rgb >= 0) SPRITE_AVG_RGB.put(spriteId, rgb);
        return rgb;
    }
}
