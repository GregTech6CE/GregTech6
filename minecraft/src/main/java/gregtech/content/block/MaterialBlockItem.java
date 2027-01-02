package gregtech.content.block;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.item.TooltipItem;
import gregtech.client.MaterialTooltips;
import gregtech.content.block.stone.GTStoneBlock;
import gregtech.content.block.stone.GTStoneSlabBlock;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialPresentation;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/** Block item for {@link MaterialBlock} and {@link GTStoneBlock}. */
public class MaterialBlockItem extends BlockItem implements TooltipItem {
    @Nullable
    private final GTMaterial material;

    public MaterialBlockItem(Block block, Properties properties) {
        super(block, properties);
        var form = ItemMaterialForms.nativeBlockForm(block);
        material = form != null
                ? form.material()
                : block instanceof GTStoneBlock b
                        ? b.stoneMaterial()
                        : block instanceof GTStoneSlabBlock b ? b.stoneMaterial() : null;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (getBlock() instanceof OreBlock ore) {
            return OreDisplayNames.itemName(ore, stack);
        }
        var form = ItemMaterialForms.nativeBlockForm(this);
        if (form != null) {
            return MaterialPresentation.formName(
                    form.blockPrefix().getName(),
                    material,
                    Component.translatable(getDescriptionId(), MaterialPresentation.name(material)));
        }
        if (getBlock() instanceof GTStoneBlock stone) {
            return Component.translatable(
                    getDescriptionId(),
                    MaterialPresentation.name(stone.stoneMaterial()),
                    stone.variant().displayName());
        }
        if (getBlock() instanceof GTStoneSlabBlock stone) {
            return Component.translatable(
                    getDescriptionId(),
                    MaterialPresentation.name(stone.stoneMaterial()),
                    stone.variant().displayName());
        }
        return super.getName(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        var form = ItemMaterialForms.nativeBlockForm(this);
        if (form != null) {
            MaterialTooltips.appendBlock(stack, form.material(), form.blockPrefix(), tooltip, flag);
        } else if (getBlock() instanceof GTStoneBlock stoneBlock) {
            MaterialTooltips.appendStoneBlock(
                    stack, stoneBlock.stoneMaterial(), stoneBlock.variant(), false, tooltip, flag);
        } else if (getBlock() instanceof GTStoneSlabBlock stoneSlab) {
            MaterialTooltips.appendStoneBlock(
                    stack, stoneSlab.stoneMaterial(), stoneSlab.variant(), true, tooltip, flag);
        }
    }

    public int getTintColor() {
        return material == null ? 0xFFFFFF : 0xFF000000 | (material.getColor() & 0xFFFFFF);
    }

    @Nullable
    public GTMaterial material() {
        return material;
    }

    /** Whether this item renders its own decorative stone tooltip without a native material block form. */
    public boolean rendersStoneTooltip() {
        var block = getBlock();
        return block instanceof GTStoneBlock || block instanceof GTStoneSlabBlock;
    }
}
