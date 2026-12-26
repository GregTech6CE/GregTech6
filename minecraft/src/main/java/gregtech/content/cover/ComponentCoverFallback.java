/**
 * Copyright (c) 2021 GregTech-6 Team
 *
 * This file is part of GregTech.
 *
 * GregTech is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * GregTech is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with GregTech. If not, see <http://www.gnu.org/licenses/>.
 */
package gregtech.content.cover;

import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.content.logistics.LogisticsCoverHost;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Lifecycle of cover slots on ticking GT entities which predate PanelCoverHost. */
public final class ComponentCoverFallback {
    private ComponentCoverFallback() {}

    private static final Map<BlockEntity, Boolean> ACTIVE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<BlockEntity, CompoundTag> SENT = Collections.synchronizedMap(new WeakHashMap<>());
    // Native overrides opt out, so their capability providers must apply cover checks themselves.
    private static final ClassValue<Boolean> FALLBACK = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("getCover", Direction.class).getDeclaringClass() == CoveredBlockEntity.class;
            } catch (NoSuchMethodException failure) {
                return false;
            }
        }
    };

    public static boolean ownClass(BlockEntity owner) {
        if (owner == null) return false;
        if (owner instanceof PipeCoverHost) return true;
        for (Class<?> type = owner.getClass();
                type != BlockEntity.class && type != CoveredBlockEntity.class && type != null;
                type = type.getSuperclass())
            if (type.getName().startsWith("gregtech.content.blockentity.")) return true;
        return false;
    }

    public static boolean fallbackClass(BlockEntity owner) {
        return owner instanceof FallbackCoverHost && FALLBACK.get(owner.getClass());
    }

    public static boolean uses(BlockEntity owner) {
        return fallbackClass(owner) && ownClass(owner);
    }

    /** Capability lookup may precede level assignment. Old, recoverable covers still gate their face. */
    public static boolean gates(BlockEntity owner, Direction side) {
        return uses(owner)
                && (!CoverAdmission.recoveryOnly(owner)
                        || !((PanelCoverHost) owner).getCover(side).isEmpty());
    }

    public static boolean eligible(BlockEntity owner) {
        if (!ownClass(owner) || owner.getLevel() == null || owner.isRemoved()) return false;
        if (CoverAdmission.recoveryOnly(owner)) return false;
        // The active fallback service provides cover ticks even for otherwise passive GT storage.
        return owner.getBlockState().getBlock() instanceof net.minecraft.world.level.block.EntityBlock;
    }

    public static boolean hasLogistics(BlockEntity owner) {
        if (owner instanceof LogisticsCoverHost host)
            for (var side : Direction.values())
                if (!host.logisticsCovers().get(side).isEmpty()) return true;
        return false;
    }

    public static List<BlockEntity> active() {
        synchronized (ACTIVE) {
            return new ArrayList<>(ACTIVE.keySet());
        }
    }

    public static void track(BlockEntity owner) {
        if (uses(owner)) ACTIVE.put(owner, true);
    }

    /** A cover-only sync bypasses the entity's own logistics serialization. */
    public static void write(BlockEntity owner, CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (owner instanceof LogisticsCoverHost logistics)
            logistics.logisticsCovers().save(tag, lookup);
        saveEntity(owner, tag, lookup);
    }

    public static void saveEntity(BlockEntity owner, CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        // Pipe tags carry their own stopped flag in both full and partial snapshots.
        if (owner instanceof PipeCoverHost) return;
        CoverDrops.saveRuntime(owner, tag);
        if (!uses(owner)) return;
        var storage = ((FallbackCoverHost) owner).gregtechComponentStorage(false);
        if (storage != null) {
            tag.putBoolean("gt.component_covers", true);
            storage.save(tag, lookup);
        }
    }

    /** Covers are dropped separately; portable host contents retain their existing persistence rules. */
    public static CompoundTag forItem(BlockEntity owner, CompoundTag tag) {
        return CoverDrops.withoutCovers(tag);
    }

    /** A cover-only sync must restore logistics slots before evaluating which hosts need ticking. */
    public static void read(BlockEntity owner, CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (tag == null) return;
        if (owner instanceof LogisticsCoverHost logistics)
            logistics.logisticsCovers().load(tag, lookup);
        loadEntity(owner, tag, lookup);
    }

    public static void loadEntity(BlockEntity owner, CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (owner instanceof PipeCoverHost) return;
        CoverDrops.loadRuntime(owner, tag);
        if (!uses(owner)) return;
        boolean present = false;
        for (var side : Direction.values()) present |= tag.contains("gt_cover_" + side.ordinal());
        // Unrelated partial block-entity updates do not carry an authoritative cover snapshot.
        if (!present && !tag.getBoolean("gt.component_covers")) return;
        var host = (FallbackCoverHost) owner;
        boolean logistics = hasLogistics(owner);
        var storage = host.gregtechComponentStorage(present || logistics);
        // An empty authoritative snapshot must clear the last cover already on this client.
        if (storage == null) return;
        storage.load(tag, lookup);
        // Restoring a legacy face on a live vessel replaces its previously unwrapped capability.
        if (present && CoverAdmission.recoveryOnly(owner) && owner.getLevel() != null)
            ((CoveredBlockEntity) owner).invalidateBlockCapabilities();
        if (storage.hasCovers() || logistics) track(owner);
        else ACTIVE.remove(owner);
    }

    public static void tick(ServerLevel level) {
        for (var owner : active()) {
            if (owner.getLevel() != level) continue;
            if (owner.isRemoved()) {
                ACTIVE.remove(owner);
                SENT.remove(owner);
                continue;
            }
            var pos = owner.getBlockPos();
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) continue;
            if (chunk.getBlockEntities().get(pos) != owner) {
                removing(owner);
                continue;
            }
            var storage = ((FallbackCoverHost) owner).gregtechComponentStorage(false);
            if (storage == null) continue;
            if (eligible(owner) && level.hasChunkAt(owner.getBlockPos())) storage.tick();
            var tag = new CompoundTag();
            write(owner, tag, level.registryAccess());
            if (!tag.equals(SENT.get(owner))) {
                SENT.put(owner, tag.copy());
                var packet = gregtech.network.PacketSyncComponentCovers.of(owner, tag);
                for (var player : level.getChunkSource()
                        .chunkMap
                        .getPlayers(new net.minecraft.world.level.ChunkPos(owner.getBlockPos()), false))
                    gregtech.network.PacketSyncComponentCovers.send(player, packet);
            }
            if (!storage.hasCovers() && !hasLogistics(owner)) {
                ACTIVE.remove(owner);
                SENT.remove(owner);
            }
        }
    }

    public static void removing(BlockEntity owner) {
        ACTIVE.remove(owner);
        SENT.remove(owner);
    }
    /** Called only by a chunk's block replacement path, never by chunk unloading. */
    public static void breaking(BlockEntity owner) {
        if (!uses(owner) || owner.getLevel() == null || owner.getLevel().isClientSide) return;
        var storage = ((FallbackCoverHost) owner).gregtechComponentStorage(false);
        if (storage != null) storage.drop();
        removing(owner);
    }

    public static void syncChunk(
            net.minecraft.server.level.ServerPlayer player, net.minecraft.world.level.ChunkPos chunk) {
        for (var owner : active())
            if (owner.getLevel() == player.serverLevel()
                    && !owner.isRemoved()
                    && new net.minecraft.world.level.ChunkPos(owner.getBlockPos()).equals(chunk)) {
                var tag = new CompoundTag();
                write(owner, tag, player.level().registryAccess());
                gregtech.network.PacketSyncComponentCovers.send(
                        player, gregtech.network.PacketSyncComponentCovers.of(owner, tag));
            }
    }
}
