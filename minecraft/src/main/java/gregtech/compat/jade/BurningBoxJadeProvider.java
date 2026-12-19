package gregtech.compat.jade;

import gregtech.content.blockentity.machine.SolidBurningBoxBlockEntity;
import gregtech.engine.stack.NbtCompat;
import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** Stored heat and front inventory for solid burning boxes. */
public enum BurningBoxJadeProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath("gt6ce", "burning_box");
    private static final String NBT_HEAT = "gt_heat";
    private static final String NBT_FUEL = "gt_fuel";
    private static final String NBT_ASH = "gt_ash";

    @Override
    public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof SolidBurningBoxBlockEntity burningBox)) {
            return;
        }
        tag.putLong(NBT_HEAT, burningBox.getStoredHeat());
        ItemStack fuel = burningBox.getFuelStack();
        if (!fuel.isEmpty()) {
            tag.put(NBT_FUEL, NbtCompat.saveItem(fuel, accessor.getLevel().registryAccess()));
        }
        ItemStack ash = burningBox.getAshStack();
        if (!ash.isEmpty()) {
            tag.put(NBT_ASH, NbtCompat.saveItem(ash, accessor.getLevel().registryAccess()));
        }
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        CompoundTag data = accessor.getServerData();
        if (!data.contains(NBT_HEAT, CompoundTag.TAG_LONG)) {
            return;
        }
        // The fuel and ash rows below are the authoritative storage view.
        tooltip.remove(JadeCompatIds.UNIVERSAL_ITEM_STORAGE);
        tooltip.remove(JadeCompatIds.UNIVERSAL_FLUID_STORAGE);
        JadeText.add(tooltip, Component.translatable("jade.gt6ce.burning_box.heat", format(data.getLong(NBT_HEAT))));
        if (data.contains(NBT_FUEL, CompoundTag.TAG_COMPOUND)) {
            ItemStack fuel = NbtCompat.readItem(
                    data.getCompound(NBT_FUEL), accessor.getLevel().registryAccess());
            JadeText.add(
                    tooltip,
                    Component.translatable("jade.gt6ce.burning_box.fuel", fuel.getHoverName(), fuel.getCount()));
        }
        if (data.contains(NBT_ASH, CompoundTag.TAG_COMPOUND)) {
            ItemStack ash = NbtCompat.readItem(
                    data.getCompound(NBT_ASH), accessor.getLevel().registryAccess());
            JadeText.add(
                    tooltip, Component.translatable("jade.gt6ce.burning_box.ash", ash.getHoverName(), ash.getCount()));
        }
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    /** Must run after Jade's universal storage so the duplicate rows can be removed. */
    @Override
    public int getDefaultPriority() {
        return 1002;
    }

    private static String format(long value) {
        return String.format(Locale.US, "%,d", value);
    }
}
