package gregtech.compat.jade;

import gregtech.content.blockentity.energy.ReactorCoreBlockEntity;
import gregtech.engine.stack.NbtCompat;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.*;
import snownee.jade.api.config.IPluginConfig;

public enum ReactorJadeProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    @Override
    public ResourceLocation getUid() {
        return ResourceLocation.fromNamespaceAndPath("gt6ce", "reactor");
    }

    @Override
    public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof ReactorCoreBlockEntity c)) return;
        tag.putString("gt_reactor_hot_side", c.outputSide().getSerializedName());
        tag.putString("gt_reactor_cold_side", c.coldOutputSide().getSerializedName());
        tag.putInt("gt_reactor_rods", c.rodCount());
        tag.putInt("gt_reactor_slots", c.rods.length);
        tag.putLong("gt_reactor_neutrons", c.neutronTotal());
        tag.putLong("gt_reactor_heat", c.lastHeat);
        tag.putLong("gt_reactor_stored", c.storedHeat);
        tag.putBoolean("gt_reactor_stopped", c.stopped);
        tag.putInt("gt_reactor_overflow", c.overflowCount());
        var lookup = accessor.getLevel().registryAccess();
        var in = c.input.getFluid();
        var out = c.output.getFluid();
        if (!in.isEmpty()) tag.put("gt_reactor_in", NbtCompat.saveFluid(in, lookup));
        if (!out.isEmpty()) tag.put("gt_reactor_out", NbtCompat.saveFluid(out, lookup));
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        var d = accessor.getServerData();
        if (!d.contains("gt_reactor_rods")) return;
        JadeText.add(
                tooltip,
                Component.translatable(
                        "message.gt6ce.reactor.detail",
                        d.getInt("gt_reactor_rods"),
                        d.getInt("gt_reactor_slots"),
                        d.getLong("gt_reactor_neutrons"),
                        d.getLong("gt_reactor_heat"),
                        Component.translatable(
                                d.getBoolean("gt_reactor_stopped")
                                        ? "message.gt6ce.reactor.stopped"
                                        : "message.gt6ce.reactor.running"),
                        d.getInt("gt_reactor_overflow")));
        JadeText.add(
                tooltip,
                Component.translatable(
                        "jade.gt6ce.reactor.ports",
                        JadeText.direction(d.getString("gt_reactor_hot_side")),
                        JadeText.direction(d.getString("gt_reactor_cold_side"))));
        JadeText.add(tooltip, Component.translatable("jade.gt6ce.reactor.heat", d.getLong("gt_reactor_stored")));
        var lookup = accessor.getLevel().registryAccess();
        for (String key : new String[] {"gt_reactor_in", "gt_reactor_out"}) {
            var fluid = NbtCompat.readFluid(d.getCompound(key), lookup);
            if (!fluid.isEmpty()) {
                JadeText.add(
                        tooltip,
                        gregtech.engine.fluid.FluidUnits.text(
                                "jade.gt6ce.reactor.fluid", fluid.getDisplayName(), fluid.getAmount()));
            }
        }
    }
}
