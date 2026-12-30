package gregtech.compat.jade;

import static gregtech.compat.jade.JadeCompatIds.UNIVERSAL_FLUID_STORAGE;

import gregtech.api.machine.BlockFace;
import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.engine.fluid.FluidUnits;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.*;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.fluid.JadeFluidObject;
import snownee.jade.api.view.FluidView;

/** Pipe throughput or local tank contents, and barrel modes. */
public enum FluidVesselJadeProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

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
            var stored = tank.getFluidTank();
            data.put(
                    "fluid",
                    FluidView.writeDefault(
                            JadeFluidObject.of(stored.getFluidLong().fluid(), stored.getAmount()), stored.capacity()));
            data.putBoolean("auto", tank.isAutoOutput());
            data.putBoolean("sealed", tank.getSoftHammerState());
        } else if (accessor.getBlockEntity() instanceof FluidPipeBlockEntity pipe) {
            if (FluidNetworkSources.isTarget(pipe)) {
                var face = BlockFace.of(accessor.getHitResult().getDirection().ordinal());
                data.putString("kind", "network_pipe");
                data.putLong("flow", pipe.progressValue(face));
                data.putLong("bandwidth", pipe.progressMaximum(face));
            } else {
                data.putString("kind", "pipe");
                var contents = new ListTag();
                for (int i = 0; i < Math.min(4, pipe.getTanks()); i++) {
                    var fluid = pipe.getFluidInTank(i);
                    contents.add(FluidView.writeDefault(
                            JadeFluidObject.of(fluid.fluid(), fluid.amount()), pipe.getTankCapacity(i)));
                }
                data.put("contents", contents);
            }
        } else return;
        tag.put("gt_vessel", data);
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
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
            JadeText.detail(
                    tooltip,
                    "jade.gt6ce.vessel.flow",
                    data.getLong("flow"),
                    data.getLong("bandwidth"),
                    FluidUnits.unit());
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
        } else {
            // Replace Jade's combined storage view so each physical tank has just one bar.
            var contents = data.getList("contents", CompoundTag.TAG_COMPOUND);
            for (int i = 0; i < Math.min(4, contents.size()); i++) {
                var view = JadeBars.readFluid(contents.getCompound(i));
                if (view == null) continue;
                Component label = view.overrideText != null
                        ? view.overrideText
                        : Component.translatable("jade.fluid", view.fluidName, view.current);
                tooltip.add(JadeBars.fluid(view, label));
            }
        }
    }

    @Override
    public int getDefaultPriority() {
        return 1001;
    }
}
