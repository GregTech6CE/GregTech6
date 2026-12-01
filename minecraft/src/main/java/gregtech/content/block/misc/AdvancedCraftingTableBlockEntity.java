package gregtech.content.block.misc;

import gregtech.content.blockentity.GTBlockEntity;
import gregtech.content.data.CraftingBlueprintData;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.menu.HopperContainerMenu;
import gregtech.engine.stack.StackCompat;
import gregtech.engine.stack.NbtCompat;
import gregtech.platform.LoaderHooks;
import gregtech.platform.Mc;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {

/*import net.neoforged.neoforge.items.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
*///?} else {
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.*;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
//?}
import javax.annotation.Nullable;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

/** GT6 Advanced Crafting Table: 71 addressed slots, ordinary grid and two independent stores.
 * Slot layout and consumption order follow MultiTileEntityAdvancedCraftingTable (LGPL-3.0-or-later).
 */
public class AdvancedCraftingTableBlockEntity extends GTBlockEntity implements BlockContents {
    public static final int SIZE = gregtech.content.storage.AdvancedCraftingRules.SIZE;
    public static final int[] INPUTS = gregtech.content.storage.AdvancedCraftingRules.inputs();
    public static final int[] STORAGE = gregtech.content.storage.AdvancedCraftingRules.storage();
    private boolean blocked16, blocked36, filter16, filter36, flush, loading, capsValid = true;
    private static final String RECOVERED_FLUIDS = "gt.crafting.refunds";
    private final List<FluidTank> recoveredFluids = new ArrayList<>();

//? if >=1.21.1 {
//?} else {
    private LazyOptional<IItemHandler> itemCap = LazyOptional.empty();
//?}
    private long revision;
    private long cachedRevision = -1;
    private long cachedTick = Long.MIN_VALUE;
    private RecipeManager cachedManager;
    private long cachedRecipeGeneration = -1;
    private ResourceLocation lastRecipeId;
    private Object cachedRecipeIdentity;
    private Plan cachedPlan;
    private ItemStack cachedPreview = ItemStack.EMPTY;
    private final ItemStackHandler inventory = new ItemStackHandler(SIZE) {

        @Override
        protected void onContentsChanged(int slot) {
            if (!loading) inventoryChanged();
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot == 30 ? 1 : 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot != 31 && slot != 32 && (slot != 30 || isBlueprint(stack));
        }
    };

    public AdvancedCraftingTableBlockEntity(BlockPos pos, BlockState state) {
        this(gregtech.content.registry.GTBlockEntities.ADVANCED_CRAFTING_TABLE.get(), pos, state);
    }

    protected AdvancedCraftingTableBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public ItemStackHandler items() {
        return inventory;
    }

    public void inventoryChanged() {
        revision++;
        setChanged();
        if (flush && IntStream.range(21, 30).allMatch(i -> inventory.getStackInSlot(i).isEmpty())) {
            flush = false;
            resetCapabilities();
        }
        if (level != null && !level.isClientSide) level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    public boolean charging() {
        return false;
    }

    public int modes() {
        return (blocked16 ? 1 : 0)|(blocked36 ? 2 : 0)|(filter16 ? 4 : 0)|(filter36 ? 8 : 0)|(flush ? 16 : 0)|(charging() ? 32 : 0);
    }

    public void toggleMode(boolean upper, boolean filter) {
        if (filter) {
            if (upper) filter16 = !filter16;
            else filter36 = !filter36;
        }
        else {
            if (upper) blocked16 = !blocked16;
            else blocked36 = !blocked36;
        }
        resetCapabilities();
        inventoryChanged();
    }

    public void flushGrid() {
        flush = true;
        resetCapabilities();
        inventoryChanged();
    }

    public void storeGrid() {
        for (int i = 21; i < 30; i++) {
            ItemStack rest = inventory.getStackInSlot(i).copy();
            for (int slot : STORAGE) if (StackCompat.sameItem(rest, inventory.getStackInSlot(slot))) rest = inventory.insertItem(slot, rest,
                    false);
            for (int slot : STORAGE) if (inventory.getStackInSlot(slot).isEmpty()) rest = inventory.insertItem(slot, rest, false);
            inventory.setStackInSlot(i, rest);
        }
        inventoryChanged();
    }

    public static boolean isBlueprint(ItemStack stack) {
        var id = Mc.itemId(stack.getItem());
        return id != null && id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE) && (id.getPath().equals("empty_blueprint") || id.getPath().equals("blueprint"));
    }

    public boolean writeBlueprint() {
        ItemStack blank = inventory.getStackInSlot(30);
        var id = Mc.itemId(blank.getItem());
        if (id == null || !id.toString().equals("gt6ce:empty_blueprint")) return false;
        ItemStack written = new ItemStack(java.util.Objects.requireNonNull(Mc.item(Mc.gregtechId("blueprint"))));
        ItemStack[] pattern = new ItemStack[9];
        for (int i = 0; i < pattern.length; i++) pattern[i] = inventory.getStackInSlot(i + 21).copyWithCount(1);
        CraftingBlueprintData.writeItem(level, written, pattern);
        ItemStack result = preview();
        if (!result.isEmpty()) Mc.setCustomName(written, result.getHoverName());
        inventory.setStackInSlot(30, written);
        return true;
    }

    private static CraftingContainer grid(ItemStack[] stacks) {
        var menu = new AbstractContainerMenu(null, 0) {

            public boolean stillValid(Player player) {
                return false;
            }

            public ItemStack quickMoveStack(Player player, int slot) {
                return ItemStack.EMPTY;
            }
        };
        var grid = new TransientCraftingContainer(menu, 3, 3);
        for (int i = 0; i < 9; i++) grid.setItem(i, stacks[i].copy());
        return grid;
    }

    /** Ordinary inputs use exact tags; GT tools additionally require matching heads and usable state. */
    static boolean same(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty() || a.getItem() != b.getItem()) return false;
        if (a.getItem() instanceof gregtech.content.item.GTToolItem) return gregtech.engine.tool.GTToolHelper.isUsable(a)
                && gregtech.engine.tool.GTToolHelper.isUsable(b)
                && gregtech.engine.tool.GTToolHelper.getHead(a) == gregtech.engine.tool.GTToolHelper.getHead(b);
        return StackCompat.sameItem(a, b);
    }

    private static int source(ItemStack[] state, ItemStack wanted, int gridSlot) {
        return gregtech.content.storage.AdvancedCraftingRules.source(i -> same(state[i], wanted), i -> state[i].getCount(), gridSlot);
    }
//? if >=1.21.1 {
    /*private record Plan(ItemStack[] after, ItemStack output, RecipeHolder<CraftingRecipe> recipe, CraftingContainer grid, ConnectedCraftingInputs connected) {
    }
*///?} else {
    private record Plan(ItemStack[] after, ItemStack output, CraftingRecipe recipe, CraftingContainer grid, ConnectedCraftingInputs connected) {
    }
//?}
    private Plan plan() {
        if (level == null || level.isClientSide) return null;
        RecipeManager manager = level.getRecipeManager();
        long generation = gregtech.content.recipe.AdvancedCraftingRecipeReload.generation();
        Object identity = lastRecipeId == null ? null : manager.byKey(lastRecipeId).orElse(null);
        if (cachedRevision == revision && cachedManager == manager && cachedRecipeGeneration == generation
                && cachedRecipeIdentity == identity && cachedTick == level.getGameTime()) return cachedPlan;
        cachedTick = level.getGameTime();
        cachedRevision = revision;
        cachedManager = manager;
        cachedRecipeGeneration = generation;
        cachedRecipeIdentity = identity;
        cachedPlan = null;
        cachedPreview = ItemStack.EMPTY;
        return cachedPlan = buildPlan(inventory::getStackInSlot, lastRecipeId, true);
    }

    private Plan buildPlan(IntFunction<ItemStack> slots, @Nullable ResourceLocation preferredRecipe, boolean updatePreview) {
        var manager = level.getRecipeManager();
        var blueprint = CraftingBlueprintData.readItem(level, slots.apply(30));
        var pattern = CraftingBlueprintData.worktablePattern(blueprint, slot -> slots.apply(21 + slot));
        ItemStack[] after = new ItemStack[SIZE], used = new ItemStack[9];
        var connected = connectedInputs();
        int[] sources = new int[9];
        Arrays.fill(sources, -1);
//? if >=1.21.1 {
        /*CraftingContainer template = grid(pattern);
        var displayed = manager.getRecipeFor(RecipeType.CRAFTING, template.asCraftInput(), level, preferredRecipe).orElse(null);
        if (displayed == null) return null;
        if (updatePreview) {
            lastRecipeId = displayed.id();
            cachedRecipeIdentity = displayed;
            cachedPreview = displayed.value().assemble(template.asCraftInput(), level.registryAccess()).copy();
        }
*///?} else {
        CraftingContainer template = grid(pattern);
        var displayed = manager.getRecipeFor(RecipeType.CRAFTING, template, level,
                preferredRecipe).map(com.mojang.datafixers.util.Pair::getSecond).orElse(null);
        if (displayed == null) return null;
        if (updatePreview) {
            lastRecipeId = displayed.getId();
            cachedRecipeIdentity = displayed;
            cachedPreview = displayed.assemble(template, level.registryAccess()).copy();
        }
//?}
        for (int i = 0; i < SIZE; i++) after[i] = slots.apply(i).copy();
        for (int i = 0; i < 9; i++) {
            used[i] = ItemStack.EMPTY;
            if (pattern[i].isEmpty()) continue;
            used[i] = connected.take(pattern[i]);
            if (!used[i].isEmpty()) continue;
            int slot = source(after, pattern[i], 21 + i);
            if (slot < 0) return null;
            sources[i] = slot;
            used[i] = after[slot].copyWithCount(1);
            after[slot].shrink(1);
        }
//? if >=1.21.1 {
        /*CraftingContainer grid = grid(used);
        var positioned = grid.asPositionedCraftInput();
        var input = positioned.input();
        var recipe = displayed.value().matches(input, level) ? displayed
                : manager.getRecipeFor(RecipeType.CRAFTING, input, level, displayed.id()).orElse(null);
*///?} else {
        CraftingContainer grid = grid(used);
        var recipe = displayed.matches(grid, level) ? displayed
                : manager.getRecipeFor(RecipeType.CRAFTING, grid, level, displayed.getId())
                        .map(com.mojang.datafixers.util.Pair::getSecond).orElse(null);
//?}
        if (recipe == null) return null;
//? if >=1.21.1 {
        /*ItemStack result = recipe.value().assemble(input, level.registryAccess());
        if (result.isEmpty()) return null;
        // NeoForge recipes return one remainder per cropped input cell, not per table cell.
        // Vanilla ResultSlot uses the same positioned offset when returning buckets/tools.
        var croppedRemains = recipe.value().getRemainingItems(input);
        var remains = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int y = 0; y < input.height(); y++) for (int x = 0; x < input.width(); x++)
            remains.set(x + positioned.left() + (y + positioned.top()) * 3, croppedRemains.get(x + y * input.width()));
*///?} else {
        ItemStack result = recipe.assemble(grid, level.registryAccess());
        if (result.isEmpty()) return null;
        var remains = recipe.getRemainingItems(grid);
//?}
        for (int i = 0; i < 9; i++) if (gregtech.content.recipe.CraftingTools.infinite(used[i]))
            remains.set(i, used[i].copyWithCount(1));
        for (int i = 0; i < 9; i++) if (!remains.get(i).isEmpty()) {
            ItemStack rest = remains.get(i).copy();
            int original = sources[i];
            if (original >= 0 && connected.refill(used[i], rest)) rest = used[i].copyWithCount(1);
            if (original >= 0) rest = put(after, original, rest);
            for (int slot : INPUTS) rest = put(after, slot, rest);
            // Never destroy a bucket/tool when all destinations are full. No source mutation on failure.
            if (!rest.isEmpty()) return null;
        }
        return new Plan(after, result, recipe, grid, connected);
    }

    private static ItemStack put(ItemStack[] state, int slot, ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack there = state[slot];
        if (!there.isEmpty() && !StackCompat.sameItem(there, stack)) return stack;
        int n = Math.min(stack.getCount(), Math.min(64, stack.getMaxStackSize()) - there.getCount());
        if (n <= 0) return stack;
        state[slot] = stack.copyWithCount(there.getCount() + n);
        return stack.copyWithCount(stack.getCount() - n);
    }

    public ItemStack preview() {
        plan();
        return cachedPreview.copy();
    }

    ConnectedCraftingInputs connectedInputs() {
        return new ConnectedCraftingInputs(level, worldPosition, recoveredFluids);
    }

    public ItemStack craftOutput() {
        return craftOutput(null);
    }

    public ItemStack craftOutput(@Nullable ResourceLocation expectedRecipe) {
        Plan plan = plan();
        return isExpectedRecipe(plan, expectedRecipe) ? plan.output.copy() : ItemStack.EMPTY;
    }

    public void applyRecipeTransfer(ResourceLocation recipe, Map<Integer, ItemStack> slots) {
        loading = true;
        try {
            slots.forEach(inventory::setStackInSlot);
        } finally {
            loading = false;
        }
        lastRecipeId = recipe;
        inventoryChanged();
    }

    private static boolean isExpectedRecipe(@Nullable Plan planned, @Nullable ResourceLocation recipe) {
        if (planned == null) return false;
        if (recipe == null) return true;
//? if >=1.21.1 {
        /*return recipe.equals(planned.recipe().id());
*///?} else {
        return recipe.equals(planned.recipe().getId());
//?}
    }

    public ItemStack craftOne(Player player) {
        return craftOne(player, null);
    }

    public ItemStack craftOne(Player player, @Nullable ResourceLocation expectedRecipe) {
        // Neighbours can change without changing this inventory, even within the current tick.
        cachedRevision = -1;
        Plan plan = plan();
        if (!isExpectedRecipe(plan, expectedRecipe)) return ItemStack.EMPTY;
        long before = revision;
        return commitCraft(player, plan, () -> revision == before && !isRemoved(), null);
    }

    /** Executes a craft against proposed slots, applying the placement together with the craft. */
    public ItemStack craftRefilled(Player player, ResourceLocation recipeId, Map<Integer, ItemStack> slots,
            ItemStack expectedOutput, BooleanSupplier canCommit, Runnable applyPlayerSlots) {
        if (!usableBy(player) || level.isClientSide) return ItemStack.EMPTY;
        long before = revision;
        var plan = buildPlan(slot -> slots.getOrDefault(slot, inventory.getStackInSlot(slot)), recipeId, false);
        BooleanSupplier unchanged = () -> revision == before && usableBy(player) && canCommit.getAsBoolean();
        if (!isExpectedRecipe(plan, recipeId) || !ItemStack.matches(plan.output, expectedOutput)
                || !unchanged.getAsBoolean()) return ItemStack.EMPTY;
        return commitCraft(player, plan, unchanged, () -> {
            lastRecipeId = recipeId;
            applyPlayerSlots.run();
        });
    }

    private ItemStack commitCraft(Player player, Plan plan, BooleanSupplier unchanged, @Nullable Runnable applyPlayerSlots) {
        boolean committed = plan.connected.commit(unchanged, this::recoverItem, this::recoverFluid);
        recoveredFluids.removeIf(FluidTank::isEmpty);
        cachedRevision = -1;
        if (!committed) return ItemStack.EMPTY;
        loading = true;
        try {
            for (int i = 0; i < SIZE; i++) inventory.setStackInSlot(i, plan.after[i].copy());
        } finally {
            loading = false;
        }
        if (applyPlayerSlots != null) applyPlayerSlots.run();
        inventoryChanged();
        ItemStack result = plan.output.copy();
        result.onCraftedBy(level, player, result.getCount());
        LoaderHooks.firePlayerCraftingEvent(player, result.copy(), plan.grid);
        if (player instanceof net.minecraft.server.level.ServerPlayer sp) sp.awardRecipes(java.util.List.of(plan.recipe));
        return result;
    }

    public boolean usableBy(Player player) {
        return !isRemoved() && level != null && level.getBlockEntity(worldPosition) == this && player.distanceToSqr(worldPosition.getX()+.5,
                worldPosition.getY()+.5, worldPosition.getZ()+.5) <= 64;
    }

    private void recoverItem(ItemStack rest) {
        for (int slot : STORAGE) {
            rest = inventory.insertItem(slot, rest, false);
            if (rest.isEmpty()) return;
        }
        BlockContents.drop(this, rest);
    }

    private void recoverFluid(FluidStack rest) {
        setChanged();
        for (var tank : recoveredFluids) {
            rest.shrink(tank.fill(rest, IFluidHandler.FluidAction.EXECUTE));
            if (rest.isEmpty()) return;
        }
        var tank = new FluidTank(Integer.MAX_VALUE);
        tank.setFluid(rest.copy());
        recoveredFluids.add(tank);
    }

    void saveRefunds(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (recoveredFluids.isEmpty()) return;
        var list = new net.minecraft.nbt.ListTag();
        for (var tank : recoveredFluids)
            if (!tank.isEmpty()) list.add(NbtCompat.saveFluid(tank.getFluid(), lookup));
        if (!list.isEmpty()) tag.put(RECOVERED_FLUIDS, list);
    }

    public HopperContainerMenu storageMenu(int id, Inventory player) {
        return new gregtech.engine.inventory.menu.StorageContainerMenu(id, player, view(IntStream.range(35, 71).toArray(), false), this::inventoryChanged) {

            @Override
            public boolean stillValid(Player p) {
                return usableBy(p);
            }

            @Override
            public void clicked(int slot, int button, ClickType type, Player p) {
                super.clicked(slot, button, type, p);
                inventoryChanged();
            }

            @Override
            public ItemStack quickMoveStack(Player p, int slot) {
                var result = super.quickMoveStack(p, slot);
                inventoryChanged();
                return result;
            }

            @Override
            public void broadcastChanges() {
                super.broadcastChanges();
                setChanged();
            }
        };
    }

    private int[] automationSlots() {
        return gregtech.content.storage.AdvancedCraftingRules.automationSlots(flush, blocked16, blocked36);
    }

    private boolean accepts(int slot, ItemStack stack) {
        if (slot >= 0 && slot < 16) {
            if (filter16) for (int i = 0; i < 16; i++) if (same(stack, inventory.getStackInSlot(i))) return i == slot;
            return true;
        }
        if (slot >= 35 && slot < 71) {
            if (filter36) for (int i = 35; i < 71; i++) if (same(stack, inventory.getStackInSlot(i))) return i == slot;
            return true;
        }
        return false;
    }

    private IItemHandlerModifiable view(int[] slots, boolean automation) {
        return new IItemHandlerModifiable() {

            private int actual(int slot) {
                if (slot < 0 || slot >= slots.length) throw new IndexOutOfBoundsException(slot);
                return slots[slot];
            }

            public int getSlots() {
                return slots.length;
            }

            public ItemStack getStackInSlot(int slot) {
                return inventory.getStackInSlot(actual(slot));
            }

            public int getSlotLimit(int slot) {
                return inventory.getSlotLimit(actual(slot));
            }

            public boolean isItemValid(int slot, ItemStack stack) {
                return !automation || accepts(actual(slot), stack);
            }

            public void setStackInSlot(int slot, ItemStack stack) {
                if (automation) throw new UnsupportedOperationException();
                inventory.setStackInSlot(actual(slot), stack);
            }

            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return isItemValid(slot, stack) ? inventory.insertItem(actual(slot), stack, simulate) : stack;
            }

            public ItemStack extractItem(int slot, int count, boolean simulate) {
                int i = actual(slot);
                return !automation || i == 33 || (flush && i >= 21 && i < 30) ? inventory.extractItem(i, count, simulate) : ItemStack.EMPTY;
            }
        };
    }

    private IItemHandler automationHandler() {
        IItemHandler delegate = view(automationSlots(), true);
        return new IItemHandler() {

            public int getSlots() {
                return delegate.getSlots();
            }

            public ItemStack getStackInSlot(int slot) {
                return delegate.getStackInSlot(slot);
            }

            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return delegate.insertItem(slot, stack, simulate);
            }

            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return delegate.extractItem(slot, amount, simulate);
            }

            public int getSlotLimit(int slot) {
                return delegate.getSlotLimit(slot);
            }

            public boolean isItemValid(int slot, ItemStack stack) {
                return delegate.isItemValid(slot, stack);
            }
        };
    }
