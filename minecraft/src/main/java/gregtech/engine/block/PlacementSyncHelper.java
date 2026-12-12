package gregtech.engine.block;

import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.stack.BlockEntityData;
import gregtech.engine.stack.NbtCompat;
import gregtech.engine.tool.Paintable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Synchronizes item-carried block-entity data on placement for {@code gt6ce} blocks:
 * predicts client block-entity state on the placement frame and broadcasts authoritative
 * update packets (falling back to {@link ClientboundBlockEntityDataPacket} when a painted
 * or update-tagged entity lacks {@code getUpdatePacket}) to nearby observers after {@code setPlacedBy}.
 */
public final class PlacementSyncHelper {
    private static final Logger LOGGER = LoggerFactory.getLogger(PlacementSyncHelper.class);
    private static final double BROADCAST_RADIUS_SQR = 64.0 * 64.0;
    private static volatile @Nullable String resolvedPlaceMethodName;
    private static volatile boolean placeMethodResolved;

    private static final ClassValue<Boolean> DIRECT_BLOCK_ITEM_PLACE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            String methodName = resolveBlockItemPlaceMethodName();
            if (methodName == null) return false;
            try {
                return type.getMethod(methodName, BlockPlaceContext.class).getDeclaringClass() == BlockItem.class;
            } catch (NoSuchMethodException ex) {
                return false;
            }
        }
    };

    private PlacementSyncHelper() {}

    /**
     * Returns {@code true} when {@code itemClass} inherits {@link BlockItem#place(BlockPlaceContext)}
     * directly without overriding it, making self-delegation from the {@code BlockItem#place} mixin
     * safe against subclass double-execution.
     */
    public static boolean isDirectBlockItemPlace(Class<?> itemClass) {
        return DIRECT_BLOCK_ITEM_PLACE.get(itemClass);
    }

    private static @Nullable String resolveBlockItemPlaceMethodName() {
        if (placeMethodResolved) return resolvedPlaceMethodName;
        String name = findMethodByName("place");
//? if <1.21.1 {
        if (name == null) name = findMethodByName("m_40576_");
//?}
        if (name == null) {
            Method unique = null;
            for (Method method : BlockItem.class.getDeclaredMethods()) {
                if (Modifier.isPublic(method.getModifiers())
                        && method.getReturnType() == InteractionResult.class
                        && method.getParameterCount() == 1
                        && method.getParameterTypes()[0] == BlockPlaceContext.class) {
                    if (unique != null) {
                        unique = null;
                        break;
                    }
                    unique = method;
                }
            }
            if (unique != null) name = unique.getName();
        }
        if (name == null) {
            LOGGER.warn("Could not uniquely resolve BlockItem#place(BlockPlaceContext); skipping click-context wrap");
        }
        resolvedPlaceMethodName = name;
        placeMethodResolved = true;
        return name;
    }

    private static @Nullable String findMethodByName(String candidate) {
        try {
            Method method = BlockItem.class.getMethod(candidate, BlockPlaceContext.class);
            return method.getReturnType() == InteractionResult.class ? method.getName() : null;
        } catch (NoSuchMethodException ex) {
            return null;
        }
    }

    public static boolean isGtBlock(@Nullable Block block) {
        return block != null
                && GregTechIdentity.REGISTRY_NAMESPACE.equals(
                        BuiltInRegistries.BLOCK.getKey(block).getNamespace());
    }

    public static boolean predictClientBlockEntityData(
            Level level, BlockPos pos, @Nullable Player player, ItemStack stack, BlockState state) {
        if (!level.isClientSide || !isGtBlock(state.getBlock()) || !BlockEntityData.has(stack)) {
            return false;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null || be.isRemoved()) return false;
        if (be.onlyOpCanSetNbt() && (player == null || !player.canUseGameMasterBlocks())) {
            return false;
        }
        CompoundTag data = BlockEntityData.read(stack);
        if (data == null || data.isEmpty()) return false;

        HolderLookup.Provider lookup = level.registryAccess();
        CompoundTag merged = NbtCompat.saveWithoutMetadata(be, lookup);
        CompoundTag before = merged.copy();
        merged.merge(data);
        if (merged.equals(before)) return false;

        try {
            NbtCompat.loadBlockEntity(be, merged, lookup);
//? if >=1.21.1 {
            /*gregtech.content.cover.ComponentCoverFallback.read(be, merged, lookup);
*///?}
        } catch (Exception ex) {
            LOGGER.warn("Failed to predict client block entity data at {}", pos, ex);
            try {
                NbtCompat.loadBlockEntity(be, before, lookup);
//? if >=1.21.1 {
                /*gregtech.content.cover.ComponentCoverFallback.read(be, before, lookup);
*///?}
            } catch (Exception rollbackEx) {
                LOGGER.warn("Failed to rollback client block entity data at {}", pos, rollbackEx);
            }
            return false;
        }

        be.requestModelDataUpdate();
        BlockState current = level.getBlockState(pos);
        level.sendBlockUpdated(pos, current, current, Block.UPDATE_CLIENTS);
        return true;
    }

    public static void syncPlacedBlockEntity(
            Level level, BlockPos pos, @Nullable Block expectedBlock, ItemStack stack) {
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel) || !BlockEntityData.has(stack)) {
            return;
        }
        BlockState current = level.getBlockState(pos);
        if ((expectedBlock != null && !current.is(expectedBlock)) || !isGtBlock(current.getBlock())) {
            return;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null || be.isRemoved()) return;

        be.setChanged();
        level.sendBlockUpdated(pos, current, current, Block.UPDATE_CLIENTS);

        Packet<ClientGamePacketListener> packet = be.getUpdatePacket();
        if (packet == null
                && ((be instanceof Paintable paintable && paintable.isPainted())
                        || !NbtCompat.getUpdateTag(be, serverLevel.registryAccess()).isEmpty())) {
            packet = ClientboundBlockEntityDataPacket.create(be);
        }
        if (packet == null) return;

        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5;
        for (ServerPlayer player : serverLevel.players()) {
            if (player.distanceToSqr(x, y, z) <= BROADCAST_RADIUS_SQR) {
                player.connection.send(packet);
            }
        }
    }
}
