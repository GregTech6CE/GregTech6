package gregtech.content.transport.pipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialTextureSet;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.material.generated.CompoundMaterials;
import gregtech.engine.tool.GTToolType;

/** Material-dependent harvest requirements of item and fluid pipes. */
public abstract class MaterialPipeBlock extends CoveredBlock {
    private final GTMaterial material;

    protected MaterialPipeBlock(GTMaterial material, Properties properties) {
        super(
                harvestTool(material) == GTToolType.WRENCH ? properties.requiresCorrectToolForDrops() : properties,
                false);
        this.material = material;
    }

    public GTToolType harvestTool() {
        return harvestTool(material);
    }

    private static GTToolType harvestTool(GTMaterial material) {
        MaterialTextureSet texture = material.getTextureSet();
        // GT6 registers plastic with the same axe requirement as its wood and ironwood pipes.
        if (texture == MaterialTextureSet.WOOD
                || material.has(MaterialProperty.WOOD)
                || material.resolve() == CompoundMaterials.Plastic.resolve()) return GTToolType.AXE;
        if (texture == MaterialTextureSet.RUBBER) return GTToolType.SCISSORS;
        return GTToolType.WRENCH;
    }

    public int harvestLevel() {
        return Math.max(0, material.getToolQuality());
    }
}
