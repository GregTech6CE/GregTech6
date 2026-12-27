package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import com.mojang.logging.LogUtils;
import gregtech.content.block.IconSetBlock;
import gregtech.content.block.plant.BaleBlock;
import gregtech.content.block.wood.DecorativeLeavesBlock;
import gregtech.content.plant.IconColumnCatalog;
import gregtech.content.plant.IconPlantCatalog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Registers the remaining unclaimed icon and column blocks after every typed block and machine family
 * has claimed its ids: decorative leaves, non-species planks, special logs, and crop/grass bales.
 */
public final class GTRemainingIconBlocks {
    private static final List<RegisteredBlock<Block>> ALL = new ArrayList<>();

    private GTRemainingIconBlocks() {}

    public static List<RegisteredBlock<Block>> all() {
        return List.copyOf(ALL);
    }

    public static void initialize(ContentRegistrar registrar) {
        Set<String> seen = new HashSet<>();
        // Retired single-wire icon id; GTLongDistance owns the tiered long-distance catalog.
        seen.add("long_dist_wire");
        for (var entry : GTBlocks.BLOCKS.entries()) {
            seen.add(entry.id().getPath());
        }
        for (String icon : IconPlantCatalog.BLOCK_ICONS) {
            String id = blockId(icon);
            if (seen.add(id)) {
                add(registrar, id, () -> createIconBlock(icon));
            }
        }
        for (String[] spec : IconColumnCatalog.all()) {
            String id = spec[0];
            if (seen.add(id)) {
                add(registrar, id, () -> createColumnBlock(id, spec[1]));
            }
        }
        LogUtils.getLogger()
                .info(
                        "[gregtech] Remaining original icon/column blocks registered: {} ({})",
                        ALL.size(),
                        ALL.stream().map(h -> h.getId().getPath()).toList());
    }

    private static String blockId(String iconName) {
        return iconName.startsWith("ore_") ? "block_" + iconName : iconName;
    }

    private static void add(ContentRegistrar registrar, String id, Supplier<Block> factory) {
        ALL.add(registrar.block(
                REGISTRY_NAMESPACE, id, factory, bare -> new BlockItem(bare, new Item.Properties().stacksTo(64))));
    }

    private static Block createIconBlock(String iconName) {
        if (iconName.startsWith("leaves_")) {
            return new DecorativeLeavesBlock(
                    BlockBehaviour.Properties.of().strength(0.2F).sound(SoundType.GRASS));
        }
        if (iconName.startsWith("planks_")) {
            return new IconSetBlock(
                    BlockBehaviour.Properties.of().strength(2.0F, 3.0F).sound(SoundType.WOOD), iconName);
        }
        throw new IllegalStateException("Unexpected unclaimed icon block: " + iconName);
    }

    private static Block createColumnBlock(String id, String sideTex) {
        if (id.startsWith("bale_")) {
            BaleBlock.Stage stage = switch (id) {
                case "bale_grass" -> BaleBlock.Stage.FRESH;
                case "bale_grass_dry" -> BaleBlock.Stage.DRY;
                case "bale_grass_moldy" -> BaleBlock.Stage.MOLDY;
                case "bale_grass_rotten" -> BaleBlock.Stage.ROTTEN;
                default -> BaleBlock.Stage.CROP;
            };
            return new BaleBlock(
                    stage, BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GRASS));
        }
        if (sideTex.startsWith("log_")) {
            return new RotatedPillarBlock(
                    BlockBehaviour.Properties.of().strength(2.0F, 3.0F).sound(SoundType.WOOD));
        }
        throw new IllegalStateException("Unexpected unclaimed column block: " + id + " (" + sideTex + ")");
    }
}
