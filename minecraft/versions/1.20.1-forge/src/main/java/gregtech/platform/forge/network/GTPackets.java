package gregtech.platform.forge.network;

import gregtech.GregTech;
import gregtech.network.PacketSetCreativeTankFluid;
import gregtech.network.PacketSyncComponentCovers;
import gregtech.network.PacketSyncFluids;
import gregtech.network.PacketSyncMaterialForms;
import gregtech.network.PacketSyncOreGeneration;
import gregtech.network.PacketSyncStructureLayouts;
import gregtech.network.PacketTransport;
import gregtech.network.PacketUpdateCreativeEnergy;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class GTPackets {
    private GTPackets() {}

    /** Bumped on breaking mod/recipe network format changes; rejects mismatched clients at handshake. */
    public static final String PROTOCOL = "9";

    public static final SimpleChannel CHANNEL =
            NetworkRegistry.newSimpleChannel(GregTech.id("main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private static final String ORE_GENERATION_PROTOCOL = "4";
    public static final SimpleChannel ORE_GENERATION = NetworkRegistry.newSimpleChannel(
            GregTech.id("ore_generation"),
            () -> ORE_GENERATION_PROTOCOL,
            NetworkRegistry.acceptMissingOr(ORE_GENERATION_PROTOCOL::equals),
            NetworkRegistry.acceptMissingOr(ORE_GENERATION_PROTOCOL::equals));

    private static int packetId;

    public static void register() {
        CHANNEL.registerMessage(
                packetId++,
                PacketSyncComponentCovers.class,
                PacketSyncComponentCovers::encode,
                PacketSyncComponentCovers::decode,
                GTPackets::handleComponentCovers,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(
                packetId++,
                PacketSyncFluids.class,
                PacketSyncFluids::encode,
                PacketSyncFluids::decode,
                GTPackets::handleFluids,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(
                packetId++,
                PacketSyncStructureLayouts.class,
                PacketSyncStructureLayouts::encode,
                PacketSyncStructureLayouts::decode,
                GTPackets::handleStructureLayouts,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(
                packetId++,
                PacketSetCreativeTankFluid.class,
                PacketSetCreativeTankFluid::encode,
                PacketSetCreativeTankFluid::decode,
                GTPackets::handleSetCreativeTankFluid,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(
                packetId++,
                PacketSyncMaterialForms.class,
                PacketSyncMaterialForms::encode,
                PacketSyncMaterialForms::decode,
                GTPackets::handleMaterialForms,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(
                packetId++,
                PacketUpdateCreativeEnergy.class,
                PacketUpdateCreativeEnergy::encode,
                PacketUpdateCreativeEnergy::decode,
                GTPackets::handleUpdateCreativeEnergy,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        ORE_GENERATION.registerMessage(
                0,
                PacketSyncOreGeneration.class,
                PacketSyncOreGeneration::encode,
                PacketSyncOreGeneration::decode,
                GTPackets::handleOreGeneration,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        PacketTransport.bind(new ForgeTransport());
    }

    private static void handleComponentCovers(
            PacketSyncComponentCovers packet, Supplier<NetworkEvent.Context> context) {
        context.get()
                .enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                        Dist.CLIENT, () -> () -> gregtech.client.ComponentCoverFallbackRenderer.receive(packet)));
        context.get().setPacketHandled(true);
    }

    private static void handleFluids(PacketSyncFluids packet, Supplier<NetworkEvent.Context> context) {
        context.get()
                .enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                        Dist.CLIENT, () -> () -> gregtech.platform.forge.client.MachineFluidClientSync.accept(packet)));
        context.get().setPacketHandled(true);
    }

    private static void handleStructureLayouts(
            PacketSyncStructureLayouts packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> packet.apply()));
        context.get().setPacketHandled(true);
    }

    private static void handleMaterialForms(PacketSyncMaterialForms packet, Supplier<NetworkEvent.Context> context) {
        var network = context.get();
        network.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT,
                () -> () -> gregtech.client.MachineRecipeClient.forms(network.getNetworkManager(), packet)));
        network.setPacketHandled(true);
    }

    private static void handleOreGeneration(PacketSyncOreGeneration packet, Supplier<NetworkEvent.Context> context) {
        var network = context.get();
        network.enqueueWork(packet::apply);
        network.setPacketHandled(true);
    }

    private static void handleSetCreativeTankFluid(
            PacketSetCreativeTankFluid packet, Supplier<NetworkEvent.Context> context) {
        var network = context.get();
        ServerPlayer sender = network.getSender();
        network.enqueueWork(() -> packet.apply(sender));
        network.setPacketHandled(true);
    }

    private static void handleUpdateCreativeEnergy(
            PacketUpdateCreativeEnergy packet, Supplier<NetworkEvent.Context> context) {
        var network = context.get();
        ServerPlayer sender = network.getSender();
        network.enqueueWork(() -> packet.apply(sender));
        network.setPacketHandled(true);
    }

    private static final class ForgeTransport implements PacketTransport {
        @Override
        public void sendComponentCovers(ServerPlayer player, PacketSyncComponentCovers packet) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }

        @Override
        public void sendFluids(ServerPlayer player, PacketSyncFluids packet) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }

        @Override
        public void sendMaterialForms(ServerPlayer player, PacketSyncMaterialForms packet) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }

        @Override
        public void sendOreGeneration(ServerPlayer player, PacketSyncOreGeneration packet) {
            if (ORE_GENERATION.isRemotePresent(player.connection.connection)) {
                ORE_GENERATION.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }
        }

        @Override
        public void sendStructureLayouts(ServerPlayer player, PacketSyncStructureLayouts packet) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }

        @Override
        public void sendSetCreativeTankFluid(PacketSetCreativeTankFluid packet) {
            CHANNEL.sendToServer(packet);
        }

        @Override
        public void sendUpdateCreativeEnergy(PacketUpdateCreativeEnergy packet) {
            CHANNEL.sendToServer(packet);
        }
    }
}
