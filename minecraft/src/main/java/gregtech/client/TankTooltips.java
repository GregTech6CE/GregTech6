package gregtech.client;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialTextureSet;
import gregtech.engine.fluid.FluidHazard;
import gregtech.engine.machine.ItemPipeSpec;
import gregtech.engine.machine.PipeSpec;
import gregtech.engine.machine.TankSpec;
import gregtech.engine.mod.GregTechIdentity;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** GT6-style tooltips for fluid containers and pipes. */
public final class TankTooltips {
    private TankTooltips() {}

    // === Tank Tooltips ===

    public static void appendTank(TankSpec spec, List<Component> tooltip) {
        appendTankState(spec, new gregtech.engine.fluid.FluidTankGT(spec.capacity()), false, tooltip);
    }

    public static void appendTank(
            TankSpec spec,
            net.minecraft.world.item.ItemStack stack,
            List<Component> tooltip,
            @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        var data = gregtech.bridge.stack.BlockEntityData.read(stack);
        var tank = new gregtech.engine.fluid.FluidTankGT(spec.capacity());
        if (data != null && data.contains("gt.tank"))
            tank.readFromNBT(data.getCompound("gt.tank"), gregtech.bridge.stack.RegistryContext.orCurrent(lookup));
        appendTankState(spec, tank, data != null && data.getBoolean("gt.soft_hammer"), tooltip);
    }

    private static void appendTankState(
            TankSpec spec, gregtech.engine.fluid.FluidTankGT tank, boolean sealed, List<Component> tooltip) {
        GTMaterial mat = spec.material();

        var fluid = tank.getFluidLong();
        if (fluid.isEmpty()) {
            tooltip.add(Component.translatable("gt.lang.pipe.stats.capacity")
                    .append(Component.literal(
                            formatLargeNumber(tank.capacity()) + " " + gregtech.engine.fluid.FluidUnits.unit()))
                    .withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.translatable(
                            "tooltip.gt6ce.tank.contents",
                            formatLargeNumber(tank.getAmount()),
                            gregtech.engine.fluid.FluidUnits.unit(),
                            fluid.displayName(),
                            Component.translatable(
                                    gregtech.engine.fluid.FluidHazards.isGas(fluid.fluid())
                                            ? "tooltip.gt6ce.tank.state.gaseous"
                                            : "tooltip.gt6ce.tank.state.liquid"),
                            formatLargeNumber(tank.capacity()))
                    .withStyle(ChatFormatting.AQUA));
        }
        // TileEntityBase08Barrel includes these for wooden barrels as well.
        tooltip.add(Component.translatable("gt.lang.nogui.funnel.tap.tank").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("gt.lang.no.powerconducting.fluids").withStyle(ChatFormatting.GOLD));

        // Proof flags
        appendProtections(spec.protections(), tooltip);
        if (spec.simpleOnly())
            tooltip.add(Component.translatable("gt.lang.only.simple").withStyle(ChatFormatting.GOLD));

        // Meltdown warning
        long maxTempK = spec.maxTemperature();
        if (maxTempK < Long.MAX_VALUE) {
            tooltip.add(Component.empty()
                    .append(Component.translatable("gt.lang.hazard.meltdown").withStyle(ChatFormatting.RED))
                    .append(Component.translatable("tooltip.gt6ce.ui.temperature_paren", maxTempK)
                            .withStyle(ChatFormatting.WHITE)));
        }

        // Tool usage hints
        tooltip.add(Component.translatable("gt.lang.use.monkey.wrench.to.toggle.auto.outputs")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("gt.lang.use.soft.hammer.to.toggle").withStyle(ChatFormatting.GRAY));
        tooltip.add(
                Component.translatable("gt.lang.use.magnifyingglass.to.detail").withStyle(ChatFormatting.GRAY));

        // Blast resistance
        appendBlastResistance(spec.blastResistance(), tooltip);

        // Harvest info
        appendHarvestInfo(mat, tooltip);
    }

    // === Pipe Tooltips ===

