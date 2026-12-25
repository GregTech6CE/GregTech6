/* GregTech-6 Team (2024) visual book/map recipes, LGPL-3.0-or-later. */
package gregtech.content.recipe;

import gregtech.content.data.*;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.Recipe;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class VisualDocumentRecipes {

    private VisualDocumentRecipes() {}

    public static Recipe scan(
            Level level, BlockEntity machine, ItemStack special, List<ItemStack> items, List<FluidAmount> fluids) {
        if (level.isClientSide) return null;
        ItemStack usb = null, object = null;
        for (var stack : items)
            if (!stack.isEmpty()) {
                if (usb == null && UsbDataMedia.stickTier(stack) >= 1) usb = stack;
                else if (object == null) object = stack;
            }
        if (usb == null || object == null) return null;
        CompoundTag data = VisualDocumentData.mapData(VisualDocumentData.mapId(object));
        if (data == null) return null;
        var written = usb.copyWithCount(1);
        UsbDataMedia.writeStick(written, 1, data);
        return exact(new Recipe(
                new ItemStack[] {object.copyWithCount(1), usb.copyWithCount(1)},
                new ItemStack[] {written, object.copyWithCount(1)},
                null,
                null,
                null,
                VisualDocumentRules.MAP_TICKS,
                VisualDocumentRules.POWER,
                0));
    }

    public static Recipe print(
            Level level, BlockEntity machine, ItemStack special, List<ItemStack> items, List<FluidAmount> fluids) {
        if (level.isClientSide) return null;
        ItemStack medium = null, map = null;
        for (var stack : items)
            if (!stack.isEmpty()) {
                if (medium == null && (UsbDataMedia.stickTier(stack) >= 1 || UsbDataMedia.cableTier(stack) >= 1))
                    medium = stack;
                else if (map == null && stack.is(Items.MAP)) map = stack;
            }
        if (medium == null || map == null) return null;
        var data = UsbDataMedia.cableTier(medium) >= 1
                ? UsbDataCable.readAdjacent(machine, medium, 1)
                : UsbDataMedia.readStick(medium, 1);
        if (data == null) return null;
        var output = VisualDocumentData.filledMap(VisualDocumentData.mapId(data));
        if (output.isEmpty()) return null;
        var dyes = new ArrayList<FluidAmount>();
        for (String color : List.of("Black", "Cyan", "Magenta", "Yellow")) {
            var dye = GTFluids.amount("Dye_Chemical_" + color, VisualDocumentRules.MAP_DYE_MB);
            if (dye == null || dye.isEmpty()) return null;
            dyes.add(dye);
        }
        return exact(new Recipe(
                        new ItemStack[] {map.copyWithCount(1), medium.copyWithCount(1)},
                        new ItemStack[] {output},
                        null,
                        dyes.toArray(FluidAmount[]::new),
                        null,
                        VisualDocumentRules.MAP_TICKS,
                        VisualDocumentRules.POWER,
                        0)
                .withCatalystInputs(1));
    }

    private static Recipe exact(Recipe recipe) {
        recipe.exactItemInputs = true;
        recipe.explicitCatalystsOnly = true;
        recipe.canBeBuffered = false;
        return recipe;
    }
}
