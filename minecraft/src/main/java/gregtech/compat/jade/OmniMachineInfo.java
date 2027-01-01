package gregtech.compat.jade;

import gregtech.content.block.misc.AutoHammerBlockEntity;
import gregtech.content.block.misc.AutoToolBlockEntity;
import gregtech.content.blockentity.energy.ReactorCoreBlockEntity;
import gregtech.content.blockentity.machine.*;
import gregtech.content.blockentity.tool.*;
import gregtech.content.tool.AnvilRules;
import gregtech.engine.machine.ITileEntityMold;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Workshop contents and processing observations from GregTech6.xml, using native state only. */
final class OmniMachineInfo {
    private OmniMachineInfo() {}

    static void append(JadeInspection info, BlockEntity entity, snownee.jade.api.BlockAccessor accessor) {
        if (entity instanceof MaterialAnvilBlockEntity anvil) {
            info.line("anvil_hint");
            info.line("durability", anvil.remainingDurability() / 10000);
            var facing = entity.getBlockState().getValue(gregtech.content.block.tool.MaterialAnvilBlock.FACING);
            var hit = accessor.getHitResult();
            if (AnvilRules.canInteract(hit)) {
                var surface = AnvilRules.target(facing, hit).surface();
                info.line(
                        "anvil_surface",
                        JadeInspection.label("anvil_" + surface.name().toLowerCase(java.util.Locale.ROOT)));
            }
            info.item("input", 0, anvil.workpiece(0));
            info.item("input", 1, anvil.workpiece(1));
            info.item("output", 0, anvil.outputSlot(0));
            info.item("output", 1, anvil.outputSlot(1));
        } else if (entity instanceof ManualToolBlockEntity tool) {
            if (tool.kind() == ManualToolBlockEntity.Kind.GRINDSTONE) {
                info.line("abrasive", tool.stoneUses());
                info.line("manual_progress", tool.workProgress());
            } else if (tool.kind() == ManualToolBlockEntity.Kind.SIFTING) {
                info.item("input", 0, tool.work());
                var outputs = tool.outputSnapshot();
                boolean blocked = outputs.stream().anyMatch(stack -> !stack.isEmpty());
                info.line(
                        "state",
                        JadeInspection.label(
                                blocked ? "collect_outputs" : tool.work().isEmpty() ? "waiting" : "manual_work"));
                for (int i = 0; i < outputs.size(); i++) info.item("output", i, outputs.get(i));
            }
        } else if (entity instanceof AdvancedButtonBlockEntity button) {
            String mode = button.isLampMode() ? "lamp" : button.maxLength() > 0 ? "button" : "switch";
            info.line("mode", JadeInspection.label("advanced_button_" + mode));
            info.line("strength", button.strength());
            if (button.maxLength() > 0) info.line("pulse_length", button.maxLength());
            info.line(
                    "polarity",
                    JadeInspection.label(button.isInverted() ? "advanced_button_inverted" : "advanced_button_normal"));
            info.line("signal", JadeInspection.label(button.isActive() ? "signal_active" : "signal_idle"));
        } else if (entity instanceof ProcessingToolBlockEntity tool) {
            info.groupedInventory();
            int inputs = tool.recipes().itemInputSlots;
            info.inventory("input", tool.inventory(), 0, inputs);
            info.inventory("output", tool.inventory(), inputs, tool.recipes().itemOutputSlots);
            info.tanks("input", tool.inputTanksForInspection());
            info.tanks("output", tool.outputTanksForInspection());
        } else if (entity instanceof CrucibleFaucetBlockEntity faucet) {
            info.flag("auto_output", faucet.isAutoPull());
        } else if (entity instanceof MoldBlockEntity mold) {
            moldSides(info, mold, mold.getAutoPullDirections());
            if (mold.getAutoPullDirections() != 0) info.flag("redstone_required", mold.isUseRedstone());
        } else if (entity instanceof MoldBasinBlockEntity basin) {
            moldSides(info, basin, basin.getAutoPullDirections());
        } else if (entity instanceof DustFunnelBlockEntity funnel) {
            info.groupedInventory();
            info.item("input", 0, funnel.inputForInspection());
        } else if (entity instanceof AutoHammerBlockEntity hammer) {
            info.state(!hammer.stopped(), hammer.isActive());
            info.line("stored", hammer.storedEnergy(), hammer.energyUnit());
            info.line(
                    "auto_hammer_strike_mode",
                    JadeInspection.label(
                            "auto_hammer_strike_" + hammer.strikeMode().id()));
            info.line(
                    "auto_hammer_readiness_mode",
                    JadeInspection.label(
                            "auto_hammer_readiness_" + hammer.readinessMode().id()));
        } else if (entity instanceof AutoToolBlockEntity tool) {
            info.state(!tool.stopped(), tool.isActive());
            info.line("stored", tool.storedEnergy(), tool.energyUnit());
        } else if (entity instanceof ReactorCoreBlockEntity reactor) {
            for (int i = 0; i < reactor.rods.length; i++)
                if (!reactor.rods[i].isEmpty()) {
                    info.item("rod", i, reactor.rods[i]);
                    info.line("rod_neutrons", i + 1, reactor.neutrons[i]);
                }
        } else if (entity instanceof HeatExchangerBlockEntity heat) {
            info.state(true, heat.isConverting());
            info.line("buffer", heat.heatStored(), heat.heatCapacity(), "HU");
            info.line("rated_output", heat.settings().rate(), "HU");
            var tanks = heat.resolveGTFluidCapability(null);
            if (tanks != null) {
                for (int i = 0; i < tanks.getTanks(); i++) {
                    var fluid = tanks.getFluidInTank(i);
                    info.fluid(i == 0 ? "input" : "output", 0, fluid, fluid.amount(), tanks.getTankCapacity(i));
                }
            }
        } else if (entity instanceof BurningBoxBlockEntity box) {
            // Fuel/ash rows below replace Jade's unclassified item and fluid storage sections.
            info.groupedInventory();
            info.state(true, box.isBurning());
            info.line("fuel_energy", box.remainingFuelEnergy());
            long rate = box.spec().outputRate();
            if (rate > 0) info.line("fuel_ticks", box.remainingFuelEnergy() / rate);
            info.line("rated_output", rate, "HU");
            info.item("fuel", 0, box.fuelForInspection());
            info.item("ash", 0, box.ashForInspection());
            info.item("pending", 0, box.pendingAshForInspection());
            var tank = box.fuelTankForInspection();
            if (tank != null) info.fluid("fuel", 0, tank.getFluid(), tank.getAmount(), tank.capacity());
        } else if (entity instanceof SolidBurningBoxBlockEntity box) {
            // BurningBoxJadeProvider renders the fuel and ash slots for this block.
            info.groupedInventory();
            info.state(true, box.isBurning());
            long rate = box.getEnergySizeOutputRecommended(gregtech.content.data.GregTechTags.Energy.HU, Direction.UP);
            if (rate > 0) info.line("fuel_ticks", box.getStoredHeat() / rate);
            info.line("rated_output", rate, "HU");
        }
    }

    private static void moldSides(JadeInspection info, ITileEntityMold mold, int autoMask) {
        // Current molds expose input faces and an auto-pull mask, not the old saved connection field.
        for (Direction side : Direction.values())
            if (mold.isMoldInputSide(side.ordinal()) && (autoMask & (1 << side.ordinal())) != 0)
                info.line(
                        "mold_side",
                        new JadeInspection.Label("jade.gt6ce.direction." + side.getSerializedName()),
                        JadeInspection.label("automatic"));
    }
}
