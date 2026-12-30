package gregtech.content.blockentity.inventory;

import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.inventory.menu.MetalChestMenu;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 metal chest: a plain 54-slot chest. */
public class MetalChestBlockEntity extends CoveredBlockEntity
        implements MenuProvider, gregtech.content.cover.PanelCoverHost {
    private final gregtech.content.cover.ComponentCoverStorage componentCovers =
            new gregtech.content.cover.ComponentCoverStorage(this);

    @Override
    public net.minecraft.world.item.ItemStack getCover(Direction side) {
        return componentCovers.get(side);
    }

    @Override
    public boolean attachCover(Direction side, net.minecraft.world.item.ItemStack stack) {
        return componentCovers.attach(side, stack);
    }

    @Override
    public net.minecraft.world.item.ItemStack removeCover(Direction side) {
        return componentCovers.remove(side);
    }

    @Override
    public void clearCoversOnRemoval(boolean emitDrops) {
        componentCovers.clear(emitDrops);
    }

    @Override
    public boolean isCoverShuttered(Direction side) {
        return !componentCovers.get(side).isEmpty() && componentCovers.panels().shuttered(side);
    }

    @Override
    public boolean isCoverStopped() {
        return componentCovers.hasCovers() && componentCovers.panels().stopped();
    }

    @Override
    public gregtech.content.cover.PanelCoverRuntime panels() {
        return componentCovers.panels();
    }

    public void tickComponentCovers() {
        componentCovers.tick();
    }

    public void dropComponentCovers() {
        componentCovers.drop();
    }

    private final net.minecraft.world.level.block.entity.ChestLidController lid =
            new net.minecraft.world.level.block.entity.ChestLidController();
    private final net.minecraft.world.level.block.entity.ContainerOpenersCounter openers =
            new net.minecraft.world.level.block.entity.ContainerOpenersCounter() {
                protected void onOpen(net.minecraft.world.level.Level level, BlockPos pos, BlockState state) {
                    level.playSound(
                            null,
                            pos,
                            net.minecraft.sounds.SoundEvents.CHEST_OPEN,
                            net.minecraft.sounds.SoundSource.BLOCKS,
                            .5F,
                            1F);
                }

                protected void onClose(net.minecraft.world.level.Level level, BlockPos pos, BlockState state) {
                    level.playSound(
                            null,
                            pos,
                            net.minecraft.sounds.SoundEvents.CHEST_CLOSE,
                            net.minecraft.sounds.SoundSource.BLOCKS,
                            .5F,
                            1F);
                }

                protected void openerCountChanged(
                        net.minecraft.world.level.Level level,
                        BlockPos pos,
                        BlockState state,
                        int oldCount,
                        int count) {
                    level.blockEvent(pos, state.getBlock(), 1, count);
                }

                protected boolean isOwnContainer(Player player) {
                    return !player.isSpectator()
                            && player.containerMenu instanceof ChestMenu menu
                            && menu.chest == MetalChestBlockEntity.this;
                }
            };

    public void recheckOpeners() {
        if (level != null && !isRemoved()) openers.recheckOpeners(level, worldPosition, getBlockState());
    }

    public float openness(float partialTick) {
        return lid.getOpenness(partialTick);
    }

    public static void clientTick(
            net.minecraft.world.level.Level level, BlockPos pos, BlockState state, MetalChestBlockEntity chest) {
        chest.lid.tickLid();
    }

    @Override
    public boolean triggerEvent(int id, int value) {
        if (id == 1) {
            lid.shouldBeOpen(value > 0);
            return true;
        }
        return super.triggerEvent(id, value);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putBoolean("Open", openers.getOpenerCount() > 0);
        componentCovers.save(tag, lookup);
    }

    @Override
    protected void handleDataPacket(
            Connection net, ClientboundBlockEntityDataPacket pkt, @Nullable HolderLookup.Provider lookup) {
        if (pkt.getTag() != null) readUpdateTag(pkt.getTag(), lookup);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        lid.shouldBeOpen(tag.getBoolean("Open"));
        componentCovers.load(tag, lookup);
    }

    private final GTItemStackHandler inventory = new GTItemStackHandler(54) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    public MetalChestBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.METAL_CHEST.get(), pos, state);
    }

    public GTItemStackHandler inventory() {
        return inventory;
    }

    public boolean canPlayerUse(Player player) {
        return !isRemoved()
                && level != null
                && level.getBlockEntity(worldPosition) == this
                && player.distanceToSqr(worldPosition.getX() + .5, worldPosition.getY() + .5, worldPosition.getZ() + .5)
                        <= 64;
    }

    /** Whether this chest already rolled its GT6 loot table (persisted, like GT6's cleared name). */
    private boolean lootGenerated;

    private net.minecraft.resources.ResourceLocation dungeonLoot;
    private long dungeonLootSeed;

    public void setDungeonLoot(net.minecraft.resources.ResourceLocation table, long seed) {
        dungeonLoot = table;
        dungeonLootSeed = seed;
        lootGenerated = false;
        setChanged();
    }

    /**
     * First-open filling for a chest carrying {@code gt.dungeonloot}. Nonempty results emit five
     * experience orbs (5..13 each); original Chest also awarded them for successful empty results.
     *
     * @return how many stacks were placed
     */
    public int generateLootIfNeeded() {
        if (lootGenerated || level == null || level.isClientSide) return 0;
        if (dungeonLoot != null && level instanceof net.minecraft.server.level.ServerLevel server) {
            var table = gregtech.bridge.stack.LootCompat.getLootTable(server.getServer(), dungeonLoot);
            if (table == net.minecraft.world.level.storage.loot.LootTable.EMPTY) return 0;
            var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(server)
                    .withParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                            net.minecraft.world.phys.Vec3.atCenterOf(worldPosition))
                    .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
            var container = new net.minecraft.world.SimpleContainer(inventory.getSlots());
            for (int slot = 0; slot < inventory.getSlots(); slot++)
                container.setItem(slot, inventory.getStackInSlot(slot).copy());
            table.fill(container, params, dungeonLootSeed);
            lootGenerated = true;
            dungeonLoot = null;
            int placed = 0;
            for (int slot = 0; slot < inventory.getSlots(); slot++) {
                inventory.setStackInSlot(slot, container.getItem(slot));
                if (!container.getItem(slot).isEmpty()) placed++;
            }
            setChanged();
            if (placed > 0) spawnLootExperience();
            return placed;
        }
        if (!(getBlockState().getBlock() instanceof gregtech.content.block.inventory.LootChestBlock lootChest))
            return 0;
        lootGenerated = true;
        setChanged();
        int placed = gregtech.content.loot.GTLootTables.fillInto(lootChest.lootTable(), inventory, level.random);
        if (placed > 0) spawnLootExperience();
        return placed;
    }

    private void spawnLootExperience() {
        for (int i = 0; i < 5; i++) {
            int value = 5 + level.random.nextInt(5) + level.random.nextInt(5);
            net.minecraft.world.entity.ExperienceOrb orb = new net.minecraft.world.entity.ExperienceOrb(
                    level,
                    worldPosition.getX() + 0.4 + level.random.nextDouble() * 0.2,
                    worldPosition.getY() + 1.25,
                    worldPosition.getZ() + 0.4 + level.random.nextDouble() * 0.2,
                    value);
            level.addFreshEntity(orb);
        }
    }

    /** Loot state carried by a dropped chest; inventory contents drop separately. */
    public CompoundTag lootItemData() {
        CompoundTag data = new CompoundTag();
        if (dungeonLoot == null
                && !(getBlockState().getBlock() instanceof gregtech.content.block.inventory.LootChestBlock))
            return data;
        data.putBoolean("GTLootGenerated", lootGenerated);
        if (dungeonLoot != null) data.putString("gt.dungeonloot", dungeonLoot.toString());
        data.putLong("GTDungeonLootSeed", dungeonLootSeed);
        return data;
    }

    /** True when the chest still holds loot from its table (tests read it). */
    public boolean lootGenerated() {
        return lootGenerated;
    }

    /** Ordinary crafted chests have no pending loot even before their first opening. */
    public boolean hasPendingLoot() {
        return !lootGenerated
                && (dungeonLoot != null
                        || getBlockState().getBlock() instanceof gregtech.content.block.inventory.LootChestBlock);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        // Returning no menu also gives spectators Minecraft's standard unopened-loot message.
        if (player.isSpectator() && hasPendingLoot()) return null;
        if (!player.isSpectator()) generateLootIfNeeded();
        return new ChestMenu(containerId, playerInv, this);
    }

    private static final class ChestMenu extends MetalChestMenu {
        private final MetalChestBlockEntity chest;
        private boolean closed;

        ChestMenu(int id, Inventory playerInv, MetalChestBlockEntity chest) {
            super(id, playerInv, chest);
            this.chest = chest;
            if (!playerInv.player.isSpectator() && chest.level != null)
                chest.openers.incrementOpeners(
                        playerInv.player, chest.level, chest.worldPosition, chest.getBlockState());
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            if (!closed && !player.isSpectator() && chest.level != null)
                chest.openers.decrementOpeners(player, chest.level, chest.worldPosition, chest.getBlockState());
            closed = true;
        }
    }

    @Override
    protected @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        return side == null ? inventory : gregtech.content.cover.ComponentCoverAccess.items(this, side, inventory);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        componentCovers.save(tag, lookup);
        tag.put("Inventory", gregtech.bridge.stack.HandlerNbt.save(inventory, lookup));
        tag.putBoolean("GTLootGenerated", lootGenerated);
        if (dungeonLoot != null) tag.putString("gt.dungeonloot", dungeonLoot.toString());
        tag.putLong("GTDungeonLootSeed", dungeonLootSeed);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        componentCovers.load(tag, lookup);
        CompoundTag storedInventory = tag.getCompound("Inventory").copy();
        storedInventory.putInt("Size", 54);
        gregtech.bridge.stack.HandlerNbt.load(inventory, storedInventory, lookup);
        lootGenerated = tag.getBoolean("GTLootGenerated");
        dungeonLoot = tag.contains("gt.dungeonloot")
                ? net.minecraft.resources.ResourceLocation.tryParse(tag.getString("gt.dungeonloot"))
                : null;
        dungeonLootSeed = tag.getLong("GTDungeonLootSeed");
    }
}
