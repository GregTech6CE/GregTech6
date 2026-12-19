package gregtech.client;

import gregtech.client.gui.BasicMachineScreen;
import gregtech.client.gui.BehaviorMachineCustomScreen;
import gregtech.client.gui.BehaviorMachineHostScreen;
import gregtech.client.gui.BehaviorMachineScreen;
import gregtech.client.gui.PartScreen;
import gregtech.content.block.machine.CrucibleCrossingBlock;
import gregtech.content.block.machine.CrucibleFaucetBlock;
import gregtech.content.block.machine.EngineBlock;
import gregtech.content.block.machine.MoldBasinBlock;
import gregtech.content.block.machine.MoldBlock;
import gregtech.content.block.machine.SmeltingCrucibleBlock;
import gregtech.content.blockentity.machine.KineticSteamEngineBlockEntity;
import gregtech.content.blockentity.machine.PistonEngineBlockEntity;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import gregtech.content.registry.BehaviorMachineRegistration;
import gregtech.content.registry.GTBasicMachines;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTBoilers;
import gregtech.content.registry.GTBurningBoxes;
import gregtech.content.registry.GTEngines;
import gregtech.content.registry.GTHeatExchangers;
import gregtech.content.registry.GTMenuTypes;
import gregtech.content.registry.GTMultiblocks;
import gregtech.content.registry.GTPumps;
import gregtech.content.registry.GTSmeltery;
import gregtech.engine.inventory.menu.BehaviorMachineMenu;
import gregtech.engine.machine.CrucibleSpec;
import gregtech.engine.machine.EngineType;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Shared client registration for machines, engines, boilers, multiblocks, and smeltery blocks. */
public final class MachineClientRegistration {
    private MachineClientRegistration() {}

    public static void registerBlockColors(ClientRegistrar.BlockColors colors) {
        for (var holder : GTBasicMachines.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.basicSpec().material().getColor(), block);
        }
        for (var list : List.of(GTBurningBoxes.solidBoxes(), GTBurningBoxes.fuelBoxes())) {
            for (var holder : list) {
                if (!holder.isPresent()) continue;
                var block = holder.get();
                colors.registerRgb(block.spec().tintRgb(), block);
            }
        }
        for (var holder : GTEngines.all()) {
            if (!holder.isPresent()) continue;
            EngineBlock block = holder.get();
            int tint = block.tintRgb();
            int defaultCore = engineCoreColor(block.engineType(), tint);
            colors.register(
                    (state, level, pos, layer) -> {
                        if (layer == 0) return tint;
                        if (layer != 1) return 0xFFFFFF;
                        if (level != null && pos != null) {
                            BlockEntity be = level.getBlockEntity(pos);
                            if (be instanceof PistonEngineBlockEntity piston) return piston.coreColor();
                            if (be instanceof KineticSteamEngineBlockEntity steam) {
                                return steamPressureColor(steam.pressureState());
                            }
                        }
                        return defaultCore;
                    },
                    block);
        }
        for (var holder : GTPumps.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTBoilers.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTSmeltery.crucibles()) {
            if (!holder.isPresent()) continue;
            SmeltingCrucibleBlock block = holder.get();
            int tint = block.spec().tintRgb();
            colors.register(
                    (state, level, pos, layer) -> {
                        if (layer != 0) return 0xFFFFFF;
                        if (level != null
                                && pos != null
                                && level.getBlockEntity(pos) instanceof SmeltingCrucibleBlockEntity crucible
                                && crucible.isMeltDownWarning()) {
                            return CrucibleBlockBakedModel.meltdownRgb(tint);
                        }
                        return tint;
                    },
                    block);
        }
        for (var list :
                List.of(GTSmeltery.molds(), GTSmeltery.basins(), GTSmeltery.faucets(), GTSmeltery.crossings())) {
            for (var holder : list) {
                if (!holder.isPresent()) continue;
                Block block = holder.get();
                colors.registerRgb(smelterySpec(block).tintRgb(), block);
            }
        }
        for (var holder : GTMultiblocks.texturedBlocks()) {
            if (holder == null || !holder.isPresent()) continue;
            Block block = holder.get();
            colors.registerRgb(GTMultiblocks.tintOf(block), block);
        }
        for (var holder : GTHeatExchangers.all()) {
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
    }

