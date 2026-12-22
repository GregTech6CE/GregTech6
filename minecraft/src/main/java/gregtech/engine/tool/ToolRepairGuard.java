package gregtech.engine.tool;

import gregtech.content.item.GTToolItem;
import gregtech.engine.material.MaterialFormItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;

/**
 * GT6 meta-tools have no vanilla repair path; the anvil and grindstone combine branches copy the
 * left stack but still treat the tools as ordinary damageable items.
 */
public final class ToolRepairGuard {
    private ToolRepairGuard() {}

    public static boolean blocksAnvil(ItemStack left, ItemStack right, Player player) {
        if (!isGtTool(left) || !(isGtTool(right) || right.is(net.minecraft.world.item.Items.ENCHANTED_BOOK))) {
            return false;
        }
        // Forge 1.20.1 leaves the previous result in the slot when the event is canceled.
        if (player != null && player.containerMenu instanceof AnvilMenu menu) {
            menu.getSlot(2).set(ItemStack.EMPTY);
        }
        return true;
    }

    public static boolean blocksGrindstone(ItemStack top, ItemStack bottom) {
        // Material enchantments cannot be stripped for XP or restored on the next inventory tick.
        return blocksDisenchant(top) || blocksDisenchant(bottom);
    }

    /** True for GT tools and material ammunition whose enchantments come from material stats. */
    public static boolean blocksDisenchant(ItemStack stack) {
        return isGtTool(stack)
                || stack.getItem() instanceof MaterialFormItem form
                        && form.getPrefix().hasEmptyAmmunitionForm();
    }

    public static boolean isGtTool(ItemStack stack) {
        return stack.getItem() instanceof GTToolItem || stack.getItem() instanceof PoweredToolItem;
    }
}
