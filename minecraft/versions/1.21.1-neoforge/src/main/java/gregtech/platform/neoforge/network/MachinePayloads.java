package gregtech.platform.neoforge.network;

import gregtech.network.PacketSetCreativeTankFluid;
import gregtech.network.PacketSyncComponentCovers;
import gregtech.network.PacketSyncFluids;
import gregtech.network.PacketSyncMaterialForms;
import gregtech.network.PacketSyncOreGeneration;
import gregtech.network.PacketSyncStructureLayouts;
import gregtech.network.PacketTransport;
import gregtech.network.PacketUpdateCreativeEnergy;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Common registration avoids loading client renderer/screen classes on dedicated servers. */
public final class MachinePayloads {
    private MachinePayloads() {}

    /** Bumped on breaking mod/recipe network format changes; rejects mismatched clients at handshake. */
    public static final String PROTOCOL = "9";

    public record ComponentCoversPayload(PacketSyncComponentCovers data) implements CustomPacketPayload {
        public static final Type<ComponentCoversPayload> TYPE = new Type<>(PacketSyncComponentCovers.ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, ComponentCoversPayload> STREAM_CODEC = StreamCodec.of(
                (buf, payload) -> PacketSyncComponentCovers.encode(payload.data(), buf),
                buf -> new ComponentCoversPayload(PacketSyncComponentCovers.decode(buf)));

        @Override
        public Type<ComponentCoversPayload> type() {
            return TYPE;
        }
    }

    public record FluidsPayload(PacketSyncFluids data) implements CustomPacketPayload {
        public static final Type<FluidsPayload> TYPE = new Type<>(PacketSyncFluids.ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, FluidsPayload> STREAM_CODEC = StreamCodec.of(
                (buf, payload) -> PacketSyncFluids.encode(payload.data(), buf),
                buf -> new FluidsPayload(PacketSyncFluids.decode(buf)));

        @Override
        public Type<FluidsPayload> type() {
            return TYPE;
        }
    }

    public record StructureLayoutsPayload(PacketSyncStructureLayouts data) implements CustomPacketPayload {
        public static final Type<StructureLayoutsPayload> TYPE = new Type<>(PacketSyncStructureLayouts.ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, StructureLayoutsPayload> STREAM_CODEC = StreamCodec.of(
                (buf, payload) -> PacketSyncStructureLayouts.encode(payload.data(), buf),
                buf -> new StructureLayoutsPayload(PacketSyncStructureLayouts.decode(buf)));

        @Override
        public Type<StructureLayoutsPayload> type() {
            return TYPE;
        }
    }

    public record MaterialFormsPayload(PacketSyncMaterialForms data) implements CustomPacketPayload {
        public static final Type<MaterialFormsPayload> TYPE = new Type<>(PacketSyncMaterialForms.ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, MaterialFormsPayload> STREAM_CODEC = StreamCodec.of(
                (buf, payload) -> PacketSyncMaterialForms.encode(payload.data(), buf),
                buf -> new MaterialFormsPayload(PacketSyncMaterialForms.decode(buf)));

        @Override
        public Type<MaterialFormsPayload> type() {
            return TYPE;
        }
    }

    public record OreGenerationPayload(PacketSyncOreGeneration data) implements CustomPacketPayload {
        public static final Type<OreGenerationPayload> TYPE = new Type<>(PacketSyncOreGeneration.ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, OreGenerationPayload> STREAM_CODEC = StreamCodec.of(
                (buf, payload) -> PacketSyncOreGeneration.encode(payload.data(), buf),
                buf -> new OreGenerationPayload(PacketSyncOreGeneration.decode(buf)));

        @Override
        public Type<OreGenerationPayload> type() {
            return TYPE;
        }
    }

    public record SetCreativeTankFluidPayload(PacketSetCreativeTankFluid data) implements CustomPacketPayload {
        public static final Type<SetCreativeTankFluidPayload> TYPE = new Type<>(PacketSetCreativeTankFluid.ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, SetCreativeTankFluidPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, payload) -> PacketSetCreativeTankFluid.encode(payload.data(), buf),
                        buf -> new SetCreativeTankFluidPayload(PacketSetCreativeTankFluid.decode(buf)));

        @Override
        public Type<SetCreativeTankFluidPayload> type() {
            return TYPE;
        }
    }

