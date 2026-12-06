package gregtech.content.material;

import gregtech.content.block.OreBlock;
import gregtech.content.block.inventory.LootChestBlock;
import gregtech.content.block.inventory.MetalChestBlock;
import gregtech.content.block.machine.MoldBlock;
import gregtech.content.block.tool.DustFunnelBlock;
import gregtech.content.recipe.ClayMoldCatalog;
import gregtech.engine.material.ItemMaterialRuntimeFacts;
import gregtech.engine.stack.StackData;
import java.util.Set;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Interprets GT6 block-specific stack payloads without teaching the material engine those blocks. */
final class ItemMaterialContentFacts implements ItemMaterialRuntimeFacts.StoredContentsPolicy {
    static final ItemMaterialContentFacts INSTANCE = new ItemMaterialContentFacts();

    private ItemMaterialContentFacts() {}

    @Override
    public boolean hasStoredContents(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof LootChestBlock) {
            var loot = gregtech.engine.stack.BlockEntityData.read(stack);
            if (loot == null || !loot.getBoolean("GTLootGenerated")) return true;
        }
        var blockData = gregtech.engine.stack.BlockEntityData.read(stack);
        if (blockData != null && hasStoredBlockEntityData(stack, blockData)) return true;
        var tag = StackData.read(stack);
        if (tag != null
                && (tag.contains("Items")
                        || tag.contains("EntityTag")
                        || tag.contains("ChargedProjectiles"))) return true;
//? if >=1.21.1 {
        /*return stack.has(net.minecraft.core.component.DataComponents.ENTITY_DATA)
                || stack.has(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA)
                || stack.has(net.minecraft.core.component.DataComponents.CONTAINER_LOOT)
                || stack.has(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES)
                || (stack.get(net.minecraft.core.component.DataComponents.CONTAINER) != null
                    && !stack.get(net.minecraft.core.component.DataComponents.CONTAINER).equals(
                            net.minecraft.world.item.component.ItemContainerContents.EMPTY));
*///?} else {
        return false;
//?}
    }

    @Override
    public ItemMaterialRuntimeFacts.Durability compositionDurability(ItemStack stack) {
        var tape = RecipeCompositionItems.tape(stack);
        if (tape == null) return null;
        long remaining = Math.max(0, Math.min(tape.uses(), tape.remaining(stack)));
        return new ItemMaterialRuntimeFacts.Durability(Math.toIntExact(remaining), Math.toIntExact(tape.uses()));
    }

    private static boolean hasStoredBlockEntityData(ItemStack stack, net.minecraft.nbt.CompoundTag tag) {
        if (tag.isEmpty()) return false;
        if (stack.getItem() instanceof BlockItem item
                && item.getBlock() instanceof OreBlock
                && isLegacyOreHostTag(tag)) return false;
        if (stack.getItem() instanceof BlockItem item
                && item.getBlock() instanceof MoldBlock
                && Set.of("id", ClayMoldCatalog.SHAPE_KEY).containsAll(tag.getAllKeys())
                && "gt6ce:mold".equals(tag.getString("id"))) return false;
        if (stack.getItem() instanceof BlockItem item
                && item.getBlock() instanceof DustFunnelBlock
                && Set.of("id", DustFunnelBlock.MODE_TAG).containsAll(tag.getAllKeys())
                && (!tag.contains("id") || "gt6ce:dust_funnel".equals(tag.getString("id")))) return false;
        // Old empty chest drops carry loot bookkeeping even though their inventory drops separately.
        if (!(stack.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof MetalChestBlock))
            return true;
        if (!Set.of("id", "GTLootGenerated", "GTDungeonLootSeed").containsAll(tag.getAllKeys())) return true;
        return item.getBlock() instanceof LootChestBlock && !tag.getBoolean("GTLootGenerated");
    }

    /** Legacy 1.20.1 ore stacks may still carry {@code BlockEntityTag: {stone:...}} without stored contents. */
    static boolean isLegacyOreHostTag(net.minecraft.nbt.CompoundTag tag) {
        return Set.of("id", "stone").containsAll(tag.getAllKeys())
                && (!tag.contains("id") || "gt6ce:ore".equals(tag.getString("id")));
    }
}
