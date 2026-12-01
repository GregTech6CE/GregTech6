package gregtech.content.blockentity.machine;

import com.mojang.authlib.GameProfile;
import gregtech.api.addon.machine.BehaviorRangeRules;
import gregtech.api.addon.platform.WorldAccess;
import gregtech.content.block.machine.TankBlock;
import gregtech.content.cover.CoverDrops;
import gregtech.content.tool.KnownRemovalDrops;
import gregtech.content.tool.PlayerBlockHarvest;
import gregtech.engine.fluid.CompressedGasReceiver;
import gregtech.engine.stack.NbtCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.common.util.FakePlayer;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.common.util.FakePlayer;
//?}

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;

final class BehaviorMachineWorld implements WorldAccess {
    private final BlockEntity machine;
    private final int maxRange;
    private final BehaviorMachineItems items;
    private int breaksLeft;
    private int itemsLeft;
    @Nullable private UUID placerId;
    private String placerName = "";
    @Nullable private FakePlayer machineActor;

    BehaviorMachineWorld(BlockEntity machine, int maxRange, BehaviorMachineItems items) {
        this.machine = machine;
        this.maxRange = maxRange;
        this.items = items;
    }

    void beginTick() {
        breaksLeft = BehaviorRangeRules.BREAKS_PER_TICK;
        itemsLeft = BehaviorRangeRules.ITEMS_PER_TICK;
    }

    void rememberPlacer(Player player) {
        if (player == null) return;
        placerId = player.getUUID();
        String name = player.getGameProfile().getName();
        placerName = name == null ? "" : name;
        machineActor = null;
        machine.setChanged();
    }

    void writePlacer(CompoundTag tag) {
        if (placerId != null) {
            tag.putString("gt.placer", placerId.toString());
            tag.putString("gt.placer_name", placerName);
        }
    }

    void readPlacer(CompoundTag tag) {
        placerId = null;
        placerName = "";
        machineActor = null;
        if (tag.contains("gt.placer")) {
            try {
                placerId = UUID.fromString(tag.getString("gt.placer"));
                placerName = tag.getString("gt.placer_name");
            } catch (IllegalArgumentException ignored) {
                placerId = null;
            }
        }
    }

    @Override
    public boolean breakBlock(BlockPos target) {
        Level level = machine.getLevel();
        if (level == null || level.isClientSide || !(level instanceof ServerLevel server) || target == null) return false;
        BlockPos origin = machine.getBlockPos();
        int dx = target.getX() - origin.getX();
        int dy = target.getY() - origin.getY();
        int dz = target.getZ() - origin.getZ();
        if (!BehaviorRangeRules.inside(maxRange, dx, dy, dz)) return false;
        if (breaksLeft <= 0 || !level.hasChunkAt(target)) return false;
        BlockState state = level.getBlockState(target);
        if (state.isAir() || state.getDestroySpeed(level, target) < 0) return false;
        var owner = level.getBlockEntity(target);
        if (TankBlock.transferPending(owner)) return false;
        var actor = actor(server, origin);
        if (!server.mayInteract(actor, target)
                || actor.blockActionRestricted(server, target, actor.gameMode.getGameModeForPlayer())
                || (state.getBlock() instanceof GameMasterBlock && !actor.canUseGameMasterBlocks())) return false;
        breaksLeft--;
        boolean broken = false;
        try {
            boolean dropItems = PlayerBlockHarvest.dropsEnabled(server);
            var loot = previewDrops(server, target, state, owner, actor, dropItems);
            if (!targetUnchanged(server, target, state, owner) || !dropsFit(loot, owner, dropItems)) return false;

            var ownerData = owner == null || !dropItems ? null : NbtCompat.saveWithoutMetadata(owner, server.registryAccess());
            int experience = breakExperience(server, target, state, actor);
            if (experience < 0 || !targetUnchanged(server, target, state, owner)) return false;
            if (PlayerBlockHarvest.dropsEnabled(server)) {
                if (!dropItems || (owner != null
                        && !NbtCompat.saveWithoutMetadata(owner, server.registryAccess()).equals(ownerData))) {
                    loot = previewDrops(server, target, state, owner, actor, true);
                }
                if (!targetUnchanged(server, target, state, owner)
                        || !dropsFit(loot, owner, true)) return false;
            } else {
                loot = new KnownRemovalDrops.Preview(List.of(), List.of());
            }

            if (!machinePresent(server)) return false;
            broken = PlayerBlockHarvest.breakForMachine(actor, server, target, state, loot.blockLoot(),
                    stack -> machinePresent(server) ? items.insertOutput(stack) : stack,
                    () -> removeBlock(server, target, state, actor));
            if (!broken) return false;
            if (experience > 0) state.getBlock().popExperience(server, target, experience);
            return true;
        } finally {
            // Some removal hooks replace the target themselves, even when returning false.
            if (!broken && targetUnchanged(server, target, state, owner)) breaksLeft++;
        }
    }

