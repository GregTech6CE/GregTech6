package gregtech.gametest;

import com.mojang.authlib.GameProfile;
import gregtech.content.recipe.StructureLayoutLifecycle;
import gregtech.network.MachinePayloads;
import gregtech.network.PacketSyncComponentCovers;
import gregtech.network.PacketSyncFluids;
import gregtech.network.PacketSyncStructureLayouts;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.negotiation.NegotiableNetworkComponent;
import net.neoforged.neoforge.network.negotiation.NetworkComponentNegotiator;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class StructureLayoutSyncTests {
    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void legacyClientPayloadVersionsAreRejected(GameTestHelper helper) {
        var clientbound = Optional.of(PacketFlow.CLIENTBOUND);
        var server = List.of(
                new NegotiableNetworkComponent(
                        PacketSyncComponentCovers.TYPE.id(), MachinePayloads.PROTOCOL, clientbound, false),
                new NegotiableNetworkComponent(
                        PacketSyncFluids.TYPE.id(), MachinePayloads.PROTOCOL, clientbound, false),
                new NegotiableNetworkComponent(
                        PacketSyncStructureLayouts.TYPE.id(), MachinePayloads.PROTOCOL, clientbound, false));
        var legacyClient = List.of(
                new NegotiableNetworkComponent(PacketSyncComponentCovers.TYPE.id(), "1", clientbound, false),
                new NegotiableNetworkComponent(PacketSyncFluids.TYPE.id(), "2", clientbound, false),
                new NegotiableNetworkComponent(PacketSyncStructureLayouts.TYPE.id(), "1", clientbound, false));
        var rejected = NetworkComponentNegotiator.negotiate(server, legacyClient);
        helper.assertTrue(!rejected.success(), "Legacy client payload versions must fail handshake negotiation");
        helper.assertTrue(
                rejected.failureReasons().containsKey(PacketSyncComponentCovers.TYPE.id())
                        && rejected.failureReasons().containsKey(PacketSyncFluids.TYPE.id())
                        && rejected.failureReasons().containsKey(PacketSyncStructureLayouts.TYPE.id()),
                "Every required GT6CE channel must report version mismatch against legacy clients");

        var matching = NetworkComponentNegotiator.negotiate(server, server);
        helper.assertTrue(matching.success(), "Matching protocol versions must pass handshake negotiation");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void oneLayoutPacketPerLoginAndReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        var players = server.getPlayerList();
        var profile = new GameProfile(UUID.randomUUID(), "layout-test");
        var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        try {
            players.placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
            helper.assertTrue(layoutPackets(channel) == 1, "Login must send exactly one layout packet");

            StructureLayoutLifecycle.tags(new TagsUpdatedEvent(server.registryAccess(), false, false));
            helper.assertTrue(layoutPackets(channel) == 1, "Binding tags must not send layouts ahead of sync");
            players.reloadResources();
            helper.assertTrue(layoutPackets(channel) == 2, "Reload must send exactly one more layout packet");
        } finally {
            players.remove(player);
            channel.finishAndReleaseAll();
        }
        helper.succeed();
    }

    private static long layoutPackets(EmbeddedChannel channel) {
        return channel.outboundMessages().stream()
                .filter(packet -> packet instanceof ClientboundCustomPayloadPacket message
                        && message.payload() instanceof PacketSyncStructureLayouts)
                .count();
    }
}