    public static void appendPipe(PipeSpec spec, List<Component> tooltip) {
        GTMaterial mat = spec.material();

        // Bandwidth (throughput per tick)
        long bandwidth = spec.bandwidthPerTank();
        tooltip.add(Component.empty()
                .append(Component.translatable("gt.lang.pipe.stats.bandwidth").withStyle(ChatFormatting.AQUA))
                .append(Component.translatable(
                                "tooltip.gt6ce.ui.value_unit_per_tick",
                                formatLargeNumber(bandwidth),
                                gregtech.engine.fluid.FluidUnits.unit())
                        .withStyle(ChatFormatting.WHITE)));

        if (spec.tankCount() > 1)
            tooltip.add(Component.translatable("tooltip.gt6ce.pipe.channels", spec.tankCount())
                    .withStyle(ChatFormatting.AQUA));

        // Proof flags
        appendProtections(spec.protections(), tooltip);

        // Meltdown warning
        long maxTempK = spec.maxTemperature();
        if (maxTempK < Long.MAX_VALUE) {
            tooltip.add(Component.empty()
                    .append(Component.translatable("gt.lang.hazard.meltdown").withStyle(ChatFormatting.RED))
                    .append(Component.translatable("tooltip.gt6ce.ui.temperature_paren", maxTempK)
                            .withStyle(ChatFormatting.WHITE)));
        }

        if (spec.contactDamage()) {
            tooltip.add(Component.translatable("gt.lang.hazard.contact").withStyle(ChatFormatting.DARK_RED));
        }

        // Tool usage hints (pipe-specific — no auto output / state toggle)
        tooltip.add(Component.translatable("gt.lang.use.x.to.toggle.connection.pre")
                .append(Component.translatable("gt.lang.tool.name.wrench"))
                .append(Component.translatable("gt.lang.use.x.to.toggle.connection.post"))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(
                Component.translatable("gt.lang.use.magnifyingglass.to.detail").withStyle(ChatFormatting.GRAY));

        // Blast resistance
        appendBlastResistance(spec.blastResistance(), tooltip);

        // Harvest tool info
        appendHarvestInfo(mat, tooltip);
    }

    // === Item Pipe Tooltips ===

    public static void appendItemPipe(ItemPipeSpec spec, List<Component> tooltip) {
        GTMaterial mat = spec.material();

        // Stepsize
        tooltip.add(Component.empty()
                .append(Component.translatable("gt.lang.pipe.stats.stepsize").withStyle(ChatFormatting.AQUA))
                .append(Component.literal(formatLargeNumber(spec.stepSize())).withStyle(ChatFormatting.WHITE)));

        // Bandwidth (items per second = invSize)
        tooltip.add(Component.empty()
                .append(Component.translatable("gt.lang.pipe.stats.bandwidth").withStyle(ChatFormatting.AQUA))
                .append(Component.translatable("tooltip.gt6ce.ui.per_second", spec.invSize())
                        .withStyle(ChatFormatting.WHITE)));

        // Tool usage hints
        tooltip.add(Component.translatable("gt.lang.use.x.to.toggle.connection.pre")
                .append(Component.translatable("gt.lang.tool.name.wrench"))
                .append(Component.translatable("gt.lang.use.x.to.toggle.connection.post"))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("gt.lang.use.monkey.wrench.to.set.input.side")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("gt.lang.use.monkey.wrench.to.set.output.side")
                .withStyle(ChatFormatting.GRAY));

        // Blast resistance
        appendBlastResistance(spec.blastResistance(), tooltip);

        // Tool harvest info
        appendHarvestInfo(mat, tooltip);
    }

    // === Shared helpers ===

    private static void appendBlastResistance(float resistance, List<Component> tooltip) {
        TooltipHelper.appendBlastResistance(resistance, tooltip);
    }

    private static void appendProtections(Set<FluidHazard> protections, List<Component> tooltip) {
        for (FluidHazard hazard : FluidHazard.values()) {
            if (protections.contains(hazard)) {
                String key = "gt.lang.proof." + hazard.name().toLowerCase(Locale.ROOT);
                tooltip.add(Component.translatable(key).withStyle(ChatFormatting.GOLD));
            }
        }
    }

    private static void appendHarvestInfo(GTMaterial mat, List<Component> tooltip) {
        MaterialTextureSet texSet = mat.getTextureSet();
        String toolKey = resolveHarvestToolKey(texSet);
        if (mat.hasToolStats()) {
            tooltip.add(Component.empty()
                    .append(Component.translatable(
                                    "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".machine.harvest.tool_label")
                            .withStyle(ChatFormatting.GRAY))
                    .append(Component.translatable(toolKey).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" (" + mat.getToolQuality() + ", ")
                            .append(gregtech.engine.material.MaterialPresentation.name(mat))
                            .append(")")
                            .withStyle(ChatFormatting.GRAY)));
        } else {
            tooltip.add(Component.empty()
                    .append(Component.translatable(
                                    "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".machine.hand_harvest")
                            .withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(", "))
                    .append(Component.translatable(
                                    "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".machine.harvest.but_label")
                            .withStyle(ChatFormatting.GRAY))
                    .append(Component.translatable(toolKey).withStyle(ChatFormatting.WHITE))
                    .append(Component.translatable(
                                    "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".machine.harvest.faster")
                            .withStyle(ChatFormatting.GRAY)));
        }
    }

    private static String resolveHarvestToolKey(MaterialTextureSet texSet) {
        if (texSet == MaterialTextureSet.RUBBER) {
            return "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".machine.harvest_shears";
        }
        if (texSet == MaterialTextureSet.WOOD) {
            return "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".machine.harvest_axe";
        }
        return "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".machine.harvest_wrench";
    }

    // === Magnifying Glass Info (sent to player chat) ===

    public static void sendTankInfo(
            gregtech.content.blockentity.machine.TankBlockEntity tank,
            net.minecraft.world.entity.player.Player player) {
        TankSpec spec = tank.spec();
        var fluid = tank.getFluidInTank(0);
        boolean autoOutput = tank.isAutoOutput();
        boolean someState = tank.getSoftHammerState();

        // Auto output status
        player.sendSystemMessage(Component.empty()
                .append(
                        autoOutput
                                // Version-specific branch.
                                ? Component.translatable(
                                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tank.info.auto_output")
                                : Component.translatable(
                                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tank.info.no_auto_output"))
                .withStyle(autoOutput ? ChatFormatting.GREEN : ChatFormatting.WHITE));

        // Soft hammer state — GT6 calls this "Sealed"; the lock is kept without fermentation.
        if (!someState) {
            player.sendSystemMessage(
                    Component.translatable("tooltip.gt6ce.ui.normal").withStyle(ChatFormatting.GRAY));
        } else {
            player.sendSystemMessage(
                    Component.translatable("tooltip.gt6ce.ui.sealed").withStyle(ChatFormatting.GREEN));
        }

        if (fluid.isEmpty()) {
            player.sendSystemMessage(Component.empty()
                    .append(Component.translatable(
                                    "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tank.info.capacity")
                            .withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(": " + formatLargeNumber(spec.capacity()) + " "
                                    + gregtech.engine.fluid.FluidUnits.unit())
                            .withStyle(ChatFormatting.AQUA)));
        } else {
            player.sendSystemMessage(Component.empty()
                    .append(gregtech.engine.fluid.FluidUnits.text(
                                    "tooltip.gt6ce.ui.liters_of", formatLargeNumber(fluid.amount()))
                            .withStyle(ChatFormatting.WHITE))
                    .append(fluid.displayName())
                    .append(gregtech.engine.fluid.FluidUnits.text(
                                    "tooltip.gt6ce.ui.max_fluid", formatLargeNumber(spec.capacity()))
                            .withStyle(ChatFormatting.AQUA)));
        }
    }

    // === Number formatting ===

    static String formatLargeNumber(long value) {
        if (value >= 1_000_000) {
            return String.format(Locale.ROOT, "%,d", value).replace(',', '_');
        }
        if (value >= 1000) {
            return String.format(Locale.ROOT, "%,d", value);
        }
        return Long.toString(value);
    }
}
