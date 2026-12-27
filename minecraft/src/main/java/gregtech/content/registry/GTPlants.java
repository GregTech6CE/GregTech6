package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import com.mojang.logging.LogUtils;
import gregtech.content.block.IconSetLilyBlock;
import gregtech.content.block.IconSetPlantBlock;
import gregtech.content.block.plant.BedrockFlowerBlock;
import gregtech.content.block.plant.BedrockHexalilyBlock;
import gregtech.content.plant.BedrockFlowers;
import gregtech.content.plant.IconPlantCatalog;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Bush, bedrock flower, sapling, and waterlily registrations over {@link IconPlantCatalog#IDS}. */
public final class GTPlants {
    private static final List<RegisteredBlock<Block>> ALL = new ArrayList<>();

    private GTPlants() {}

    public static List<RegisteredBlock<Block>> all() {
        return List.copyOf(ALL);
    }

    public static void registerAll(ContentRegistrar registrar) {
        for (String id : IconPlantCatalog.IDS) {
            RegisteredBlock<Block> block = registrar.block(
                    REGISTRY_NAMESPACE,
                    id,
                    () -> create(id),
                    bare -> bare instanceof WaterlilyBlock
                            ? new PlaceOnWaterBlockItem(bare, new Item.Properties())
                            : new BlockItem(bare, new Item.Properties().stacksTo(64)));
            ALL.add(block);
        }
        LogUtils.getLogger().info("[gregtech] Registered {} icon plant blocks", ALL.size());
    }

    private static Block create(String id) {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                .instabreak()
                .sound(IconPlantCatalog.lily(id) ? SoundType.LILY_PAD : SoundType.GRASS)
                .lightLevel(state -> IconPlantCatalog.light(id));
        if (id.equals("flower_hexalily")) {
            return new BedrockHexalilyBlock(properties, id);
        }
        if (IconPlantCatalog.lily(id)) {
            return new IconSetLilyBlock(properties, id);
        }
        properties.noCollission();
        BedrockFlowers.Flower flower = BedrockFlowers.byId(id);
        return flower == null
                ? new IconSetPlantBlock(properties, id)
                : new BedrockFlowerBlock(properties, id, flower.desert());
    }
}
