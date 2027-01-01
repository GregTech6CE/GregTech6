package gregtech.client;

import gregtech.bridge.platform.Mc;
import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.content.block.energy.LaserConverterBlock;
import gregtech.content.block.energy.ZpmDischargerBlock;
import gregtech.content.block.energy.ZpmModuleBlock;
import gregtech.content.block.misc.LongDistEndpointBlock;
import gregtech.content.block.misc.LongDistanceTransformerBlock;
import gregtech.content.blockentity.energy.ChemicalBatteryBlockEntity;
import gregtech.content.energy.SignalWireColors;
import gregtech.content.energy.ZpmEnergy;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.item.FuelRodItem;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTAxles;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTCreativeEnergy;
import gregtech.content.registry.GTEnergyNodes;
import gregtech.content.registry.GTFuelRods;
import gregtech.content.registry.GTGearboxes;
import gregtech.content.registry.GTLasers;
import gregtech.content.registry.GTLegacyEnergyDevices;
import gregtech.content.registry.GTSignalWires;
import gregtech.content.registry.GTWires;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/** Shared client registration for wires, rotational shafts, batteries, lasers, and reactors. */
public final class EnergyClientRegistration {
    private static final int RUBBER_TINT = 0x141414;

    private EnergyClientRegistration() {}

    public static void registerBlockColors(ClientRegistrar.BlockColors colors) {
        for (var holder : GTAxles.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTGearboxes.allGearboxes()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTGearboxes.allTransformers()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTWires.all()) {
            if (!holder.isPresent()) continue;
            ElectricWireBlock block = holder.get();
            int wireTint = block.spec().material().getColor();
            boolean insulated = block.spec().insulated();
            colors.register((state, level, pos, layer) -> wireColor(wireTint, insulated, layer), block);
        }
        for (var holder : GTSignalWires.all()) {
            var block = holder.get();
            colors.register((state, level, pos, layer) -> SignalWireColors.tint(block.material(), layer), block);
        }
        for (var holder : GTEnergyNodes.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTCreativeEnergy.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            var spec = block.spec();
            colors.register((state, level, pos, layer) -> creativeEnergyTint(spec, layer), block);
        }
        for (var holder : GTLasers.all()) {
            if (holder.get() instanceof LaserConverterBlock laser) {
                colors.registerRgb(laser.spec().tint(), laser);
            }
        }
        colors.register(
                (state, level, pos, layer) -> state.getValue(ZpmModuleBlock.CHARGE) > 0 ? 0xFFDD00 : 0x806E00,
                GTLasers.ZPM.get());
        for (var holder : zpmDischargers()) {
            colors.register(
                    (state, level, pos, layer) -> layer == 0
                            ? GTMaterialRegistry.get("Osmiridium").getColor()
                            : state.getValue(ZpmDischargerBlock.ACTIVE) ? 0xFFDD00 : 0x804000,
                    holder);
        }
        for (var holder : GTFuelRods.ALL) {
            FuelRodItem rod = holder.get();
            colors.registerRgb(rod.tintRgb(), rod.getBlock());
        }
        colors.registerRgb(Materials.Lead.getColor(), reactorBlocks());
        for (var holder : GTChemicalBatteries.allRegistered()) {
            var block = holder.get();
            if (!block.spec().barIndicator()) {
                colors.register(
                        (state, level, pos, layer) -> block.spec()
                                .tint(
                                        level != null
                                                        && pos != null
                                                        && level.getBlockEntity(pos)
                                                                instanceof ChemicalBatteryBlockEntity cell
                                                ? cell.stored()
                                                : 0),
                        block);
            }
        }
        colors.registerRgb(0x808080, GTLegacyEnergyDevices.MAGIC_FIELD_ABSORBER.get());
        for (var holder : GTLegacyEnergyDevices.POWER_CELLS) {
            var block = holder.get();
            colors.registerRgb(block.spec().color(), block);
        }
        for (Block block : Mc.blocks()) {
            if (block instanceof LongDistEndpointBlock endpoint) {
                colors.registerRgb(endpoint.material().getColor(), block);
            } else if (block instanceof LongDistanceTransformerBlock transformer) {
                colors.registerRgb(transformer.material().getColor(), block);
            }
        }
    }