    public static void registerItemColors(ClientRegistrar.ItemColors colors) {
        for (var holder : GTBasicMachines.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.basicSpec().material().getColor(), block);
        }
        for (var list : List.of(GTBurningBoxes.solidBoxes(), GTBurningBoxes.fuelBoxes())) {
            for (var holder : list) {
                if (!holder.isPresent()) continue;
                var block = holder.get();
                colors.registerRgb(block.spec().tintRgb(), block);
            }
        }
        for (var holder : GTEngines.all()) {
            if (!holder.isPresent()) continue;
            EngineBlock block = holder.get();
            int tint = block.tintRgb();
            int core = engineCoreColor(block.engineType(), tint);
            colors.registerRgb((stack, layer) -> layer == 0 ? tint : layer == 1 ? core : 0xFFFFFF, block);
        }
        for (var holder : GTPumps.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTBoilers.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTSmeltery.crucibles()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        for (var list :
                List.of(GTSmeltery.molds(), GTSmeltery.basins(), GTSmeltery.faucets(), GTSmeltery.crossings())) {
            for (var holder : list) {
                if (!holder.isPresent()) continue;
                Block block = holder.get();
                colors.registerRgb(smelterySpec(block).tintRgb(), block);
            }
        }
        for (var holder : GTMultiblocks.texturedBlocks()) {
            if (holder == null || !holder.isPresent()) continue;
            Block block = holder.get();
            colors.registerRgb(GTMultiblocks.tintOf(block), block);
        }
        for (var holder : GTHeatExchangers.all()) {
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
    }

    @SuppressWarnings("unchecked")
    public static void registerRenderers(ClientRegistrar.Renderers renderers) {
        for (var type : GTBasicMachines.types()) {
            renderers.blockEntity(type.get(), MachineCoverRenderer::new);
        }
        renderers.blockEntity(GTBlockEntities.COKE_OVEN.get(), MachineCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.STEAM_BOILER.get(), BoilerBarometerRenderer::new);
        renderers.blockEntity(GTBlockEntities.ORIGINAL_LARGE_BOILER.get(), OriginalLargeBoilerBarometerRenderer::new);
        renderers.blockEntity(GTBlockEntities.LARGE_TURBINE.get(), LargeTurbineRotorRenderer::new);
        renderers.blockEntity(GTBlockEntities.LARGE_GAS_TURBINE.get(), LargeTurbineRotorRenderer::new);

        LayoutPartClients.collect();
        renderers.blockEntity(GTBlockEntities.ADDON_FUNCTIONAL_PART.get(), FunctionalPartRenderer::new);
        renderers.blockEntity(GTBlockEntities.ADDON_ENERGY_PART.get(), FunctionalPartRenderer::new);

        BehaviorMachineClients.collect();
        var behaviorTypes = new LinkedHashSet<BlockEntityType<?>>();
        for (var holder : BehaviorMachineRegistration.all()) {
            var type = holder.get().blockEntityType();
            if (type != null) behaviorTypes.add(type);
        }
        for (var type : behaviorTypes) {
            renderers.blockEntity((BlockEntityType<BlockEntity>) (Object) type, BehaviorMachineRenderer::new);
        }

        MaterialFluidVisuals.linkAllMoltenMaterials();
        renderers.blockEntity(GTBlockEntities.SMELTING_CRUCIBLE.get(), SmeltingCrucibleRenderer::new);
        renderers.blockEntity(GTBlockEntities.LARGE_CRUCIBLE.get(), LargeCrucibleRenderer::new);
        renderers.blockEntity(GTBlockEntities.MOLD.get(), SmelteryHullRenderer::new);
        renderers.blockEntity(GTBlockEntities.MOLD_BASIN.get(), SmelteryHullRenderer::new);

        for (var holder : GTEngines.all()) {
            if (!holder.isPresent() || holder.get().engineType() != EngineType.STEAM) continue;
            renderers.blockEntity(
                    (BlockEntityType<KineticSteamEngineBlockEntity>)
                            (Object) holder.get().getBeType(),
                    SteamEngineRenderer::new);
        }
    }

    public static void registerScreens(ClientRegistrar.Screens screens) {
        screens.register(GTMenuTypes.BASIC_MACHINE.get(), BasicMachineScreen::new);
        screens.register(GTMenuTypes.BEHAVIOR_MACHINE.get(), (MenuScreens.ScreenConstructor<
                        BehaviorMachineMenu, BehaviorMachineHostScreen>)
                (menu, inventory, title) -> {
                    var machine = menu.machine();
                    Screen custom = BehaviorMachineClients.screen(
                            menu, machine.addonId(), machine.machineType(), inventory, title);
                    return custom != null
                            ? new BehaviorMachineCustomScreen(menu, inventory, title, custom)
                            : new BehaviorMachineScreen(menu, inventory, title);
                });
        screens.register(GTMenuTypes.PART.get(), PartScreen::new);
    }

    private static int engineCoreColor(EngineType type, int tint) {
        return switch (type) {
            case STEAM -> 0x0000FF;
            case ELECTRIC, FLUX -> 0x00FF00;
            case ROTATION -> tint;
            case DIESEL -> 0xFF6600;
        };
    }

    private static int steamPressureColor(int state) {
        int n = Math.max(0, Math.min(31, state));
        return n < 16 ? ((n * 17) << 8) | (255 - n * 17) : ((n - 16) * 17 << 16) | ((255 - (n - 16) * 17) << 8);
    }

    private static CrucibleSpec smelterySpec(Block block) {
        if (block instanceof MoldBlock mold) return mold.spec();
        if (block instanceof MoldBasinBlock basin) return basin.spec();
        if (block instanceof CrucibleFaucetBlock faucet) return faucet.spec();
        return ((CrucibleCrossingBlock) block).spec();
    }
}