    public record UpdateCreativeEnergyPayload(PacketUpdateCreativeEnergy data) implements CustomPacketPayload {
        public static final Type<UpdateCreativeEnergyPayload> TYPE = new Type<>(PacketUpdateCreativeEnergy.ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, UpdateCreativeEnergyPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, payload) -> PacketUpdateCreativeEnergy.encode(payload.data(), buf),
                        buf -> new UpdateCreativeEnergyPayload(PacketUpdateCreativeEnergy.decode(buf)));

        @Override
        public Type<UpdateCreativeEnergyPayload> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var required = event.registrar(PROTOCOL);
        required.playToClient(
                ComponentCoversPayload.TYPE,
                ComponentCoversPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> payload.data().apply(context.player().level())));
        required.playToClient(
                FluidsPayload.TYPE,
                FluidsPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> payload.data().apply(context.player().containerMenu)));
        required.playToClient(
                StructureLayoutsPayload.TYPE,
                StructureLayoutsPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> payload.data().apply()));
        required.playToClient(
                MaterialFormsPayload.TYPE,
                MaterialFormsPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> gregtech.client.MachineRecipeClient.forms(context.connection(), payload.data())));
        required.playToServer(
                SetCreativeTankFluidPayload.TYPE,
                SetCreativeTankFluidPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer serverPlayer) {
                        payload.data().apply(serverPlayer);
                    }
                }));
        required.playToServer(
                UpdateCreativeEnergyPayload.TYPE,
                UpdateCreativeEnergyPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer serverPlayer) {
                        payload.data().apply(serverPlayer);
                    }
                }));
        event.registrar("4")
                .optional()
                .playToClient(
                        OreGenerationPayload.TYPE,
                        OreGenerationPayload.STREAM_CODEC,
                        (payload, context) ->
                                context.enqueueWork(() -> payload.data().apply()));
    }

    public static PacketTransport transport() {
        return new NeoTransport();
    }

    private static final class NeoTransport implements PacketTransport {
        @Override
        public void sendComponentCovers(ServerPlayer player, PacketSyncComponentCovers packet) {
            PacketDistributor.sendToPlayer(player, new ComponentCoversPayload(packet));
        }

        @Override
        public void sendFluids(ServerPlayer player, PacketSyncFluids packet) {
            PacketDistributor.sendToPlayer(player, new FluidsPayload(packet));
        }

        @Override
        public void refreshLoginTags(ServerPlayer player) {
            // Configuration can span a reload while the player waits at the resource pack prompt.
            if (player.connection.getConnection().isMemoryConnection()) return;
            var tags = net.minecraft.tags.TagNetworkSerialization.serializeTagsToNetwork(player.server.registries());
            player.connection.send(new net.minecraft.network.protocol.common.ClientboundUpdateTagsPacket(tags));
        }

        @Override
        public void sendMaterialForms(ServerPlayer player, PacketSyncMaterialForms packet) {
            if (NetworkRegistry.hasChannel(player.connection, MaterialFormsPayload.TYPE.id())) {
                PacketDistributor.sendToPlayer(player, new MaterialFormsPayload(packet));
            }
        }

        @Override
        public void sendOreGeneration(ServerPlayer player, PacketSyncOreGeneration packet) {
            if (NetworkRegistry.hasChannel(player.connection, OreGenerationPayload.TYPE.id())) {
                PacketDistributor.sendToPlayer(player, new OreGenerationPayload(packet));
            }
        }

        @Override
        public void sendStructureLayouts(ServerPlayer player, PacketSyncStructureLayouts packet) {
            if (player.connection != null
                    && NetworkRegistry.hasChannel(player.connection, StructureLayoutsPayload.TYPE.id())) {
                PacketDistributor.sendToPlayer(player, new StructureLayoutsPayload(packet));
            }
        }

        @Override
        public void sendSetCreativeTankFluid(PacketSetCreativeTankFluid packet) {
            PacketDistributor.sendToServer(new SetCreativeTankFluidPayload(packet));
        }

        @Override
        public void sendUpdateCreativeEnergy(PacketUpdateCreativeEnergy packet) {
            PacketDistributor.sendToServer(new UpdateCreativeEnergyPayload(packet));
        }
    }
}