    private boolean machinePresent(ServerLevel level) {
        var pos = machine.getBlockPos();
        return !machine.isRemoved() && level.hasChunkAt(pos) && level.getBlockEntity(pos) == machine;
    }

    private static KnownRemovalDrops.Preview previewDrops(ServerLevel level, BlockPos pos, BlockState state,
            @Nullable BlockEntity owner, Player actor, boolean enabled) {
        if (!enabled) return new KnownRemovalDrops.Preview(List.of(), List.of());
        Supplier<List<ItemStack>> ordinaryLoot = () -> Block.getDrops(state, level, pos, owner, actor, ItemStack.EMPTY);
        if (owner instanceof KnownRemovalDrops source) return source.previewDrops(ordinaryLoot);
        return new KnownRemovalDrops.Preview(ordinaryLoot.get(), List.of());
    }

    private boolean dropsFit(KnownRemovalDrops.Preview preview, @Nullable BlockEntity owner, boolean enabled) {
        if (!enabled) return true;
        var drops = new ArrayList<>(preview.blockLoot());
        drops.addAll(preview.removalDrops());
        drops.addAll(CoverDrops.preview(owner));
        return items.dropsFit(drops);
    }

    private static boolean targetUnchanged(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity owner) {
        return level.hasChunkAt(pos) && level.getBlockState(pos) == state && level.getBlockEntity(pos) == owner;
    }

    @Override
    public int collectItems(int radius, boolean voidThem) {
        Level level = machine.getLevel();
        if (level == null || level.isClientSide || !(level instanceof ServerLevel server)) return 0;
        if (!BehaviorRangeRules.radiusAllowed(maxRange, radius) || itemsLeft <= 0) return 0;
        BlockPos origin = machine.getBlockPos();
        var box = new AABB(origin.getX() - radius, origin.getY() - radius, origin.getZ() - radius,
                origin.getX() + radius + 1.0, origin.getY() + radius + 1.0, origin.getZ() + radius + 1.0);
        int taken = 0;
        for (ItemEntity entity : server.getEntitiesOfClass(ItemEntity.class, box)) {
            if (itemsLeft <= 0) break;
            if (!entity.isAlive()) continue;
            ItemStack stack = entity.getItem();
            if (stack.isEmpty()) continue;
            if (voidThem) {
                entity.discard();
            } else {
                int before = stack.getCount();
                ItemStack left = items.insertOutput(stack.copy());
                if (left.getCount() == before) continue;
                if (left.isEmpty()) entity.discard();
                else entity.setItem(left);
            }
            itemsLeft--;
            taken++;
        }
        if (taken > 0) machine.setChanged();
        return taken;
    }

    @Override
    public int pushCompressedGas(Direction face, FluidStack stack) {
        Level level = machine.getLevel();
        if (face == null || stack == null || stack.isEmpty() || level == null) return 0;
        BlockPos target = machine.getBlockPos().relative(face);
        if (!level.hasChunkAt(target)) return 0;
        if (!(level.getBlockEntity(target) instanceof CompressedGasReceiver receiver)) return 0;
        return receiver.receiveCompressedGas(face.getOpposite(), stack);
    }

    private FakePlayer actor(ServerLevel server, BlockPos origin) {
        if (machineActor == null || machineActor.level() != server) {
            UUID id = placerId == null ? new UUID(0, 0) : placerId;
            String name = placerName.isBlank() ? "gt6ce" : placerName;
            if (name.length() > 16) name = name.substring(0, 16);
            machineActor = new FakePlayer(server, new GameProfile(id, name));
        }
        machineActor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        machineActor.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        machineActor.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5);
        return machineActor;
    }

    private static int breakExperience(ServerLevel server, BlockPos pos, BlockState state, FakePlayer player) {
//? if >=1.21.1 {
/*        return net.neoforged.neoforge.common.CommonHooks.fireBlockBreak(
                server, player.gameMode.getGameModeForPlayer(), player, pos, state).isCanceled() ? -1 : 0;
*///?} else {
        return net.minecraftforge.common.ForgeHooks.onBlockBreakEvent(
                server, player.gameMode.getGameModeForPlayer(), player, pos);
//?}
    }

    private static boolean removeBlock(ServerLevel server, BlockPos pos, BlockState state, FakePlayer player) {
        Block block = state.getBlock();
//? if >=1.21.1 {
/*        state = block.playerWillDestroy(server, pos, state, player);
*///?}
        // The machine already planned its loot. The platform removes the block without a second harvest.
        if (!state.onDestroyedByPlayer(server, pos, player, false, server.getFluidState(pos))) return false;
        block.destroy(server, pos, state);
        return true;
    }
}