//? if >=1.21.1 {
    /*private void resetCapabilities() {
        if (level != null) level.invalidateCapabilities(worldPosition);
    }

    public IItemHandler automation() {
        return isRemoved() ? null : automationHandler();
    }
*///?} else {
    private void resetCapabilities() {
        itemCap.invalidate();
        itemCap = LazyOptional.empty();
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            if (!capsValid || isRemoved()) return LazyOptional.empty();
            if (!itemCap.isPresent()) itemCap = LazyOptional.of(this::automationHandler);
            return itemCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        capsValid = false;
        resetCapabilities();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        capsValid = true;
    }
//?}
    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.put("Inventory", gregtech.engine.stack.HandlerNbt.save(inventory, lookup));
        tag.putInt("Modes", modes());
        saveRefunds(tag, lookup);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        loading = true;
        try {
            var data = tag.getCompound("Inventory").copy();
            data.putInt("Size", SIZE);
            gregtech.engine.stack.HandlerNbt.load(inventory, data, lookup);
            inventory.setStackInSlot(31, ItemStack.EMPTY);
            inventory.setStackInSlot(32, ItemStack.EMPTY);
        } finally {
            loading = false;
        }
        int mode = tag.getInt("Modes");
        recoveredFluids.clear();
        for (var entry : tag.getList(RECOVERED_FLUIDS, 10)) {
            var fluid = NbtCompat.readFluid((CompoundTag) entry, lookup);
            if (fluid == null || fluid.isEmpty()) continue;
            var tank = new FluidTank(Integer.MAX_VALUE);
            tank.setFluid(fluid);
            recoveredFluids.add(tank);
        }
        blocked16 = (mode & 1) != 0;
        blocked36 = (mode & 2) != 0;
        filter16 = (mode & 4) != 0;
        filter36 = (mode & 8) != 0;
        flush = (mode & 16) != 0;
        resetCapabilities();
        revision++;
    }

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        loading = true;
        try {
            for (int i = 0; i < SIZE; i++) {
                if (i != 31 && i != 32) BlockContents.drop(this, inventory.getStackInSlot(i).copy());
                inventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        } finally {
            loading = false;
        }
        inventoryChanged();
    }
}
