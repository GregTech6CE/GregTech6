package gregtech.content.item;

import gregtech.bridge.platform.Mc;

/**
 * Original MultiItemFood 31001: edible even when full, zero nutrition, -50 radiation.
 * FoodStatEvents applies the table's dose once after consumption, including the last pill.
 */
public final class RadawayItem extends TechItem {

    public RadawayItem() {
        super("Radaway", new Properties().food(Mc.foodProperties(0, 0, true)));
    }
}
