package gregtech.content.block.misc;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.blockentity.CapabilityRelayBlockEntity;
import gregtech.content.cover.CoverDrops;
import gregtech.content.logistics.FilterPolicy;
import gregtech.content.logistics.FilterRules;
import gregtech.content.logistics.LogisticsItemFilter;
import gregtech.content.logistics.LogisticsSemiFilteredItem;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import java.util.BitSet;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Ghost templates select cargo; front-side capability operations bypass template selection. */
public class FilterBlockEntity extends CapabilityRelayBlockEntity
        implements MenuProvider, LogisticsSemiFilteredItem, CoverDrops.Machine {
    private static final String NBT_BLACKLIST = "gt.blacklist";
    private static final String NBT_TEMPLATES = "gt.filter_templates";
    private static final String IGNORE_ITEM_DATA = "IgnoreItemData";
    private static final String FLUID = "Fluid";
    private boolean blacklist;
    private final BitSet ignoreItemData = new BitSet(FilterPolicy.TEMPLATES);
    private final NonNullList<Fluid> fluids = NonNullList.withSize(FilterPolicy.TEMPLATES, Fluids.EMPTY);
    private final SimpleContainer templates = new SimpleContainer(FilterPolicy.TEMPLATES) {

        @Override
        public void setChanged() {
            super.setChanged();
            FilterBlockEntity.this.setChanged();
        }
    };

    public FilterBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.FILTER.get(), pos, state);
    }

    @Override
    public boolean keepsMachineItemField(String key) {
        return key.equals(NBT_BLACKLIST) || key.equals(NBT_TEMPLATES);
    }

    public SimpleContainer templates() {
        return templates;
    }

    public boolean blacklist() {
        return blacklist;
    }

    public void toggleMode() {
        blacklist = !blacklist;
        setChanged();
    }

    public void setTemplate(int slot, ItemStack stack) {
        if (!FilterPolicy.validSlot(slot)) return;
        var sample = stack.copyWithCount(1);
        if (supportsFluids() && !prefixMode()) {
            var fluid = sampleFluid(sample, level == null ? null : level.registryAccess());
            if (!supportsItems() && !sample.isEmpty() && fluid == Fluids.EMPTY) return;
            fluids.set(slot, fluid);
        }
        setItemTemplate(slot, sample, false);
    }

    private static Fluid sampleFluid(ItemStack sample, @Nullable HolderLookup.Provider lookup) {
        if (sample.isEmpty()) return Fluids.EMPTY;
        var stored = CreativeFluidTankData.read(sample, lookup);
        return stored.isEmpty() ? StackCompat.fluidContained(sample).fluid() : stored.fluid();
    }

    public Fluid fluidTemplate(int slot) {
        return fluids.get(slot);
    }

    private void setItemTemplate(int slot, ItemStack stack, boolean ignoreData) {
        if (!supportsItems() || prefixMode() && slot != 0) stack = ItemStack.EMPTY;
        ignoreItemData.set(slot, ignoreData && !stack.isEmpty());
        templates.setItem(slot, stack);
    }

    public boolean supportsItemMatchModes() {
        return supportsItems() && !prefixMode();
    }

    public boolean ignoresItemData(int slot) {
        return FilterPolicy.validSlot(slot) && ignoreItemData.get(slot);
    }

    public void toggleItemMatchMode(int slot) {
        if (!supportsItemMatchModes()
                || !FilterPolicy.validSlot(slot)
                || templates.getItem(slot).isEmpty()) return;
        ignoreItemData.flip(slot);
        setChanged();
    }

    public boolean prefixMode() {
        return kind().equals("oredict");
    }

    public void clearFilter() {
        blacklist = false;
        ignoreItemData.clear();
        fluids.clear();
        templates.clearContent();
        setChanged();
    }

    public String selectedPrefix() {
        return FilterRules.prefix(templates.getItem(0));
    }

    @Override
    public LogisticsItemFilter logisticsItemFilter() {
        if (blacklist || !supportsItems()) return null;
        if (prefixMode()) {
            String prefix = selectedPrefix();
            return prefix.isEmpty() ? null : LogisticsItemFilter.prefix(prefix);
        }
        return LogisticsItemFilter.items(templates, ignoreItemData);
    }

    private String kind() {
        return ((FilterBlock) getBlockState().getBlock()).filterType();
    }

    @Override
    protected boolean supportsItems() {
        return !kind().equals("fluids");
    }

    @Override
    public boolean supportsFluids() {
        return kind().equals("fluids") || kind().equals("items_fluids") || prefixMode();
    }

    @Override
    protected Target target(Direction side) {
        var front = getBlockState().getValue(FilterBlock.FACING);
        var exit = side == front ? FilterBlock.secondary(getBlockState()) : front;
        return new Target(worldPosition.relative(exit), exit.getOpposite());
    }

    @Override
    protected boolean permitsItem(Direction side, ItemStack stack) {
        return side == getBlockState().getValue(FilterBlock.FACING) || permitsItem(stack);
    }

    @Override
    protected boolean permitsFluid(Direction side, FluidAmount stack) {
        return side == getBlockState().getValue(FilterBlock.FACING) || permitsFluid(stack);
    }

    @Override
    public boolean permitsItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (prefixMode()) {
            var selected = selectedPrefix();
            return !selected.isEmpty() && FilterPolicy.allows(blacklist, selected.equals(FilterRules.prefix(stack)));
        }
        boolean found = false;
        for (int slot = 0; slot < FilterPolicy.TEMPLATES && !found; slot++)
            found = FilterRules.itemMatches(templates.getItem(slot), stack, ignoreItemData.get(slot));
        return FilterPolicy.allows(blacklist, found);
    }

    @Override
    public boolean permitsFluid(FluidAmount stack) {
        if (stack.isEmpty()) return false;
        if (prefixMode()) return true;
        return FilterPolicy.allows(blacklist, fluids.contains(stack.fluid()));
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new gregtech.engine.inventory.menu.FilterMenu(id, inventory, this);
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putBoolean(NBT_BLACKLIST, blacklist);
        var list = new ListTag();
        for (int slot = 0; slot < FilterPolicy.TEMPLATES; slot++) {
            var template = templates.getItem(slot);
            var fluid = fluids.get(slot);
            if (template.isEmpty() && fluid == Fluids.EMPTY) continue;
            var entry = template.isEmpty() ? new CompoundTag() : (CompoundTag) NbtCompat.saveItem(template, lookup);
            entry.putInt("Slot", slot);
            if (!template.isEmpty() && supportsItemMatchModes())
                entry.putBoolean(IGNORE_ITEM_DATA, ignoreItemData.get(slot));
            // Explicit empty identities keep item-only mixed slots from being sampled again on reload.
            if (supportsFluids() && !prefixMode())
                entry.putString(FLUID, Mc.fluidId(fluid).toString());
            list.add(entry);
        }
        tag.put(NBT_TEMPLATES, list);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        blacklist = tag.getBoolean(NBT_BLACKLIST);
        ignoreItemData.clear();
        fluids.clear();
        templates.clearContent();
        for (var row : tag.getList(NBT_TEMPLATES, Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) row;
            var template =
                    entry.contains("id") ? NbtCompat.readItem(entry, lookup).copyWithCount(1) : ItemStack.EMPTY;
            if (prefixMode()) {
                if (FilterRules.prefix(template).isEmpty()) continue;
                setItemTemplate(0, template, false);
                break;
            }
            int slot = entry.getInt("Slot");
            if (!FilterPolicy.validSlot(slot)) continue;
            if (supportsFluids()) fluids.set(slot, readFluidTemplate(entry, template, lookup));
            setItemTemplate(slot, template, supportsItemMatchModes() && readIgnoreItemData(entry, template));
        }
    }

    private static Fluid readFluidTemplate(
            CompoundTag entry, ItemStack template, @Nullable HolderLookup.Provider lookup) {
        // Legacy rows contained only the sampled container, even for fluid-only filters.
        if (!entry.contains(FLUID)) return sampleFluid(template, lookup);
        var id = ResourceLocation.tryParse(entry.getString(FLUID));
        return id == null ? Fluids.EMPTY : Mc.fluid(id);
    }

    private static boolean readIgnoreItemData(CompoundTag entry, ItemStack template) {
        if (entry.contains(IGNORE_ITEM_DATA)) return entry.getBoolean(IGNORE_ITEM_DATA);
        // Upgrading a pristine Forge tool can discard its zero-damage tag as a default component.
        // Preserve the original tag's effect on legacy matching even when the decoded patch is empty.
        return entry.getCompound("tag").isEmpty() && !StackData.hasAnyData(template);
    }
}
