package gregtech.platform.neoforge.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.plant.*;
import gregtech.content.registry.ContentRegistrar;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.RegisteredBlock;
import java.util.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Actual baseline bush/desert flower/lily factories, over shared source identities. */
public final class GTPlants {
    private GTPlants() {}

    private static final List<RegisteredBlock<Block>> ALL = new ArrayList<>();

    public static List<RegisteredBlock<Block>> all() {
        return List.copyOf(ALL);
    }

    public static void registerAll(ContentRegistrar registrar) {
        for (String id : IconPlantCatalog.IDS) {
            var block = registrar.block(REGISTRY_NAMESPACE, id, () -> create(id), GTBlocks::materialBlockItem);
            ALL.add(block);
        }
        com.mojang.logging.LogUtils.getLogger().info("[gregtech] Native original icon plants: {}", ALL.size());
    }

    private static Block create(String id) {
        var p = BlockBehaviour.Properties.of()
                .instabreak()
                .sound(IconPlantCatalog.lily(id) ? SoundType.LILY_PAD : SoundType.GRASS)
                .lightLevel(state -> IconPlantCatalog.light(id));
        if (id.equals("flower_hexalily")) return new gregtech.content.block.plant.BedrockHexalilyBlock(p, id);
        if (IconPlantCatalog.lily(id)) return new gregtech.content.block.IconSetLilyBlock(p, id);
        p.noCollission();
        var flower = BedrockFlowers.byId(id);
        return flower == null
                ? new gregtech.content.block.IconSetPlantBlock(p, id)
                : new gregtech.content.block.plant.BedrockFlowerBlock(p, id, flower.desert());
    }
}
