/* GregTech-6 Team visual scan/print and canvas bath recipes, LGPL-3.0-or-later. */
package gregtech.content.recipe;

import gregtech.content.cover.*;
import gregtech.content.data.*;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.registry.*;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import java.util.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class CanvasRecipes {

    private CanvasRecipes() {}

    private static boolean registered;

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        var usb = new ItemStack(GTTechnological.get("usb1_stick"));
        var scannedUsb = usb.copy();
        gregtech.bridge.platform.Mc.setCustomName(
                scannedUsb, net.minecraft.network.chat.Component.translatable("gt6ce.recipe.label.scanned_block"));
        var white = new ItemStack(GTTechnological.get("canvas_white"));
        for (var variant : CanvasRules.VARIANTS) {
            var canvas = new ItemStack(GTTechnological.get(variant.path()));
            String color = variant.dye().replace("_", "");
            String suffix = Character.toUpperCase(color.charAt(0)) + color.substring(1);
            // Fluid field suffixes retain the original spelling LightGray / LightBlue.
            if (variant.dye().equals("light_gray")) suffix = "LightGray";
            if (variant.dye().equals("light_blue")) suffix = "LightBlue";
            for (String category : List.of("Water", "Flower", "Chemical"))
                bath(
                        variant.originalId() == 7045 ? new ItemStack(Items.PAPER) : white,
                        canvas,
                        "Dye_" + category + "_" + suffix,
                        144);
            if (variant.dye().equals("black")) bath(white, canvas, "InkSquid", 144);
            if (variant.dye().equals("blue")) {
                bath(white, canvas, "Juice_Blueberry", 250);
            }
            MachineRecipeMaps.ScannerVisuals.register(
                    RecipeBuilder.of(16, 64)
                            .itemInputs(canvas, usb.copy())
                            .itemOutputs(scannedUsb.copy(), canvas.copy()),
                    RecipeMap.Registration.DISPLAY);
            var row = MachineRecipeMaps.Printer.register(
                    RecipeBuilder.of(16, 64)
                            .itemInputs(canvas, scannedUsb.copy())
                            .fluidInputs(dyes())
                            .itemOutputs(canvas.copy()),
                    RecipeMap.Registration.DISPLAY);
            if (row != null) row.withCatalystInputs(1);
        }
    }

    private static void bath(ItemStack input, ItemStack output, String field, int amount) {
        var dye = GTFluids.amount(field, amount);
        if (dye.isEmpty()) return;
        MachineRecipeMaps.Bath.register(RecipeBuilder.of(0, 16)
                .itemInputs(input.copy())
                .fluidInputs(dye)
                .itemOutputs(output.copy()));
    }

    private static FluidAmount[] dyes() {
        var dyes = new ArrayList<FluidAmount>();
        for (String color : CanvasRules.printingDyes()) {
            var dye = GTFluids.amount("Dye_Chemical_" + color, CanvasRules.PRINT_DYE_AMOUNT);
            if (dye.isEmpty()) return null;
            dyes.add(dye);
        }
        return dyes.toArray(FluidAmount[]::new);
    }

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
        var image = CanvasData.scanned(object);
        if (image == null || CanvasData.state(image) == null) return null;
        var written = usb.copyWithCount(1);
        UsbDataMedia.writeStick(written, 1, CanvasData.write(image));
        return exact(new Recipe(
                new ItemStack[] {object.copyWithCount(1), usb.copyWithCount(1)},
                new ItemStack[] {written, object.copyWithCount(1)},
                null,
                null,
                null,
                CanvasData.isCanvas(object) ? CanvasRules.CANVAS_SCAN_TICKS : CanvasRules.BLOCK_SCAN_TICKS,
                CanvasRules.POWER,
                0));
    }

    public static Recipe print(
            Level level, BlockEntity machine, ItemStack special, List<ItemStack> items, List<FluidAmount> fluids) {
        if (level.isClientSide) return null;
        ItemStack medium = null, canvas = null;
        for (var stack : items)
            if (!stack.isEmpty()) {
                if (medium == null && (UsbDataMedia.stickTier(stack) >= 1 || UsbDataMedia.cableTier(stack) >= 1))
                    medium = stack;
                else if (canvas == null && CanvasData.isCanvas(stack)) canvas = stack;
            }
        if (medium == null || canvas == null || CanvasData.hasImage(canvas)) return null;
        var data = UsbDataMedia.cableTier(medium) >= 1
                ? UsbDataCable.readAdjacent(machine, medium, 1)
                : UsbDataMedia.readStick(medium, 1);
        var image = CanvasData.read(data);
        if (CanvasData.state(image) == null) return null;
        var dyes = dyes();
        if (dyes == null) return null;
        var printed = canvas.copyWithCount(1);
        CanvasData.write(printed, image);
        return exact(new Recipe(
                        new ItemStack[] {canvas.copyWithCount(1), medium.copyWithCount(1)},
                        new ItemStack[] {printed},
                        null,
                        dyes,
                        null,
                        CanvasRules.PRINT_TICKS,
                        CanvasRules.POWER,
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
