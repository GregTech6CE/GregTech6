package gregtech.client;

import gregtech.bridge.platform.Mc;
import gregtech.client.gui.AdvancedCraftingScreen;
import gregtech.client.gui.CreativeEnergyScreen;
import gregtech.client.gui.CreativeFluidTankScreen;
import gregtech.client.gui.DataSwitchScreen;
import gregtech.client.gui.FilterScreen;
import gregtech.client.gui.HopperScreen;
import gregtech.compat.common.AtlasRecipeCard;
import gregtech.content.block.inventory.MassStorageBlock;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTBookShelves;
import gregtech.content.registry.GTCraftingTables;
import gregtech.content.registry.GTItemBarrels;
import gregtech.content.registry.GTMassStorages;
import gregtech.content.registry.GTMenuTypes;
import gregtech.content.registry.GTMetalChests;
import gregtech.content.registry.GTSafes;
import gregtech.content.registry.GTStorageContainers;
import java.util.stream.Stream;
import net.minecraft.world.level.ItemLike;

/** Shared client registration for storage blocks, chests, shelves, safes, and inventory UIs. */
public final class StorageClientRegistration {
    private StorageClientRegistration() {}

    public static void registerBlockColors(ClientRegistrar.BlockColors colors) {
        for (var holder : GTMassStorages.all()) {
            if (!holder.isPresent()) continue;
            MassStorageBlock block = (MassStorageBlock) holder.get();
            if (block.material() != null) {
                colors.registerRgb(block.material().getColor(), block);
            }
        }
        Stream.concat(GTMetalChests.METAL.stream(), GTMetalChests.WOOD.stream()).forEach(holder -> {
            if (!holder.isPresent()) return;
            var block = holder.get();
            colors.registerRgb(block.material().getColor(), block);
        });
        Stream.concat(GTCraftingTables.ADVANCED.stream(), GTCraftingTables.CHARGING.stream())
                .forEach(holder -> {
                    var block = holder.get();
                    colors.registerRgb(block.material().getColor(), block);
                });
        for (var holder : GTBookShelves.all()) {
            var shelf = holder.get();
            if (shelf.variant().metal()) {
                colors.registerRgb(shelf.variant().material().getColor(), shelf);
            }
        }
        for (var holder : GTSafes.all()) {
            var block = holder.get();
            colors.registerRgb(block.material().getColor(), block);
        }
        for (var holder : GTStorageContainers.BOTTLE_CRATES) {
            var block = holder.get();
            colors.registerRgb(block.tintRgb(), block);
        }
        for (var holder : GTStorageContainers.DRAWERS) {
            var block = holder.get();
            colors.registerRgb(block.material().getColor(), block);
        }
        for (var holder : GTStorageContainers.LOCKERS) {
            var block = holder.get();
            colors.registerRgb(block.material().getColor(), block);
        }
        for (var holder : GTItemBarrels.ALL) {
            var block = holder.get();
            colors.registerRgb(block.material().getColor(), block);
        }
        int steel = Materials.Steel.getColor();
        for (String id : new String[] {"ender_garbage_dump", "ender_garbage_bin"}) {
            colors.registerRgb(steel, Mc.block(Mc.gregtechId(id)));
        }
    }

