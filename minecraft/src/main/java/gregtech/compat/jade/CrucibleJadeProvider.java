package gregtech.compat.jade;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.machine.SmeltingCrucibleBlock;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** Temperature, safety limits, and internal material content for smelting crucibles. */
public enum CrucibleJadeProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath("gt6ce", "crucible");
    private static final String NBT_TEMPERATURE = "gt_crucible_temp";
    private static final String NBT_CONTENT = "gt_crucible_content";
    private static final String NBT_SOLIDS = "gt_crucible_solids";
    private static final String NBT_CACHE = "gt_crucible_cache";
    private static final String NBT_USED_UNITS = "gt_crucible_used_units";
    private static final String NBT_CAPACITY_UNITS = "gt_crucible_capacity_units";
    private static final String NBT_MOLTEN = "gt_crucible_molten";
    private static final String NBT_WARNING = "gt_crucible_warning";
    private static final String NBT_MELT_LIMIT = "gt_crucible_melt_limit";
    private static final String NBT_DISPLAY_MAT = "gt_crucible_display_mat";

    @Override
    public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
        var entity = accessor.getBlockEntity();
        SmeltingCrucibleBlockEntity crucible = entity instanceof SmeltingCrucibleBlockEntity direct
                ? direct
                : entity instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity port
                        ? (port.crucibleController() instanceof SmeltingCrucibleBlockEntity owner ? owner : null)
                        : null;
        if (crucible == null) return;
        appendCrucibleData(tag, crucible);
    }

    public static void appendCrucibleData(CompoundTag tag, SmeltingCrucibleBlockEntity crucible) {
        tag.putLong(NBT_TEMPERATURE, crucible.getTemperature());
        var contents = new net.minecraft.nbt.ListTag();
        for (var stack : crucible.getContentView()) {
            if (stack.amount <= 0 || !stack.material.isValid()) continue;
            var row = new CompoundTag();
            row.putString("material", stack.material.getName());
            row.putLong("amount", stack.amount);
            row.putBoolean("molten", crucible.getTemperature() >= stack.material.getMeltingPoint());
            contents.add(row);
        }
        tag.put(NBT_CONTENT, contents);
        long temperature = crucible.getTemperature();
        if (temperature > gregtech.util.GTEntityHelper.HEAT_THRESHOLD) {
            float damage = (temperature - gregtech.util.GTEntityHelper.ENV_TEMP) / 50.0F;
            boolean large = crucible instanceof gregtech.content.blockentity.machine.LargeCrucibleControllerBlockEntity;
            tag.putFloat("gt_crucible_contact", large ? damage : Math.max(1, Math.min(10, damage)));
        }
        tag.putLong(NBT_USED_UNITS, crucible.getCrucibleContentAmount());
        tag.putLong(NBT_CAPACITY_UNITS, crucible.getMoltenCapacityUnits());
        tag.putBoolean(NBT_MOLTEN, crucible.isDisplayedMolten());
        tag.putBoolean(NBT_WARNING, crucible.isMeltDownWarning());
        tag.putBoolean(
                "gt_crucible_break_meltdown",
                crucible.getBlockState().getBlock() instanceof SmeltingCrucibleBlock
                        && temperature
                                >= gregtech.engine.machine.crucible.CrucibleHazards.BREAK_MELTDOWN_TEMPERATURE_K);
        tag.putLong(NBT_MELT_LIMIT, crucible.getMeltDownLimitK());
        GTMaterial displayed = crucible.getDisplayedMaterial();
        if (displayed != null && displayed.isValid()) {
            tag.putString(NBT_DISPLAY_MAT, displayed.getLocalName());
        }
        ItemStack cache = crucible.getCacheStack();
        if (!cache.isEmpty()) {
            tag.put(NBT_CACHE, NbtCompat.saveItem(cache, crucible.getLevel().registryAccess()));
        }
        var queuedSolids = crucible.getSolidQueueView();
        if (!queuedSolids.isEmpty()) {
            List<ItemStack> templates = new ArrayList<>();
            List<Integer> counts = new ArrayList<>();
            for (ItemStack solid : queuedSolids) {
                if (solid.isEmpty()) continue;
                int index = -1;
                for (int i = 0; i < templates.size(); i++) {
                    if (StackCompat.sameItem(templates.get(i), solid)) {
                        index = i;
                        break;
                    }
                }
                if (index >= 0) {
                    counts.set(index, counts.get(index) + solid.getCount());
                } else {
                    templates.add(solid.copyWithCount(1));
                    counts.add(solid.getCount());
                }
            }
            var solidsTag = new net.minecraft.nbt.ListTag();
            for (int i = 0; i < templates.size(); i++) {
                var row = new CompoundTag();
                row.put(
                        "item",
                        NbtCompat.saveItem(templates.get(i), crucible.getLevel().registryAccess()));
                row.putInt("count", counts.get(i));
                solidsTag.add(row);
            }
            tag.put(NBT_SOLIDS, solidsTag);
        }
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        CompoundTag data = accessor.getServerData();
        if (!data.contains(NBT_TEMPERATURE, CompoundTag.TAG_LONG)) {
            return;
        }
        long temperature = data.getLong(NBT_TEMPERATURE);
        JadeText.detail(tooltip, "jade.gt6ce.mold.temperature", temperature, data.getLong(NBT_MELT_LIMIT));
        if (data.getFloat("gt_crucible_contact") > 0)
            JadeText.add(
                    tooltip,
                    Component.translatable("jade.gt6ce.omni.hot_surface", data.getFloat("gt_crucible_contact"))
                            .withStyle(net.minecraft.ChatFormatting.RED));
        if (data.contains(NBT_USED_UNITS, CompoundTag.TAG_LONG)
                && data.contains(NBT_CAPACITY_UNITS, CompoundTag.TAG_LONG)) {
            JadeText.add(
                    tooltip,
                    Component.translatable(
                            "jade.gt6ce.crucible.fill",
                            gregtech.client.MaterialTooltips.displayUnits(data.getLong(NBT_USED_UNITS)),
                            formatCapacityUnits(data.getLong(NBT_CAPACITY_UNITS))));
        }
        if (data.getBoolean(NBT_WARNING)) {
            JadeText.add(
                    tooltip,
                    Component.translatable("jade.gt6ce.crucible.warning").withStyle(net.minecraft.ChatFormatting.RED));
        }
        if (data.getBoolean("gt_crucible_break_meltdown")) {
            JadeText.add(
                    tooltip,
                    Component.translatable("jade.gt6ce.crucible.break_meltdown")
                            .withStyle(net.minecraft.ChatFormatting.RED));
        }
        for (var entry : data.getList(NBT_CONTENT, net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            var material = gregtech.engine.material.GTMaterialRegistry.get(row.getString("material"));
            String phase =
                    temperature >= material.getBoilingPoint() ? "gas" : row.getBoolean("molten") ? "molten" : "solid";
            var line = Component.literal(gregtech.client.MaterialTooltips.displayUnits(row.getLong("amount")) + " ")
                    .append(gregtech.engine.material.MaterialPresentation.name(material))
                    .append(" (")
                    .append(JadeText.phase(phase))
                    .append(")");
            JadeText.add(tooltip, Component.translatable("jade.gt6ce.crucible.content", line));
        }
        for (var entry : data.getList(NBT_SOLIDS, net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            ItemStack solid = NbtCompat.readItem(
                    row.getCompound("item"), accessor.getLevel().registryAccess());
            int count = row.getInt("count");
            if (solid.isEmpty() || count <= 0) continue;
            var line = solid.getHoverName()
                    .copy()
                    .append(" ×" + count + " (")
                    .append(JadeText.phase("solid"))
                    .append(")");
            JadeText.add(tooltip, Component.translatable("jade.gt6ce.crucible.content", line));
        }
        if (data.contains(NBT_CACHE, CompoundTag.TAG_COMPOUND)) {
            ItemStack cache = NbtCompat.readItem(
                    data.getCompound(NBT_CACHE), accessor.getLevel().registryAccess());
            JadeText.add(
                    tooltip,
                    Component.translatable("jade.gt6ce.crucible.cache", cache.getHoverName(), cache.getCount()));
        }
    }

    private static String formatCapacityUnits(long capacityUnits) {
        if (capacityUnits < 0) return "?.???";
        if (capacityUnits % gregtech.api.material.GTValues.U == 0) {
            return Long.toString(capacityUnits / gregtech.api.material.GTValues.U);
        }
        return gregtech.client.MaterialTooltips.displayUnits(capacityUnits);
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }
}
