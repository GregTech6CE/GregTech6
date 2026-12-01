package gregtech.engine.inventory.menu;

import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.registry.GTMenuTypes;
import gregtech.engine.stack.StackCompat;
import gregtech.util.GTItemDrops;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.items.*;
*///?} else {
import net.minecraftforge.items.*;
//?}
import javax.annotation.Nullable;

/** AdvancedCraftingTable.png slot coordinates and server-driven result clicks. */
public final class AdvancedCraftingMenu extends AbstractContainerMenu {
    public static final int GRID_START = 22, GRID_END = 31, RESULT = 33, FLUSH = 34, STORE = 35, PLAYER_START = 36;
    // Older hosts accept only finite-fluid requests on the same optional packet channel.
    private static final int BLUEPRINT_TRANSFER = 1 << 6;
    private static final int TOOL_SHAPELESS_BLUEPRINT_TRANSFER = 1 << 7;
    private static final int TOOL_SHAPED_BLUEPRINT_TRANSFER = 1 << 8;
    private static final int TRANSFER_CAPABILITIES =
            BLUEPRINT_TRANSFER | TOOL_SHAPELESS_BLUEPRINT_TRANSFER | TOOL_SHAPED_BLUEPRINT_TRANSFER;
    @Nullable private final AdvancedCraftingTableBlockEntity table;
    private final ItemStackHandler inventory;
    // EMI uses the output's container address when issuing its instant-craft click. Keep the
    // virtual addresses equal to their menu addresses instead of silently clicking blueprint 0.
    private final SimpleContainer virtual = new SimpleContainer(36);
    private final DataSlot modes = DataSlot.standalone();

    public AdvancedCraftingMenu(int id, Inventory player) {
        this(id, player, null);
    }

