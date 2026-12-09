package gregtech.platform.neoforge.smeltery;

import gregtech.content.registry.GTBlockEntities;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** Finite casting automation; large crucibles retain their own port rules. */
public final class SmelteryItemCapabilities {
    private SmelteryItemCapabilities() {}

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                GTBlockEntities.SMELTING_CRUCIBLE.get(),
                (crucible, side) -> crucible.itemInputHandler(side));
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK, GTBlockEntities.MOLD.get(), (mold, side) -> mold.automation(side));
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK, GTBlockEntities.MOLD.get(), (mold, side) -> mold.automation(side));
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                GTBlockEntities.MOLD_BASIN.get(),
                (mold, side) -> mold.automation(side));
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                GTBlockEntities.MOLD_BASIN.get(),
                (mold, side) -> mold.automation(side));
    }
}
