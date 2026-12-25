package gregtech.client;

import gregtech.bridge.client.GTBakedModelWrapper;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.platform.ModelValues;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.engine.machine.OrthogonalMachineModels;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;

/** Picks a pre-baked design model from {@code gt.design}. Index 0 keeps the block's own model. */
public final class PartDesignBakedModel extends GTBakedModelWrapper<BakedModel> {
    private static final String DESIGN_DIRECTORY = "block/machine/multiblock/design/";

    private final BakedModel[] designs;

    public PartDesignBakedModel(BakedModel original, BakedModel[] designs) {
        super(original);
        this.designs = designs;
    }

    /** Model path of one design cube, relative to the {@code gt6ce} namespace. */
    public static String modelPath(String folder, int design) {
        return DESIGN_DIRECTORY + folder + "_" + design;
    }

    /** The same cube as a model id, registered and looked up by both platforms. */
    public static ResourceLocation modelId(String folder, int design) {
        return Mc.gregtechId(modelPath(folder, design));
    }

    /**
     * Whether the baked pack can serve {@code modelPath}: the face table always carries its own rows,
     * while any other cube needs a mounted pack that ships {@code models/<modelPath>.json} itself.
     * The resource manager already applies pack {@code filter} rules, so a pack that filters that
     * model out reports it missing.
     */
    public static boolean isDesignAvailable(@Nullable ResourceManager resources, String modelPath) {
        if (OrthogonalMachineModels.contains(modelPath)) return true;
        return resources != null
                && resources
                        .getResource(Mc.gregtechId("models/" + modelPath + ".json"))
                        .isPresent();
    }

    @Override
    protected BakedModel delegate(ModelValues data) {
        Integer design = data == null ? null : data.get(MultiblockPortBlockEntity.DESIGN);
        if (design == null || design <= 0 || design >= designs.length || designs[design] == null) return originalModel;
        return designs[design];
    }
}
