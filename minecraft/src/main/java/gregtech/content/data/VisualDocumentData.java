/* GregTech-6 Team (2024) / Gregorius Techneticies (2019), LGPL-3.0-or-later. */
package gregtech.content.data;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Portable map USB fields, with NBT/component conversion at the native boundary. */
public final class VisualDocumentData {

    private VisualDocumentData() {}

    /** Old short IDs are readable; modern IDs are stored as int without truncation. */
    public static int mapId(CompoundTag data) {
        return data != null && data.contains(VisualDocumentRules.MAP_ID, Tag.TAG_ANY_NUMERIC)
                ? data.getInt(VisualDocumentRules.MAP_ID)
                : -1;
    }

    public static CompoundTag mapData(int id) {
        if (id < 0) return null;
        var data = new CompoundTag();
        data.putInt(VisualDocumentRules.MAP_ID, id);
        return data;
    }

    public static boolean tooltip(CompoundTag data, List<Component> lines, boolean details) {
        int id = mapId(data);
        if (id >= 0) {
            lines.add(Component.literal("Map ID: " + id).withStyle(ChatFormatting.AQUA));
            return true;
        }
        return false;
    }

    public static int mapId(ItemStack stack) {
        if (!stack.is(Items.FILLED_MAP)) return -1;
//? if >=1.21.1 {
        /*var id = stack.get(net.minecraft.core.component.DataComponents.MAP_ID);
        return id == null ? -1 : id.id();
*///?} else {
        Integer id = net.minecraft.world.item.MapItem.getMapId(stack);
        return id == null ? -1 : id;
//?}
    }

    public static ItemStack filledMap(int id) {
        if (id<0) return ItemStack.EMPTY;
//? if >=1.21.1 {
        /*var map = new ItemStack(Items.FILLED_MAP);
        map.set(net.minecraft.core.component.DataComponents.MAP_ID, new net.minecraft.world.level.saveddata.maps.MapId(id));
        return map;
*///?} else {
        var map = new ItemStack(Items.FILLED_MAP);
        gregtech.engine.stack.StackData.putInt(map, "map", id);
        return map;
//?}
    }
}
