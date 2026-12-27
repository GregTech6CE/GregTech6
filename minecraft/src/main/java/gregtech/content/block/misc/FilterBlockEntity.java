package gregtech.content.block.misc;

import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.blockentity.CapabilityRelayBlockEntity;
import gregtech.content.logistics.FilterPolicy;
import gregtech.content.logistics.FilterRules;
import gregtech.content.logistics.LogisticsItemFilter;
import gregtech.content.logistics.LogisticsSemiFilteredItem;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidDisplayBinding;
import java.util.BitSet;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Ghost templates select cargo; front-side capability operations bypass template selection. */
public class FilterBlockEntity extends CapabilityRelayBlockEntity implements MenuProvider, LogisticsSemiFilteredItem {
    private static final String IGNORE_ITEM_DATA = "IgnoreItemData";
    private boolean blacklist;
    private final BitSet ignoreItemData = new BitSet(FilterPolicy.TEMPLATES);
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
        setTemplate(slot, stack, false);
    }

    private void setTemplate(int slot, ItemStack stack, boolean ignoreData) {
        if (!FilterPolicy.validSlot(slot)) return;
        ignoreItemData.set(slot, ignoreData && !stack.isEmpty());
        templates.setItem(slot, prefixMode() && slot != 0 ? ItemStack.EMPTY : stack.copyWithCount(1));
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
        boolean found = false;
        for (int slot = 0; slot < FilterPolicy.TEMPLATES && !found; slot++) {
            var template = templates.getItem(slot);
            var fluid =
                    level == null ? FluidAmount.EMPTY : FluidDisplayBinding.resolve(template, level.registryAccess());
            if (fluid.isEmpty()) fluid = StackCompat.fluidContained(template);
            found = !fluid.isEmpty() && fluid.fluid() == stack.fluid();
        }
        return FilterPolicy.allows(blacklist, found);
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
        tag.putBoolean("gt.blacklist", blacklist);
        var list = new ListTag();
        for (int slot = 0; slot < FilterPolicy.TEMPLATES; slot++) {
            var template = templates.getItem(slot);
            if (template.isEmpty()) continue;
            var entry = (CompoundTag) NbtCompat.saveItem(template, lookup);
            entry.putInt("Slot", slot);
            if (supportsItemMatchModes()) entry.putBoolean(IGNORE_ITEM_DATA, ignoreItemData.get(slot));
            list.add(entry);
        }
        tag.put("gt.filter_templates", list);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        blacklist = tag.getBoolean("gt.blacklist");
        ignoreItemData.clear();
        templates.clearContent();
        for (var row : tag.getList("gt.filter_templates", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) row;
            var template = NbtCompat.readItem(entry, lookup);
            if (prefixMode()) {
                if (!FilterRules.prefix(template).isEmpty()) {
                    setTemplate(0, template);
                    break;
                }
            } else {
                setTemplate(
                        entry.getInt("Slot"),
                        template,
                        supportsItemMatchModes() && readIgnoreItemData(entry, template));
            }
        }
    }

    private static boolean readIgnoreItemData(CompoundTag entry, ItemStack template) {
        if (entry.contains(IGNORE_ITEM_DATA)) return entry.getBoolean(IGNORE_ITEM_DATA);
        // Upgrading a pristine Forge tool can discard its zero-damage tag as a default component.
        // Preserve the original tag's effect on legacy matching even when the decoded patch is empty.
        return entry.getCompound("tag").isEmpty() && !StackData.hasAnyData(template);
    }
}
