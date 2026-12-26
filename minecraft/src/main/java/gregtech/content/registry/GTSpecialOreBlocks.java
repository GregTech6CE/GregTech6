package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.block.CrystalOreBlock;
import gregtech.content.block.IconSetBlock;
import gregtech.content.block.RockOreBlock;
import gregtech.content.block.SpecialOreDefinitions;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.generated.WoodMaterials;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Crystal and rock ore blocks plus the treated wood plank bound as {@code plate/WoodTreated}. */
public final class GTSpecialOreBlocks {
    private static final List<RegisteredBlock<Block>> ALL = new ArrayList<>();

    private GTSpecialOreBlocks() {}

    public static List<RegisteredBlock<Block>> all() {
        return Collections.unmodifiableList(ALL);
    }

    public static void registerAll(ContentRegistrar registrar) {
        for (String icon : SpecialOreDefinitions.ORDERED_ICONS) {
            String id = icon.startsWith("ore_") ? "block_" + icon : icon;
            RegisteredBlock<Block> block = registrar.block(
                    REGISTRY_NAMESPACE,
                    id,
                    () -> create(icon),
                    bare -> new BlockItem(bare, new Item.Properties().stacksTo(64)));
            ALL.add(block);
        }
        // GT6 Loader_Woods: the treated plank block is also the canonical plate/WoodTreated item.
        RegisteredBlock<Block> treated = registrar.blockWithoutItem(
                REGISTRY_NAMESPACE,
                "planks_treated",
                () -> new IconSetBlock(
                        BlockBehaviour.Properties.of().strength(2.0F, 3.0F).sound(SoundType.WOOD), "planks_treated"));
        RegisteredItem<Item> treatedItem = registrar.blockItem(
                REGISTRY_NAMESPACE,
                "planks_treated",
                () -> new BlockItem(treated.get(), new Item.Properties().stacksTo(64)));
        GTItems.bind(MaterialPrefix.plate, WoodMaterials.WoodTreated, treatedItem);
        ALL.add(treated);
    }

    private static Block create(String icon) {
        RockOreBlock.Spec rock = RockOreBlock.spec(icon);
        if (rock != null) {
            return new RockOreBlock(
                    BlockBehaviour.Properties.of()
                            .strength(1.5F * rock.hardnessMultiplier(), 6.0F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.STONE),
                    icon,
                    rock);
        }
        String slug = icon.substring("crystal_ore_".length());
        String materialName = Character.toUpperCase(slug.charAt(0)) + slug.substring(1);
        return new CrystalOreBlock(
                BlockBehaviour.Properties.of()
                        .strength(0.3F, 0.3F)
                        .requiresCorrectToolForDrops()
                        .sound(SoundType.GLASS),
                icon,
                materialName);
    }
}
