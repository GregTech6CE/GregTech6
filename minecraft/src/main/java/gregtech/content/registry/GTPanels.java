package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.block.misc.PanelBlock;
import gregtech.content.item.PanelBlockItem;
import gregtech.content.item.PanelItem;
import gregtech.content.transport.PanelCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Legacy saved panel blocks and cover-only panel items from {@link PanelCatalog#ALL}. */
public final class GTPanels {
    private static final Set<String> BLOCK_PANEL_MATERIALS =
            Set.of("wood", "concrete", "cfoam", "asphalt", "colored_gray", "colored_black");
    private static final List<RegisteredBlock<PanelBlock>> ALL = new ArrayList<>();

    private GTPanels() {}

    public static List<RegisteredBlock<PanelBlock>> all() {
        return List.copyOf(ALL);
    }

    public static void initialize(ContentRegistrar registrar) {
        for (PanelCatalog.Spec variant : PanelCatalog.ALL) {
            if (BLOCK_PANEL_MATERIALS.contains(variant.material())) {
                ALL.add(registrar.block(
                        REGISTRY_NAMESPACE,
                        variant.id(),
                        () -> new PanelBlock(
                                variant.material(),
                                variant.tint(),
                                BlockBehaviour.Properties.of()
                                        .mapColor(mapColor(variant.mapColor()))
                                        .strength(variant.hardness(), variant.hardness())
                                        .requiresCorrectToolForDrops()),
                        panel -> new PanelBlockItem(panel, new Item.Properties())));
            }
        }
        for (PanelCatalog.Spec variant : PanelCatalog.ALL) {
            if (!BLOCK_PANEL_MATERIALS.contains(variant.material())) {
                registrar.blockItem(
                        REGISTRY_NAMESPACE, variant.id(), () -> new PanelItem(variant, new Item.Properties()));
            }
        }
    }

    private static MapColor mapColor(String name) {
        return switch (name) {
            case "WOOD" -> MapColor.WOOD;
            case "STONE" -> MapColor.STONE;
            case "WOOL" -> MapColor.WOOL;
            case "COLOR_BLACK" -> MapColor.COLOR_BLACK;
            default -> MapColor.COLOR_GRAY;
        };
    }
}
