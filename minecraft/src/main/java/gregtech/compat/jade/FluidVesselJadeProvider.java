package gregtech.compat.jade;

import static gregtech.compat.jade.JadeCompatIds.UNIVERSAL_FLUID_STORAGE;

import gregtech.api.machine.BlockFace;
import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.engine.fluid.FluidUnits;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.*;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.fluid.JadeFluidObject;
import snownee.jade.api.view.FluidView;

/** Pipe throughput, tank contents and barrel modes. */
public enum FluidVesselJadeProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    @FunctionalInterface
    interface DetailSink {
        void detail(String key, Object... args);
    }

    @Override
    public ResourceLocation getUid() {
        return ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_vessel");
    }

    @Override
    public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
        var data = new CompoundTag();
        if (accessor.getBlockEntity() instanceof CreativeFluidTankBlockEntity creativeTank) {
            data.putString("kind", "creative_tank");
            var fluid = creativeTank.lockedFluid();
            if (!fluid.isEmpty()) {
                data.put("fluid", FluidView.writeDefault(JadeFluidObject.of(fluid.fluid(), 1000L), 1000L));
            }
            data.putBoolean("auto", creativeTank.isAutoOutput());
        } else if (accessor.getBlockEntity() instanceof TankBlockEntity tank) {
            data.putString("kind", "tank");
            var stored = tank.getFluidInTank(0);
            data.put(
                    "fluid",
                    FluidView.writeDefault(
                            JadeFluidObject.of(stored.fluid(), stored.amount()), tank.getTankCapacityLong(0)));
            data.putBoolean("auto", tank.isAutoOutput());
            data.putBoolean("sealed", tank.getSoftHammerState());
        } else if (accessor.getBlockEntity() instanceof FluidPipeBlockEntity pipe) {
            var face = BlockFace.of(accessor.getHitResult().getDirection().ordinal());
            data.putString("kind", "network_pipe");
            data.putLong("flow", pipe.progressValue(face));
            data.putLong("bandwidth", pipe.progressMaximum(face));
        } else return;
        tag.put("gt_vessel", data);
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        appendTooltip(tooltip, accessor, config, (key, args) -> JadeText.detail(tooltip, key, args));
    }

    void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config, DetailSink details) {
        if (accessor.getBlockEntity() instanceof gregtech.content.blockentity.inventory.EnderGarbageBlockEntity) {
            // The int-sized fluid capability describes a transfer window, not finite storage.
            tooltip.remove(UNIVERSAL_FLUID_STORAGE);
            tooltip.add(JadeBars.progress(0, Component.translatable("jade.gt6ce.unlimited"), 0x808080));
            return;
        }
        if (!accessor.getServerData().contains("gt_vessel")) return;
        var data = accessor.getServerData().getCompound("gt_vessel");
        tooltip.remove(UNIVERSAL_FLUID_STORAGE);
        String kind = data.getString("kind");
        if (kind.equals("network_pipe")) {
            details.detail(
                    "tooltip.gt6ce.pipe.flow", data.getLong("flow"), data.getLong("bandwidth"), FluidUnits.unit());
        } else if (kind.equals("creative_tank")) {
            if (data.contains("fluid")) {
                var view = JadeBars.readFluid(data.getCompound("fluid"));
                if (view != null) {
                    tooltip.add(JadeBars.fluid(
                            view,
                            Component.empty()
                                    .append(view.fluidName)
                                    .append(Component.literal(" (∞ " + FluidUnits.unit() + ")"))));
                }
            } else {
                tooltip.add(JadeBars.progress(0, Component.translatable("gui.gt6ce.empty"), 0x7C629C));
            }
            JadeText.add(
                    tooltip,
                    Component.translatable(
                            "jade.gt6ce.vessel.auto",
                            Component.translatable(
                                    "jade.gt6ce.vessel." + (data.getBoolean("auto") ? "enabled" : "disabled"))));
        } else if (kind.equals("tank")) {
            var view = JadeBars.readFluid(data.getCompound("fluid"));
            if (view != null)
                tooltip.add(JadeBars.fluid(
                        view,
                        view.overrideText != null
                                ? view.overrideText
                                : Component.translatable("jade.fluid", view.fluidName, view.current)));
            JadeText.add(
                    tooltip,
                    Component.translatable(
                            "jade.gt6ce.vessel.auto",
                            Component.translatable(
                                    "jade.gt6ce.vessel." + (data.getBoolean("auto") ? "enabled" : "disabled"))));
            JadeText.add(
                    tooltip,
                    Component.translatable("jade.gt6ce.vessel." + (data.getBoolean("sealed") ? "sealed" : "unsealed")));
        }
    }

    @Override
    public int getDefaultPriority() {
        return 1001;
    }
}
