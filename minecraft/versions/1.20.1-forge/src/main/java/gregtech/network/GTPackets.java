package gregtech.network;

import gregtech.GregTech;
import java.util.Optional;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class GTPackets {
    private GTPackets() {}

    private static final String PROTOCOL = "5";
    public static final SimpleChannel CHANNEL =
            NetworkRegistry.newSimpleChannel(GregTech.id("main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private static final String ORE_GENERATION_PROTOCOL = "1";
    public static final SimpleChannel ORE_GENERATION = NetworkRegistry.newSimpleChannel(
            GregTech.id("ore_generation"),
            () -> ORE_GENERATION_PROTOCOL,
            NetworkRegistry.acceptMissingOr(ORE_GENERATION_PROTOCOL::equals),
            NetworkRegistry.acceptMissingOr(ORE_GENERATION_PROTOCOL::equals));
    public static final SimpleChannel ADVANCED_CRAFTING = NetworkRegistry.newSimpleChannel(
            GregTech.id("advanced_crafting_fill"),
            () -> "1",
            NetworkRegistry.acceptMissingOr("1"),
            NetworkRegistry.acceptMissingOr("1"));

    private static int packetId;

    public static void register() {
        ADVANCED_CRAFTING.registerMessage(
                0,
                PacketFillAdvancedCrafting.class,
                (packet, buffer) -> PacketFillAdvancedCrafting.write(buffer, packet),
                PacketFillAdvancedCrafting::read,
                (packet, contextSupplier) -> {
                    var context = contextSupplier.get();
                    context.enqueueWork(() -> {
                        var player = context.getSender();
                        if (player != null) packet.apply(player);
                    });
                    context.setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(
                packetId++,
                PacketSyncComponentCovers.class,
                PacketSyncComponentCovers::encode,
                PacketSyncComponentCovers::decode,
                PacketSyncComponentCovers::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(
                packetId++,
                PacketSyncFluids.class,
                PacketSyncFluids::encode,
                PacketSyncFluids::decode,
                PacketSyncFluids::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(
                packetId++,
                PacketSyncStructureLayouts.class,
                PacketSyncStructureLayouts::encode,
                PacketSyncStructureLayouts::decode,
                PacketSyncStructureLayouts::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        ORE_GENERATION.registerMessage(
                0,
                PacketSyncOreGeneration.class,
                PacketSyncOreGeneration::encode,
                PacketSyncOreGeneration::decode,
                PacketSyncOreGeneration::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
}
