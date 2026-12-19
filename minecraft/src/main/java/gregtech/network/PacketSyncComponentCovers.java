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

package gregtech.network;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
//? if >=1.21.1 {
/*import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

// Cover-only sync preserves native inventories and uses registry-aware stack storage.
public record PacketSyncComponentCovers(BlockPos pos, ResourceLocation entityType, CompoundTag tag)
        implements CustomPacketPayload {
    public static final Type<PacketSyncComponentCovers> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("gt6ce", "sync_component_covers"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PacketSyncComponentCovers> STREAM_CODEC =
            StreamCodec.of(PacketSyncComponentCovers::encode, PacketSyncComponentCovers::decode);

    public PacketSyncComponentCovers {
        pos = pos.immutable();
        tag = tag.copy();
    }

    public ResourceLocation entityTypeId() {
        return entityType;
    }

    public static PacketSyncComponentCovers of(BlockEntity owner, CompoundTag tag) {
        return new PacketSyncComponentCovers(
                owner.getBlockPos(), BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(owner.getType()), tag);
    }

    private static void encode(RegistryFriendlyByteBuf buf, PacketSyncComponentCovers packet) {
        buf.writeBlockPos(packet.pos);
        buf.writeResourceLocation(packet.entityType);
        buf.writeNbt(packet.tag);
    }

    private static PacketSyncComponentCovers decode(RegistryFriendlyByteBuf buf) {
        return new PacketSyncComponentCovers(
                buf.readBlockPos(), buf.readResourceLocation(), Objects.requireNonNull(buf.readNbt()));
    }

    @Override
    public Type<PacketSyncComponentCovers> type() {
        return TYPE;
    }

    public void apply(Level level) {
        if (level == null || !level.hasChunkAt(pos)) return;
        var owner = level.getBlockEntity(pos);
        if (owner != null && entityType.equals(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(owner.getType()))) {
            gregtech.content.cover.ComponentCoverFallback.read(owner, tag, level.registryAccess());
        }
    }

    public static void send(ServerPlayer player, PacketSyncComponentCovers packet) {
        PacketDistributor.sendToPlayer(player, packet);
    }
}
*///?} else {
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/** Cover-only sync preserves the native inventory/menu packet contract. */
public record PacketSyncComponentCovers(BlockPos pos, ResourceLocation entityType, CompoundTag tag) {
    public PacketSyncComponentCovers {
        pos = pos.immutable();
        tag = tag.copy();
    }

    /** Registry id of the owner block entity type. */
    public ResourceLocation entityTypeId() {
        return entityType;
    }

    public static PacketSyncComponentCovers of(BlockEntity owner, CompoundTag tag) {
        return new PacketSyncComponentCovers(
                owner.getBlockPos(), BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(owner.getType()), tag);
    }

    public static void encode(PacketSyncComponentCovers packet, FriendlyByteBuf buf) {
        buf.writeBlockPos(packet.pos);
        buf.writeResourceLocation(packet.entityType);
        buf.writeNbt(packet.tag);
    }

    public static PacketSyncComponentCovers decode(FriendlyByteBuf buf) {
        return new PacketSyncComponentCovers(
                buf.readBlockPos(), buf.readResourceLocation(), Objects.requireNonNull(buf.readNbt()));
    }

    public static void handle(PacketSyncComponentCovers packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT, () -> () -> gregtech.client.ComponentCoverFallbackRenderer.receive(packet)));
        context.get().setPacketHandled(true);
    }

    public static void send(ServerPlayer player, PacketSyncComponentCovers packet) {
        GTPackets.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }
}
//?}
