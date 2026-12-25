package gregtech.platform.neoforge.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.block.*;
import gregtech.content.registry.ContentRegistrar;
import gregtech.content.registry.GTBlocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class GTBlackSands {
    private GTBlackSands() {}

    public static void initialize(ContentRegistrar registrar) {
        for (String id : BlackSandDefinitions.IDS) {
            var block = registrar.block(
                    REGISTRY_NAMESPACE,
                    id,
                    () -> new BlackSandBlock(
                            BlockBehaviour.Properties.of().strength(.5f, .5f).sound(SoundType.SAND),
                            BlackSandBlock.spec(id)),
                    GTBlocks::materialBlockItem);
            GTBlocks.bind(
                    gregtech.engine.prefix.BlockMaterialPrefix.blockDust,
                    gregtech.engine.material.GTMaterialRegistry.get(
                            BlackSandDefinitions.SPECS.get(id).material()),
                    block);
        }
    }
}
