package gregtech.client;

import gregtech.bridge.client.GTBakedModel;
import gregtech.bridge.client.GTBakedModelWrapper;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.platform.ModelValues;
import gregtech.content.block.energy.AxleBlock;
import gregtech.content.blockentity.energy.AxleBlockEntity;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** Original Textures.BlockIcons.AXLES[axis][face][rotation], using original animated sprites. */
public final class AxleBakedModel extends GTBakedModelWrapper<PipeWireBakedModel> {
    private static final String[][][] TEXTURES = {
        {
            {"horizontal", "right", "left"},
            {"horizontal", "left", "right"},
            {"", "clockwise", "counterclockwise"},
            {"", "counterclockwise", "clockwise"},
            {"vertical", "down", "up"},
            {"vertical", "up", "down"}
        },
        {
            {"", "clockwise", "counterclockwise"},
            {"", "counterclockwise", "clockwise"},
            {"horizontal", "right", "left"},
            {"horizontal", "right", "left"},
            {"horizontal", "right", "left"},
            {"horizontal", "right", "left"}
        },
        {
            {"vertical", "down", "up"},
            {"vertical", "down", "up"},
            {"vertical", "up", "down"},
            {"vertical", "down", "up"},
            {"", "clockwise", "counterclockwise"},
            {"", "counterclockwise", "clockwise"}
        }
    };
    private final PipeWireBakedModel[][] variants = new PipeWireBakedModel[3][3];

    public AxleBakedModel(double half) {
        this(half, ItemTransforms.NO_TRANSFORMS);
    }

    public AxleBakedModel(double half, ItemTransforms transforms) {
        super(make(half, 0, 0).itemTransforms(transforms));
        for (int axis = 0; axis < 3; axis++) {
            for (int rotation = 0; rotation < 3; rotation++) {
                variants[axis][rotation] = make(half, axis, rotation).itemTransforms(transforms);
            }
        }
    }

    private static PipeWireBakedModel make(double half, int axis, int rotation) {
        var faces = new EnumMap<Direction, ResourceLocation>(Direction.class);
        for (var face : Direction.values()) {
            String suffix = TEXTURES[axis][face.ordinal()][rotation];
            faces.put(face, Mc.gregtechId("block/iconsets/axle" + (suffix.isEmpty() ? "" : "_" + suffix)));
        }
        var base = Mc.gregtechId("block/iconsets/axle");
        return new PipeWireBakedModel(half, base, 0, base, 0, 0, null, faces);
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
        int axis = state == null || state.getValue(AxleBlock.NORTH) || state.getValue(AxleBlock.SOUTH)
                ? 0
                : state.getValue(AxleBlock.WEST) || state.getValue(AxleBlock.EAST) ? 2 : 1;
        Integer rotation = data.get(AxleBlockEntity.ROTATION);
        return GTBakedModel.quadsOf(
                variants[axis][state == null || rotation == null ? 0 : Math.max(0, Math.min(2, rotation))],
                state,
                side,
                random,
                data,
                layer);
    }
}
