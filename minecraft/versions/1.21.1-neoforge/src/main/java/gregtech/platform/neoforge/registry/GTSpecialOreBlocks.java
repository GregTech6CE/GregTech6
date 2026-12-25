package gregtech.platform.neoforge.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.block.*;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.ContentRegistrar;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.RegisteredBlock;
import gregtech.content.registry.RegisteredItem;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Actual original crystal and rock ore blocks from GTIconSetBlocks; no decorative substitutes. */
public final class GTSpecialOreBlocks {
    private static final List<RegisteredBlock<Block>> ALL = new ArrayList<>();

    private GTSpecialOreBlocks() {}

    public static List<RegisteredBlock<Block>> all() {
        return Collections.unmodifiableList(ALL);
    }

    public static void registerAll(ContentRegistrar registrar) {
        for (String icon : SpecialOreDefinitions.ORDERED_ICONS) {
            String id = icon.startsWith("ore_") ? "block_" + icon : icon;
            var block = registrar.block(
                    REGISTRY_NAMESPACE,
                    id,
                    () -> create(icon),
                    bare -> new BlockItem(bare, new Item.Properties().stacksTo(64)));
            ALL.add(block);
        }
        // Original plate/WoodTreated exception is this real, placeable treated plank.
        RegisteredBlock<Block> treated = registrar.blockWithoutItem(
                REGISTRY_NAMESPACE,
                "planks_treated",
                () -> new IconSetBlock(
                        BlockBehaviour.Properties.of().strength(2.0F, 3.0F).sound(SoundType.WOOD), "planks_treated"));
        RegisteredItem<Item> treatedItem = registrar.blockItem(
                REGISTRY_NAMESPACE,
                "planks_treated",
                () -> new BlockItem(treated.get(), new Item.Properties().stacksTo(64)));
        GTItems.bind(MaterialPrefix.plate, gregtech.content.material.generated.WoodMaterials.WoodTreated, treatedItem);
        ALL.add(treated);
    }

    private static Block create(String icon) {
        var rock = RockOreBlock.spec(icon);
        if (rock != null)
            return new RockOreBlock(
                    BlockBehaviour.Properties.of()
                            .strength(1.5F * rock.hardnessMultiplier(), 6.0F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.STONE),
                    icon,
                    rock);
        String slug = icon.substring("crystal_ore_".length());
        return new CrystalOreBlock(
                BlockBehaviour.Properties.of()
                        .strength(0.3F, 0.3F)
                        .requiresCorrectToolForDrops()
                        .sound(SoundType.GLASS),
                icon,
                Character.toUpperCase(slug.charAt(0)) + slug.substring(1));
    }
}
