package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.block.BlackSandBlock;
import gregtech.content.block.BlackSandDefinitions;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Falling black-sand blocks bound to their mineral {@code blockDust} forms. */
public final class GTBlackSands {
    private GTBlackSands() {}

    public static void initialize(ContentRegistrar registrar) {
        for (String id : BlackSandDefinitions.IDS) {
            RegisteredBlock<BlackSandBlock> block = registrar.block(
                    REGISTRY_NAMESPACE,
                    id,
                    () -> new BlackSandBlock(
                            BlockBehaviour.Properties.of().strength(0.5F, 0.5F).sound(SoundType.SAND),
                            BlackSandBlock.spec(id)),
                    bare -> new BlockItem(bare, new Item.Properties().stacksTo(64)));
            GTBlocks.bind(
                    BlockMaterialPrefix.blockDust,
                    GTMaterialRegistry.get(BlackSandDefinitions.SPECS.get(id).material()),
                    block);
        }
    }
}
