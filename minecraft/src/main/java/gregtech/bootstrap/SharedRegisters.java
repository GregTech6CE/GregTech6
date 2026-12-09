package gregtech.bootstrap;

import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTCreativeTabs;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTMenuTypes;
import gregtech.content.registry.GTProjectiles;
import gregtech.content.registry.GTSounds;
import gregtech.content.worldgen.GTFeatures;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.IEventBus;
*///?} else {
import net.minecraftforge.eventbus.api.IEventBus;
//?}

/** Shared deferred registers, attached once by both loaders in this order. */
public final class SharedRegisters {
    private SharedRegisters() {}

    public static void submit(IEventBus bus) {
        GTFluids.FLUID_TYPES.register(bus);
        GTFluids.FLUIDS.register(bus);
        GTFluids.registerAddonFluids(bus);
        GTItems.ITEMS.register(bus);
        GTItems.registerAddonItems(bus);
        GTBlocks.BLOCKS.register(bus);
        GTBlocks.BLOCK_ITEMS.register(bus);
        GTBlocks.registerAddonBlocks(bus);
        GTBlockEntities.register(bus);
        GTMenuTypes.submit(bus);
        GTCreativeTabs.TABS.register(bus);
        GTSounds.REGISTRY.register(bus);
        GTProjectiles.register(bus);
        GTFeatures.register(bus);
        //? if >=1.21.1 {
        /*gregtech.content.registry.GTRadiationProtection.MATERIALS.register(bus);
        gregtech.content.registry.GTToolBlocks.submit(bus);
        gregtech.content.registry.GTEnergyNodes.submit(bus);
        gregtech.content.registry.GTItemPipes.submit(bus);
        *///?}
    }
}
