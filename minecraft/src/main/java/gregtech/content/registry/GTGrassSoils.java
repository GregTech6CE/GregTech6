package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.block.GTGrassBlock;
import gregtech.content.block.GrassSoilCatalog;
import gregtech.content.block.IconSetBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Colored grass-soil blocks from {@link GrassSoilCatalog#SPECS}. */
public final class GTGrassSoils {
    private GTGrassSoils() {}

    public static void initialize(ContentRegistrar registrar) {
        for (GrassSoilCatalog.Spec spec : GrassSoilCatalog.SPECS) {
            registrar.block(
                    REGISTRY_NAMESPACE,
                    spec.id(),
                    () -> {
                        BlockBehaviour.Properties properties =
                                BlockBehaviour.Properties.of().strength(0.6F).sound(SoundType.GRAVEL);
                        return spec.plantSoil()
                                ? new GTGrassBlock(
                                        properties.isValidSpawn((state, level, pos, entity) -> false), spec.side())
                                : new IconSetBlock(properties, spec.side());
                    },
                    bare -> new BlockItem(bare, new Item.Properties().stacksTo(64)));
        }
    }
}
