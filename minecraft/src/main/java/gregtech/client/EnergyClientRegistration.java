package gregtech.client;

import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.content.block.energy.LaserConverterBlock;
import gregtech.content.block.energy.ZpmDischargerBlock;
import gregtech.content.block.energy.ZpmModuleBlock;
import gregtech.content.energy.SignalWireColors;
import gregtech.content.energy.ZpmEnergy;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.item.FuelRodItem;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTAxles;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTEnergyNodes;
import gregtech.content.registry.GTFuelRods;
import gregtech.content.registry.GTGearboxes;
import gregtech.content.registry.GTLasers;
import gregtech.content.registry.GTSignalWires;
import gregtech.content.registry.GTWires;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.platform.Mc;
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
    }

    public static void registerRenderers(ClientRegistrar.Renderers renderers) {
        renderers.blockEntity(GTEnergyNodes.ENERGY_NODE.get(), EnergyNodeRenderer::new);
        renderers.blockEntity(GTChemicalBatteries.CHEMICAL_BATTERY.get(), ChemicalBatteryRenderer::new);
        renderers.blockEntity(GTBlockEntities.REACTOR_CORE.get(), ReactorRodRenderer::new);
        renderers.blockEntity(GTBlockEntities.REACTOR_CORE_2X2.get(), ReactorRodRenderer::new);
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
