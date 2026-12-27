package gregtech.content.blockentity.misc;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.content.food.SandwichIngredients;
import gregtech.content.food.SandwichNutrition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTSandwich;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The sixteen GT6 sandwich layer slots. An occupied slot marks the layer's bottom pixel.
 *
 * <p>The remaining version branches are the public static item helpers' signatures: 1.21 carries a
 * registry lookup, 1.20.1 does not. Stack encoding itself goes through {@link NbtCompat}.
 * The layer logic is shared.</p>
 */
public final class SandwichBlockEntity extends CoveredBlockEntity {
    public static final int SLOTS = gregtech.content.food.SandwichRules.SLOTS;
    private final ItemStack[] ingredients = new ItemStack[SLOTS];
    private boolean redstone;
    private boolean dropped;

    public SandwichBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.SANDWICH_BLOCK.get(), pos, state);
        Arrays.fill(ingredients, ItemStack.EMPTY);
        seedDefault();
    }

    private static ItemStack gt(String id) {
        Item item = Mc.item(Mc.gregtechId(id));
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    private void seedDefault() {
        // GT6 MultiTileEntitySandwich.readFromNBT2: the bare sandwich block is a sample sandwich.
        ingredients[0] = gt("toast");
        ingredients[2] = gt("cooked_meat_bar");
        ingredients[4] = gt("cucumber_slice");
        ingredients[5] = gt("cheese_slice");
        ingredients[6] = gt("onion_slice");
        ingredients[7] = gt("tomato_ketchup");
        ingredients[8] = gt("tomato_slice");
        ingredients[9] = gt("mayo");
        ingredients[10] = gt("pickle_slice");
        ingredients[11] = gt("toast");
    }

    /** GT_Proxy's initial batch: this path never seeds the creative sample layers. */
    public void seedBase(ItemStack base) {
        Arrays.fill(ingredients, ItemStack.EMPTY);
        ingredients[0] = base.copy();
        redstone = false;
        dropped = false;
        changed();
    }

    /** One placed sandwich item is one serving, even when old item metadata stored batch counts. */
    public void normalizePlacedItem() {
        for (int i = 0; i < SLOTS; i++) if (!ingredients[i].isEmpty()) ingredients[i].setCount(1);
        changed();
    }

    /** Applies item-carried sandwich layers on the client placement frame before server sync arrives. */
    public void previewClientContents(ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        if (level == null || !level.isClientSide) return;
        CompoundTag data = BlockEntityData.read(stack);
        if (data == null || (!data.contains("Ingredients", Tag.TAG_LIST) && !data.contains("Redstone"))) return;
        loadData(data, lookup);
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    public ItemStack ingredient(int slot) {
        return slot < 0 || slot >= SLOTS ? ItemStack.EMPTY : ingredients[slot].copy();
    }

    public int layerId(int slot) {
        var layer = slot < 0 || slot >= SLOTS ? null : SandwichIngredients.forItem(ingredients[slot]);
        return layer == null ? 255 : layer.id();
    }

    public int sizePixels() {
        int size = 1;
        for (int slot = 0; slot < SLOTS; slot++) {
            var layer = SandwichIngredients.forItem(ingredients[slot]);
            if (layer != null) size = Math.max(size, Math.min(16, slot + layer.thickness()));
        }
        return size;
    }

    public int comparatorSignal() {
        return sizePixels() - 1;
    }

    public int redstoneSignal() {
        return redstone ? comparatorSignal() : 0;
    }

    public boolean redstoneEnabled() {
        return redstone;
    }

    public ItemStack topIngredient() {
        for (int i = SLOTS - 1; i >= 0; i--) if (!ingredients[i].isEmpty()) return ingredients[i].copy();
        return ItemStack.EMPTY;
    }

    public int baseQuantity() {
        return ingredients[0].isEmpty() ? 1 : ingredients[0].getCount();
    }

    /** Returns the amount consumed, or zero if GT6 would reject this ingredient. */
    public int addIngredient(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        var top = topIngredient();
        if (!top.isEmpty() && StackCompat.sameItem(top, stack)) return 0;
        int amount = baseQuantity();
        ItemStack remainder = stack.getCraftingRemainingItem();
        if (!remainder.isEmpty()
                && (remainder.is(Items.GLASS_BOTTLE)
                        || Mc.itemId(remainder.getItem()).equals(Mc.gregtechId("bottle_empty"))))
            amount = gregtech.content.food.SandwichRules.containerQuantity(amount, true);
        if (stack.getCount() < amount) return 0;
        if (!redstone && SandwichIngredients.isRedstone(stack)) {
            redstone = true;
            changed();
            return amount;
        }
        int slot = sizePixels();
        var layer = SandwichIngredients.forItem(stack);
        if (slot >= SLOTS || layer == null || slot + layer.thickness() > SLOTS || !ingredients[slot].isEmpty())
            return 0;
        ingredients[slot] = stack.copyWithCount(amount);
        changed();
        return amount;
    }

    /** The block item can be eaten. GT6 adds every layer's food value, plus 0.5 saturation. */
    public int totalFood() {
        return totalFood(ingredients);
    }

    public float totalSaturation() {
        return totalSaturation(ingredients);
    }

    private static int totalFood(ItemStack[] stacks) {
        int food = 0;
        for (ItemStack stack : stacks)
            if (!stack.isEmpty()) {
                food += SandwichNutrition.food(stack);
            }
        return food;
    }

    private static float totalSaturation(ItemStack[] stacks) {
        float saturation = 0;
        for (ItemStack stack : stacks)
            if (!stack.isEmpty()) {
                saturation = Math.max(saturation, SandwichNutrition.saturation(stack));
            }
        return gregtech.content.food.SandwichRules.saturation(saturation);
    }

    public static int itemFood(ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        return totalFood(readItemIngredients(stack, lookup));
    }

    public static float itemSaturation(ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        return totalSaturation(readItemIngredients(stack, lookup));
    }

    public static ItemStack[] readItemIngredients(ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        ItemStack[] result = new ItemStack[SLOTS];
        Arrays.fill(result, ItemStack.EMPTY);
        CompoundTag be = gregtech.bridge.stack.BlockEntityData.read(stack);
        if (be != null && be.contains("Ingredients", Tag.TAG_LIST)) readIngredients(be, result, lookup);
        else {
            result[0] = gt("toast");
            result[2] = gt("cooked_meat_bar");
            result[4] = gt("cucumber_slice");
            result[5] = gt("cheese_slice");
            result[6] = gt("onion_slice");
            result[7] = gt("tomato_ketchup");
            result[8] = gt("tomato_slice");
            result[9] = gt("mayo");
            result[10] = gt("pickle_slice");
            result[11] = gt("toast");
        }
        return result;
    }

    private static void readIngredients(CompoundTag tag, ItemStack[] output, @Nullable HolderLookup.Provider lookup) {
        Arrays.fill(output, ItemStack.EMPTY);
        ListTag list = tag.getList("Ingredients", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag row = list.getCompound(i);
            int slot = row.getByte("Slot") & 255;
            if (slot < SLOTS) output[slot] = NbtCompat.readItem(row.getCompound("Stack"), lookup);
        }
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    /** Makes GT6's single ingredient drop when possible, otherwise its preserved sandwich item. */
    public ItemStack dropItem() {
        int occupied = 0;
        ItemStack only = ItemStack.EMPTY;
        for (ItemStack stack : ingredients)
            if (!stack.isEmpty()) {
                occupied++;
                only = stack;
            }
        if (occupied == 1 && only.getCraftingRemainingItem().isEmpty()) return only.copy();
        return sandwichItem(baseQuantity());
    }

    /** Original writeItemNBT stores each ingredient at count one; outer stack carries the batch. */
    public ItemStack sandwichItem(int count) {
        ItemStack result = new ItemStack(GTSandwich.SANDWICH_BLOCK.get().asItem(), count);
        CompoundTag tag = new CompoundTag();
        writeFields(
                tag,
                true,
                gregtech.bridge.stack.RegistryContext.orCurrent(level == null ? null : level.registryAccess()));
        gregtech.bridge.stack.BlockEntityData.write(result, tag, "gt6ce:sandwich_block");
        return result;
    }

    public ItemStack consumeDrop() {
        if (dropped) return ItemStack.EMPTY;
        dropped = true;
        return dropItem();
    }

    public List<ItemStack> contents() {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack stack : ingredients) if (!stack.isEmpty()) out.add(stack.copy());
        return out;
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        if (tag.contains("Ingredients", Tag.TAG_LIST)) readIngredients(tag, ingredients, lookup);
        redstone = tag.getBoolean("Redstone");
        dropped = false;
    }

    private void writeFields(CompoundTag tag, boolean item, @Nullable HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (int i = 0; i < SLOTS; i++)
            if (!ingredients[i].isEmpty()) {
                CompoundTag row = new CompoundTag();
                row.putByte("Slot", (byte) i);
                row.put("Stack", NbtCompat.saveItem(item ? ingredients[i].copyWithCount(1) : ingredients[i], lookup));
                list.add(row);
            }
        tag.put("Ingredients", list);
        tag.putBoolean("Redstone", redstone);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        writeFields(tag, false, lookup);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeWithoutMetadata(tag, lookup);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
