package gregtech.content.worldgen;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.stack.EnchantmentCompat;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/** Fortune / silk from a block loot tool. */
public record OreHarvest(int fortune, boolean silkTouch) {
    /** GT6 crystal and rock ores both give two raw ores, or 2..(2N+3) with Fortune N. */
    public static ItemStack denseDrop(BlockState state, GTMaterial material, LootParams.Builder params) {
        var harvest = from(params);
        if (harvest.silkTouch()) return new ItemStack(state.getBlock());
        int fortune = harvest.fortune();
        int count = fortune <= 0 ? 2 : 2 + params.getLevel().random.nextInt(fortune * 2 + 2);
        return GTItems.getStack(MaterialPrefix.oreRaw, material, count);
    }

    public static OreHarvest from(LootParams.Builder params) {
        ItemStack tool = params.getOptionalParameter(LootContextParams.TOOL);
        return from(params.getLevel(), tool);
    }

    public static OreHarvest from(LevelAccessor level, ItemStack tool) {
        if (tool == null || tool.isEmpty()) {
            return new OreHarvest(0, false);
        }
        int fortune = EnchantmentCompat.fortune(tool, level);
        int silk = EnchantmentCompat.silkTouch(tool, level);
        return new OreHarvest(fortune, silk > 0);
    }
}
