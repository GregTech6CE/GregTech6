package gregtech.compat.jade;

import gregtech.api.material.GTMaterial;
import gregtech.content.blockentity.machine.MoldBasinBlockEntity;
import gregtech.content.blockentity.machine.MoldBlockEntity;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.machine.ITileEntityMold;
import gregtech.engine.machine.crucible.MoldShapes;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.stack.NbtCompat;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** Temperature, fluid/solid state, and content for molds and mold basins. */
public enum MoldJadeProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath("gt6ce", "mold");
    static final String NBT_MOLD_OUTPUT = "gt_mold_output";
    static final String NBT_MOLD_OUTPUTS = "gt_mold_outputs";
    private static final String NBT_TEMPERATURE = "gt_mold_temp";
    private static final String NBT_MATERIAL = "gt_mold_material";
    private static final String NBT_AMOUNT = "gt_mold_amount";
    private static final String NBT_STATE = "gt_mold_state";
    private static final String NBT_SOLID_OUTPUT = "gt_mold_solid_output";
    private static final String NBT_SOLID_OUTPUTS = "gt_mold_solid_outputs";
    private static final String NBT_MAX_TEMP = "gt_mold_max_temp";
    private static final String NBT_ENTRY_KEY = "key";
    private static final String NBT_ENTRY_FALLBACK = "fallback";
    private static final String NBT_ENTRY_COUNT = "count";

    @Override
    public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
        ITileEntityMold mold;
        long maxTemp;
        boolean solidified = false;
        if (accessor.getBlockEntity() instanceof MoldBlockEntity be) {
            mold = be;
            maxTemp = be.spec().meltDownTemperatureK();
            tag.putLong(NBT_TEMPERATURE, be.getTemperature());
            solidified = be.isContentSolidified();
        } else if (accessor.getBlockEntity() instanceof MoldBasinBlockEntity be) {
            mold = be;
            maxTemp = be.spec().meltDownTemperatureK();
            tag.putLong(NBT_TEMPERATURE, be.getTemperature());
        } else {
            return;
        }

        tag.putLong(NBT_MAX_TEMP, maxTemp);

        GTMaterial material = mold.getMoldContentMaterial();
        long amount = mold.getMoldContentAmount();
        if (material != null && material.isValid() && amount > 0) {
            tag.putString(NBT_MATERIAL, material.getDisplayNameFallback());
            tag.putString(NBT_MATERIAL + "_key", material.getTranslationKey());
            tag.putLong(NBT_AMOUNT, amount);
            String state;
            if (solidified) {
                state = "solidified";
            } else if (getTemperature(accessor) >= material.getBoilingPoint()) {
                state = "gas";
            } else if (getTemperature(accessor) >= material.getMeltingPoint()) {
                state = "molten";
            } else {
                state = "solid";
            }
            tag.putString(NBT_STATE, state);
        }

        List<ItemStack> solidOutputs = List.of();
        if (accessor.getBlockEntity() instanceof MoldBlockEntity be) {
            solidOutputs = be.getSolidOutputs();
            MoldShapes.CastingPlan plan = be.getCastingPlan();
            if (!plan.isEmpty()) {
                tag.put(NBT_MOLD_OUTPUTS, writeMoldOutputs(plan));
            }
        } else if (accessor.getBlockEntity() instanceof MoldBasinBlockEntity be) {
            ItemStack solid = be.getSolidOutput();
            if (!solid.isEmpty()) {
                solidOutputs = List.of(solid);
            }
        }
        if (!solidOutputs.isEmpty()) {
            HolderLookup.Provider lookup =
                    accessor.getLevel() == null ? null : accessor.getLevel().registryAccess();
            ListTag serialized = new ListTag();
            for (ItemStack stack : solidOutputs) {
                if (!stack.isEmpty() && NbtCompat.saveItem(stack, lookup) instanceof CompoundTag saved) {
                    serialized.add(saved);
                }
            }
            if (!serialized.isEmpty()) {
                tag.put(NBT_SOLID_OUTPUTS, serialized);
            }
        }
    }

    static ListTag writeMoldOutputs(MoldShapes.CastingPlan plan) {
        ListTag list = new ListTag();
        for (MoldShapes.Entry entry : plan.outputs()) {
            MoldShapes.Recipe recipe = entry.recipe();
            CompoundTag item = new CompoundTag();
            if (recipe.blockSolid()) {
                item.putString(NBT_ENTRY_FALLBACK, BlockMaterialPrefix.blockSolid.getDisplayName());
                item.putString(NBT_ENTRY_KEY, "itemGroup.gt6ce." + BlockMaterialPrefix.blockSolid.getRegistryName());
            } else {
                MaterialPrefix mp = recipe.itemPrefix();
                item.putString(NBT_ENTRY_FALLBACK, mp.getDisplayName());
                // The pinned original billet tab is English even in its Chinese language file.
                item.putString(
                        NBT_ENTRY_KEY,
                        mp == MaterialPrefix.billet
                                ? "jade.gt6ce.mold.shape.billet"
                                : "itemGroup.gt6ce." + mp.getRegistryName());
            }
            item.putInt(NBT_ENTRY_COUNT, entry.count());
            list.add(item);
        }
        return list;
    }

    static Component formatMoldOutputs(CompoundTag data) {
        if (data.contains(NBT_MOLD_OUTPUTS, Tag.TAG_LIST)) {
            ListTag list = data.getList(NBT_MOLD_OUTPUTS, Tag.TAG_COMPOUND);
            if (!list.isEmpty()) {
                MutableComponent outputs = Component.empty();
                for (int i = 0; i < list.size(); i++) {
                    if (i > 0) {
                        outputs.append(" + ");
                    }
                    CompoundTag entry = list.getCompound(i);
                    int count = entry.getInt(NBT_ENTRY_COUNT);
                    if (count > 1) {
                        outputs.append(count + "× ");
                    }
                    outputs.append(JadeText.translated(entry, NBT_ENTRY_KEY, NBT_ENTRY_FALLBACK));
                }
                return Component.translatable("jade.gt6ce.mold.output", outputs);
            }
        }
        if (data.contains(NBT_MOLD_OUTPUT, Tag.TAG_STRING)) {
            return Component.translatable(
                    "jade.gt6ce.mold.output", JadeText.translated(data, NBT_MOLD_OUTPUT + "_key", NBT_MOLD_OUTPUT));
        }
        return null;
    }

    private static long getTemperature(BlockAccessor accessor) {
        if (accessor.getBlockEntity() instanceof MoldBlockEntity be) return be.getTemperature();
        if (accessor.getBlockEntity() instanceof MoldBasinBlockEntity be) return be.getTemperature();
        return 0;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        CompoundTag data = accessor.getServerData();
        if (!data.contains(NBT_TEMPERATURE, Tag.TAG_LONG)) {
            return;
        }
        JadeText.add(
                tooltip,
                Component.translatable(
                        "jade.gt6ce.mold.temperature", data.getLong(NBT_TEMPERATURE), data.getLong(NBT_MAX_TEMP)));

        if (data.contains(NBT_MATERIAL)) {
            String state = data.getString(NBT_STATE);
            var content = Component.literal(
                            gregtech.client.MaterialTooltips.displayUnits(data.getLong(NBT_AMOUNT)) + " ")
                    .append(JadeText.translated(data, NBT_MATERIAL + "_key", NBT_MATERIAL))
                    .append(" (")
                    .append(JadeText.phase(state.equals("solidified") ? "solid" : state))
                    .append(")");
            JadeText.detail(tooltip, "jade.gt6ce.crucible.content", content);
        }

        appendSolidOutputLines(data, accessor, tooltip);

        Component moldOutput = formatMoldOutputs(data);
        if (moldOutput != null) {
            JadeText.add(tooltip, moldOutput);
        }
    }

    private static void appendSolidOutputLines(CompoundTag data, BlockAccessor accessor, ITooltip tooltip) {
        if (data.contains(NBT_SOLID_OUTPUTS, Tag.TAG_LIST)) {
            HolderLookup.Provider lookup =
                    accessor.getLevel() == null ? null : accessor.getLevel().registryAccess();
            ListTag list = data.getList(NBT_SOLID_OUTPUTS, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                appendSolidOutputLine(NbtCompat.readItem(list.getCompound(i), lookup), tooltip);
            }
        } else if (data.contains(NBT_SOLID_OUTPUT, Tag.TAG_COMPOUND)) {
            HolderLookup.Provider lookup =
                    accessor.getLevel() == null ? null : accessor.getLevel().registryAccess();
            appendSolidOutputLine(NbtCompat.readItem(data.getCompound(NBT_SOLID_OUTPUT), lookup), tooltip);
        }
    }

    private static void appendSolidOutputLine(ItemStack output, ITooltip tooltip) {
        if (!output.isEmpty()) {
            JadeText.add(
                    tooltip,
                    Component.translatable("jade.gt6ce.mold.solid_output", output.getHoverName(), output.getCount()));
        }
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }
}