    public static void registerItemColors(ClientRegistrar.ItemColors colors) {
        for (var holder : GTAxles.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTGearboxes.allGearboxes()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTGearboxes.allTransformers()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTWires.all()) {
            if (!holder.isPresent()) continue;
            ElectricWireBlock block = holder.get();
            int wireTint = block.spec().material().getColor();
            boolean insulated = block.spec().insulated();
            colors.registerRgb((stack, layer) -> wireColor(wireTint, insulated, layer), block);
        }
        for (var holder : GTSignalWires.all()) {
            var block = holder.get();
            colors.registerRgb((stack, layer) -> SignalWireColors.tint(block.material(), layer), block);
        }
        for (var holder : GTEnergyNodes.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
        for (var holder : GTCreativeEnergy.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            var spec = block.spec();
            colors.registerRgb((stack, layer) -> creativeEnergyTint(spec, layer), block);
        }
        for (var holder : GTChemicalBatteries.allRegistered()) {
            colors.registerRgb(
                    (stack, layer) -> layer == 0
                            ? ((ChemicalBatteryItem) stack.getItem())
                                    .spec()
                                    .tint(((ChemicalBatteryItem) stack.getItem()).stored(stack))
                            : 0xFFFFFF,
                    holder.get());
        }
        for (var holder : GTLasers.all()) {
            if (holder.get() instanceof LaserConverterBlock laser) {
                colors.registerRgb(laser.spec().tint(), laser);
            }
        }
        colors.registerRgb((stack, layer) -> ZpmEnergy.stored(stack) > 0 ? 0xFFDD00 : 0x806E00, GTLasers.ZPM.get());
        for (var holder : zpmDischargers()) {
            colors.registerRgb(
                    (stack, layer) ->
                            layer == 0 ? GTMaterialRegistry.get("Osmiridium").getColor() : 0xFFDD00,
                    holder);
        }
        for (var holder : GTFuelRods.ALL) {
            FuelRodItem rod = holder.get();
            colors.registerRgb(rod.tintRgb(), rod);
        }
        colors.registerRgb(Materials.Lead.getColor(), reactorBlocks());
        colors.registerRgb(0x808080, GTLegacyEnergyDevices.MAGIC_FIELD_ABSORBER.get());
        for (var holder : GTLegacyEnergyDevices.POWER_CELLS) {
            var block = holder.get();
            colors.registerRgb(block.spec().color(), block);
        }
        for (Block block : Mc.blocks()) {
            if (block instanceof LongDistEndpointBlock endpoint) {
                colors.registerRgb(endpoint.material().getColor(), block);
            } else if (block instanceof LongDistanceTransformerBlock transformer) {
                colors.registerRgb(transformer.material().getColor(), block);
            }
        }
    }

    public static void registerRenderers(ClientRegistrar.Renderers renderers) {
        renderers.blockEntity(GTEnergyNodes.ENERGY_NODE.get(), EnergyNodeRenderer::new);
        renderers.blockEntity(GTChemicalBatteries.CHEMICAL_BATTERY.get(), ChemicalBatteryRenderer::new);
        renderers.blockEntity(GTBlockEntities.REACTOR_CORE.get(), ReactorRodRenderer::new);
        renderers.blockEntity(GTBlockEntities.REACTOR_CORE_2X2.get(), ReactorRodRenderer::new);
        renderers.blockEntity(GTBlockEntities.CREATIVE_ENERGY.get(), TankCoverRenderer::new);
    }

    public static void clientSetup(ClientRegistrar.ClientSetup setup) {
        ResourceLocation batteryCharge = Mc.gregtechId("battery_charge");
        setup.enqueueWork(() -> GTChemicalBatteries.allRegistered()
                .forEach(entry ->
                        ItemProperties.register(entry.get().asItem(), batteryCharge, (stack, level, entity, seed) -> {
                            ChemicalBatteryItem item = (ChemicalBatteryItem) stack.getItem();
                            return item.spec().display(item.stored(stack))
                                    / (float) item.spec().scale();
                        })));
    }

    private static int wireColor(int wireTint, boolean insulated, int layer) {
        return layer == 0 ? wireTint : (insulated && layer == 1) ? RUBBER_TINT : 0xFFFFFF;
    }

    private static int creativeEnergyTint(gregtech.engine.energy.CreativeEnergySpec spec, int layer) {
        return switch (spec.modelStyle()) {
            case SCHEME_D -> layer == 0 ? gregtech.engine.energy.CreativeEnergySpec.HULL_TINT : 0xFFFFFF;
            case ENGINE_R1 ->
                layer == 0
                        ? gregtech.engine.energy.CreativeEnergySpec.HULL_TINT
                        : (layer == 1 ? gregtech.engine.energy.CreativeEnergySpec.ENGINE_CORE_TINT : 0xFFFFFF);
            case CUTOUT_BEVEL ->
                layer == 0
                        ? spec.accentColor()
                        : (layer == 1 ? gregtech.engine.energy.CreativeEnergySpec.HULL_TINT : 0xFFFFFF);
        };
    }

    private static List<Block> zpmDischargers() {
        return List.of(
                GTLasers.ZPM_DISCHARGER_BASIC.get(),
                GTLasers.ZPM_DISCHARGER_ADVANCED.get(),
                GTLasers.ZPM_DISCHARGER_ELITE.get());
    }

    private static Block[] reactorBlocks() {
        return new Block[] {
            GTEnergyNodes.REACTOR_CORE_BLOCK.get(),
            GTEnergyNodes.REACTOR_CORE_2X2.get(),
            GTEnergyNodes.REACTOR_CASING.get()
        };
    }
}