    public static void registerItemColors(ClientRegistrar.ItemColors colors) {
        for (var holder : GTMassStorages.all()) {
            if (!holder.isPresent()) continue;
            MassStorageBlock block = (MassStorageBlock) holder.get();
            if (block.material() != null) {
                colors.registerRgb(block.material().getColor(), block);
            }
        }
        // GT6 loot chests use their own pre-coloured texture rather than material tint.
        Stream.concat(GTMetalChests.METAL.stream(), GTMetalChests.WOOD.stream()).forEach(holder -> {
            if (!holder.isPresent()) return;
            var block = holder.get();
            colors.registerRgb(block.material().getColor(), block);
        });
        Stream.concat(GTCraftingTables.ADVANCED.stream(), GTCraftingTables.CHARGING.stream())
                .forEach(holder -> {
                    var block = holder.get();
                    colors.registerRgb(block.material().getColor(), block);
                });
        for (var holder : GTBookShelves.all()) {
            var shelf = holder.get();
            if (shelf.variant().metal()) {
                colors.registerRgb(shelf.variant().material().getColor(), shelf);
            }
        }
        for (var holder : GTSafes.all()) {
            var block = holder.get();
            colors.registerRgb(block.material().getColor(), block);
        }
        for (var holder : GTStorageContainers.BOTTLE_CRATES) {
            var block = holder.get();
            colors.registerRgb(block.tintRgb(), block);
        }
        for (var holder : GTStorageContainers.DRAWERS) {
            var block = holder.get();
            colors.registerRgb(block.material().getColor(), block);
        }
        for (var holder : GTStorageContainers.LOCKERS) {
            var block = holder.get();
            colors.registerRgb(block.material().getColor(), block);
        }
        for (var holder : GTItemBarrels.ALL) {
            var block = holder.get();
            colors.registerRgb(block.material().getColor(), block);
        }
        int steel = Materials.Steel.getColor();
        for (String id : new String[] {"ender_garbage_dump", "ender_garbage_bin"}) {
            colors.registerRgb(steel, Mc.item(Mc.gregtechId(id)));
        }
    }

    public static void registerRenderers(ClientRegistrar.Renderers renderers) {
        renderers.blockEntity(GTBlockEntities.MASS_STORAGE.get(), MassStorageRenderer::new);
        renderers.blockEntity(GTBlockEntities.LOGISTICS_MASS_STORAGE.get(), MassStorageRenderer::new);
        renderers.blockEntity(GTBlockEntities.METAL_CHEST.get(), MetalChestRenderer::new);
        renderers.blockEntity(GTBlockEntities.BOOKSHELF.get(), BookShelfRenderer::new);
        renderers.blockEntity(GTBlockEntities.BOTTLE_CRATE.get(), BottleCrateRenderer::new);
        renderers.blockEntity(GTBlockEntities.USB_SWITCH.get(), DataSwitchCoverRenderer::new);
    }

    public static void registerScreens(ClientRegistrar.Screens screens) {
        for (var type : GTMenuTypes.allHopperTypes()) {
            screens.register(type.get(), HopperScreen::new);
        }
        screens.register(GTMenuTypes.METAL_CHEST.get(), HopperScreen::new);
        screens.register(GTMenuTypes.STORAGE_15.get(), HopperScreen::new);
        screens.register(GTMenuTypes.STORAGE_36.get(), HopperScreen::new);
        screens.register(GTMenuTypes.GARBAGE_DUMP.get(), HopperScreen::new);
        screens.register(GTMenuTypes.ADVANCED_CRAFTING.get(), AdvancedCraftingScreen::new);
        screens.register(GTMenuTypes.FILTER.get(), FilterScreen::new);
        screens.register(GTMenuTypes.CREATIVE_FLUID_TANK.get(), CreativeFluidTankScreen::new);
        screens.register(GTMenuTypes.CREATIVE_ENERGY.get(), CreativeEnergyScreen::new);
        screens.register(GTMenuTypes.USB_SWITCH.get(), DataSwitchScreen::new);
        screens.register(GTMenuTypes.HDD_SWITCH.get(), DataSwitchScreen::new);
    }

    public static void registerExtensions(ClientRegistrar.Extensions extensions) {
        ItemLike[] chests = GTMetalChests.all().stream()
                .map(holder -> holder.get().asItem())
                .toArray(ItemLike[]::new);
        if (chests.length > 0) {
            extensions.itemRenderer(MetalChestItemRenderer::instance, chests);
        }
        ItemLike[] crates = GTStorageContainers.BOTTLE_CRATES.stream()
                .map(holder -> holder.get().asItem())
                .toArray(ItemLike[]::new);
        if (crates.length > 0) {
            extensions.itemRenderer(BottleCrateItemRenderer::instance, crates);
        }
    }

    public static void registerTooltipFactories(ClientRegistrar.TooltipFactories factories) {
        factories.register(AtlasRecipeCard.class, card -> card);
    }
}