    public AdvancedCraftingMenu(int id, Inventory player, @Nullable AdvancedCraftingTableBlockEntity table) {
        super(GTMenuTypes.ADVANCED_CRAFTING.get(), id);
        this.table = table;
        inventory = table == null ? new ItemStackHandler(71) : table.items();
        addSlot(new TableSlot(30, 135, 28) {

            @Override
            public boolean mayPlace(ItemStack stack) {
                return AdvancedCraftingTableBlockEntity.isBlueprint(stack);
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        for (int i = 0; i < 16; i++) addSlot(new TableSlot(i, 7 + (i % 4) * 18, 8 + (i / 4) * 18));
        for (int i = 0; i < 5; i++) addSlot(new TableSlot(16 + i, 80 + i * 18, 8));
        for (int i = 0; i < 9; i++) addSlot(new TableSlot(21 + i, 80 + (i % 3) * 18, 28 + (i / 3) * 18));
        addSlot(new TableSlot(33, 153, 28));
        addSlot(new TableSlot(34, 153, 64));
        for (int i = 0; i < 3; i++) {
            int x = i == 1 ? 153 : 135, y = i == 0 ? 64 : 46;
            addSlot(new Slot(virtual, RESULT + i, x, y) {

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }

                @Override
                public boolean mayPickup(Player p) {
                    return false;
                }
            });
        }
        for (int row = 0; row<3; row++) for (int col = 0; col<9; col++) addSlot(new Slot(player, 9 + row * 9 + col, 8 + col * 18, 84 + row * 18));
        for (int col = 0; col<9; col++) addSlot(new Slot(player, col, 8 + col * 18, 142));
        addDataSlot(modes);
        broadcastChanges();
    }
    private class TableSlot extends SlotItemHandler {
        TableSlot(int slot, int x, int y) {
            super(inventory, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return !hasItem() || super.mayPickup(player);
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            // A capacity query must not temporarily empty the grid and cancel flush mode.
            return Math.min(stack.getMaxStackSize(), getMaxStackSize());
        }

        @Override
        public void setChanged() {
            super.setChanged();
            if (table != null) table.inventoryChanged();
        }
    }

    /** Only real ingredient/storage slots are available to recipe viewers; never a ghost output. */
    public java.util.List<Slot> craftingSlots() {
        return java.util.List.copyOf(slots.subList(GRID_START, GRID_END));
    }

    public ItemStack blueprint() {
        return getSlot(0).getItem();
    }

    public java.util.List<Slot> transferInventorySlots() {
        var result = new java.util.ArrayList<Slot>(slots.subList(1, GRID_START));
        result.addAll(slots.subList(PLAYER_START, slots.size()));
        return result;
    }

    public java.util.List<Slot> transferInputSources() {
        var result = new java.util.ArrayList<Slot>(craftingSlots());
        result.addAll(transferInventorySlots());
        return result;
    }

    public void fillRecipe(ServerPlayer player, ResourceLocation id, int amount,
            AdvancedCraftingTransfer.Destination destination) {
        if (table == null || amount <= 0 || !stillValid(player)) return;
        var recipe = AdvancedCraftingTransfer.find(player.level(), id, blueprint());
        if (recipe == null) return;
        var placement = AdvancedCraftingTransfer.select(recipe, player.level(), player, this, amount).placement();
        if (placement == null) return;
        applyRecipeTransfer(id, placement, transferInputSources());
        if (destination != AdvancedCraftingTransfer.Destination.FILL)
            craft(player, destination == AdvancedCraftingTransfer.Destination.INVENTORY, true, amount, id);
        broadcastChanges();
    }

    private void applyRecipeTransfer(ResourceLocation id, AdvancedCraftingTransfer.Placement placement, List<Slot> sources) {
        var tableItems = projectedTableSlots(placement, sources);
        applyPlayerSlots(placement.sourcesAfter(), sources);
        table.applyRecipeTransfer(id, tableItems);
    }

    private static LinkedHashMap<Integer, ItemStack> projectedTableSlots(
            AdvancedCraftingTransfer.Placement placement, List<Slot> sources) {
        var tableItems = new LinkedHashMap<Integer, ItemStack>();
        for (int index = 0; index < sources.size(); index++) {
            var source = sources.get(index);
            var next = placement.sourcesAfter().get(index);
            if (source.index < PLAYER_START && !ItemStack.matches(source.getItem(), next))
                tableItems.put(source.getContainerSlot(), next);
        }
        return tableItems;
    }

    private static void applyPlayerSlots(List<ItemStack> after, List<Slot> sources) {
        for (int index = 0; index < sources.size(); index++) {
            var source = sources.get(index);
            var next = after.get(index);
            if (source.index >= PLAYER_START && !ItemStack.matches(source.getItem(), next))
                source.setByPlayer(next);
        }
    }

    public int modes() {
        return modes.get() & ~TRANSFER_CAPABILITIES;
    }

    public int transferCapabilities() {
        return modes.get() & TRANSFER_CAPABILITIES;
    }

    public boolean supportsBlueprintTransfer() {
        return (transferCapabilities() & BLUEPRINT_TRANSFER) != 0;
    }

    public boolean supportsTransfer(AdvancedCraftingTransfer.Recipe transfer) {
        if (transfer.requiresToolShapelessSupport())
            return (transferCapabilities() & TOOL_SHAPELESS_BLUEPRINT_TRANSFER) != 0;
        if (transfer.requiresToolShapedSupport())
            return (transferCapabilities() & TOOL_SHAPED_BLUEPRINT_TRANSFER) != 0;
        return supportsBlueprintTransfer() || AdvancedCraftingTransfer.usesFiniteIngredients(transfer.recipe());
    }

    @Override
    public boolean stillValid(Player player) {
        return table == null || table.usableBy(player);
    }

    @Override
    public void broadcastChanges() {
        if (table != null) {
            virtual.setItem(RESULT, table.preview());
            modes.set(table.modes() | TRANSFER_CAPABILITIES);
        }
        super.broadcastChanges();
    }

    @Override
    public void clicked(int slot, int button, ClickType click, Player player) {
        if (slot >= RESULT && slot <= STORE) {
            if (table == null || !stillValid(player)) return;
            if (slot == FLUSH) table.flushGrid();
            else if (slot == STORE) table.storeGrid();
            else if (click == ClickType.PICKUP || click == ClickType.QUICK_MOVE)
                craft(player, click == ClickType.QUICK_MOVE, button == 1,
                        click == ClickType.QUICK_MOVE || button == 1 ? Integer.MAX_VALUE : 1, null);
            broadcastChanges();
            return;
        }
        if (table != null && slot == 0 && click == ClickType.QUICK_MOVE && button == 0 && table.writeBlueprint()) {
            broadcastChanges();
            return;
        }
        super.clicked(slot, button, click, player);
        if (table != null) broadcastChanges();
    }

    private void craft(Player player, boolean toInventory, boolean multipleSlots, int amount,
            @Nullable ResourceLocation expectedRecipe) {
        ItemStack first = table.craftOutput(expectedRecipe);
        if (first.isEmpty()) return;
        int slots = toInventory && multipleSlots ? 36 : 1;
        int limit = Math.min(amount, slots * Math.max(1, first.getMaxStackSize() / first.getCount()));
        int destination = -1;
        for (int n = 0; n < limit; n++) {
            ItemStack output = table.craftOutput(expectedRecipe);
            if (output.isEmpty() && n > 0 && expectedRecipe != null) {
                destination = refillAndCraft(player, expectedRecipe, toInventory, first, destination);
                if (destination < 0) break;
                continue;
            }
            if (!ItemStack.matches(first, output)) break;
            if (toInventory) {
                if (destination < 0 || !fits(player.getInventory().getItem(destination), output)) {
                    if (destination >= 0 && !multipleSlots) break;
                    destination = inventoryDestination(player.getInventory(), output);
                }
                if (destination < 0) break;
            } else if (!fits(getCarried(), output)) break;
            ItemStack result = table.craftOne(player, expectedRecipe);
            if (result.isEmpty()) break;
            giveCraftedResult(player, toInventory, destination, result);
        }
    }

    private int refillAndCraft(Player player, ResourceLocation id, boolean toInventory, ItemStack output,
            int previousDestination) {
        var cursor = getCarried().copy();
        if (player.containerMenu != this || !stillValid(player) || !toInventory && !fits(cursor, output)) return -1;
        var recipe = AdvancedCraftingTransfer.find(player.level(), id, blueprint());
        if (recipe == null || !AdvancedCraftingTransfer.usesFiniteIngredients(recipe.recipe())) return -1;
        var sources = transferInputSources();
        var before = sources.stream().map(slot -> slot.getItem().copy()).toList();
        var placement = AdvancedCraftingTransfer.select(recipe, player.level(), player, this, 1).placement();
        if (placement == null) return -1;
        var after = placement.sourcesAfter();
        int destination = 0;
        if (toInventory) {
            int target = projectedDestination(sources, after, output, previousDestination);
            if (target < 0) return -1;
            destination = sources.get(target).getContainerSlot();
        }
        var result = table.craftRefilled(player, id, projectedTableSlots(placement, sources), output,
                () -> player.containerMenu == this && (toInventory || ItemStack.matches(cursor, getCarried()))
                        && unchanged(sources, before),
                () -> applyPlayerSlots(after, sources));
        if (result.isEmpty()) return -1;
        giveCraftedResult(player, toInventory, destination, result);
        return destination;
    }

    private void giveCraftedResult(Player player, boolean toInventory, int destination, ItemStack result) {
        // Crafting hooks can move existing stacks after the destination is selected.
        if (!toInventory && player.containerMenu == this && fits(getCarried(), result)) {
            setCarried(result.copyWithCount(result.getCount() + getCarried().getCount()));
            return;
        }
        var inventory = player.getInventory();
        if (!toInventory || !fits(inventory.getItem(destination), result))
            destination = inventoryDestination(inventory, result);
        if (destination < 0) {
            GTItemDrops.dropItemStack(player.level(), player.getX(), player.getY(), player.getZ(), result);
            return;
        }
        inventory.setItem(destination, result.copyWithCount(result.getCount() + inventory.getItem(destination).getCount()));
        inventory.setChanged();
    }

    private static int inventoryDestination(Inventory inventory, ItemStack output) {
        for (int slot = 0; slot < 36; slot++)
            if (fits(inventory.getItem(slot), output)) return slot;
        return -1;
    }

    private static boolean unchanged(List<Slot> sources, List<ItemStack> before) {
        for (int index = 0; index < sources.size(); index++)
            if (!ItemStack.matches(sources.get(index).getItem(), before.get(index))) return false;
        return true;
    }

    private static int projectedDestination(List<Slot> sources, List<ItemStack> after, ItemStack output,
            int previousDestination) {
        int first = -1;
        for (int index = 0; index < sources.size(); index++) {
            var source = sources.get(index);
            if (source.index < PLAYER_START || !fits(after.get(index), output)) continue;
            if (source.getContainerSlot() == previousDestination) return index;
            if (first < 0 || source.getContainerSlot() < sources.get(first).getContainerSlot()) {
                first = index;
            }
        }
        return first;
    }

    private static boolean fits(ItemStack held, ItemStack result) {
        return (held.isEmpty() || StackCompat.sameItem(held, result)) && held.getCount() + result.getCount() <= result.getMaxStackSize();
    }
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index<0 || index >= slots.size() || index >= RESULT && index <= STORE) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (index<PLAYER_START) {
            if (!moveItemStackTo(stack, PLAYER_START, slots.size(), true)) return ItemStack.EMPTY;
        }
        else if (!moveItemStackTo(stack, 1, 22, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }
}
