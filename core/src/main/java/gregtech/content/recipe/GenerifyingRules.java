package gregtech.content.recipe;

import gregtech.api.material.GTValues;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;

/** Form applicability and cost for the generifier recipe family. */
public final class GenerifyingRules {
    private GenerifyingRules() {}

    public static boolean simplifiable(MaterialPrefix prefix) {
        return prefix != null && prefix.isSimplifiable();
    }

    public static boolean simplifiable(BlockMaterialPrefix prefix) {
        return prefix != null && prefix.isSimplifiable();
    }

    public static boolean simplifiable(String prefixName) {
        if (prefixName == null) return false;
        MaterialPrefix item = PrefixRegistry.byName(prefixName);
        if (item != null) return item.isSimplifiable();
        BlockMaterialPrefix block = BlockPrefixRegistry.byName(prefixName);
        return block != null && block.isSimplifiable();
    }

    public static long duration(long formWeight) {
        return Math.max(1, (formWeight + GTValues.U - 1) / GTValues.U);
    }
}
