package gregtech.platform.neoforge.fluid;

import gregtech.bridge.fluid.FluidAdapters;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** NeoForge item fluid capabilities for display items, buckets, bottles, and portable containers. */
public final class FluidCapabilities {
    private FluidCapabilities() {}

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerItem(
                Capabilities.FluidHandler.ITEM,
                (stack, context) -> FluidAdapters.toNativeItem(new gregtech.engine.fluid.PortableTankHandler(stack)),
                net.minecraft.core.registries.BuiltInRegistries.ITEM.stream()
                        .filter(gregtech.engine.fluid.PortableTankHandler::accepts)
                        .toArray(net.minecraft.world.item.Item[]::new));
        event.registerItem(
                Capabilities.FluidHandler.ITEM,
                (stack, context) -> FluidAdapters.toNativeItem(new gregtech.engine.fluid.PotionBottleHandler(stack)),
                net.minecraft.core.registries.BuiltInRegistries.ITEM.stream()
                        .filter(gregtech.engine.fluid.PotionBottleHandler::acceptsItem)
                        .toArray(net.minecraft.world.item.Item[]::new));
        event.registerItem(
                Capabilities.FluidHandler.ITEM,
                (stack, context) -> FluidAdapters.toNativeItem(
                        ((gregtech.content.item.WoodenBucketItem) stack.getItem()).createFluidHandler(stack)),
                gregtech.content.registry.GTMultiItems.all().stream()
                        .map(holder -> holder.get())
                        .filter(item -> item instanceof gregtech.content.item.WoodenBucketItem)
                        .toArray(net.minecraft.world.item.Item[]::new));
        event.registerItem(
                Capabilities.FluidHandler.ITEM,
                (stack, context) -> FluidAdapters.toNativeItem(
                        ((gregtech.content.item.FluidDisplayItem) stack.getItem()).createFluidHandler(stack)),
                gregtech.content.registry.GTFluidItems.allEntries().stream()
                        .map(holder -> holder.get())
                        .toArray(net.minecraft.world.item.Item[]::new));
        event.registerItem(
                Capabilities.FluidHandler.ITEM,
                (stack, context) -> FluidAdapters.toNativeItem(
                        ((gregtech.content.item.PortableFluidContainerItem) stack.getItem()).createFluidHandler(stack)),
                gregtech.content.registry.GTToolBlocks.PORTABLE.stream()
                        .map(block -> block.get().asItem())
                        .toArray(net.minecraft.world.item.Item[]::new));
    }
}
