/* Gregorius Techneticies / GregTech-6 Team source rules, LGPL-3.0-or-later. */
package gregtech.event;

import net.minecraft.world.item.ItemStack;

public final class OriginalItemFuelEvents {
    private OriginalItemFuelEvents() {}

    public static Integer burnTime(ItemStack stack, int currentBurnTime) {
        Integer time = gregtech.engine.machine.FurnaceFuelValue.originalBurnTime(stack);
        return time != null ? Math.max(time, currentBurnTime) : null;
    }
}
