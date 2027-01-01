package gregtech.gametest;

import com.mojang.authlib.GameProfile;
import gregtech.content.recipe.StructureLayoutLifecycle;
import gregtech.network.PacketSyncComponentCovers;
import gregtech.network.PacketSyncFluids;
import gregtech.network.PacketSyncMaterialForms;
import gregtech.network.PacketSyncStructureLayouts;
import gregtech.platform.neoforge.network.MachinePayloads;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundUpdateTagsPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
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
                        PacketSyncComponentCovers.ID, MachinePayloads.PROTOCOL, clientbound, false),
                new NegotiableNetworkComponent(PacketSyncFluids.ID, MachinePayloads.PROTOCOL, clientbound, false),
                new NegotiableNetworkComponent(
                        PacketSyncStructureLayouts.ID, MachinePayloads.PROTOCOL, clientbound, false),
                new NegotiableNetworkComponent(
                        PacketSyncMaterialForms.ID, MachinePayloads.PROTOCOL, clientbound, false));
        var legacyClient = List.of(
                new NegotiableNetworkComponent(PacketSyncComponentCovers.ID, "1", clientbound, false),
                new NegotiableNetworkComponent(PacketSyncFluids.ID, "2", clientbound, false),
                new NegotiableNetworkComponent(PacketSyncStructureLayouts.ID, "1", clientbound, false),
                new NegotiableNetworkComponent(PacketSyncMaterialForms.ID, "7", clientbound, false));
        var rejected = NetworkComponentNegotiator.negotiate(server, legacyClient);
        helper.assertTrue(!rejected.success(), "Legacy client payload versions must fail handshake negotiation");
        helper.assertTrue(
                rejected.failureReasons().containsKey(PacketSyncComponentCovers.ID)
                        && rejected.failureReasons().containsKey(PacketSyncFluids.ID)
                        && rejected.failureReasons().containsKey(PacketSyncStructureLayouts.ID)
                        && rejected.failureReasons().containsKey(PacketSyncMaterialForms.ID),
                "Every required GT6CE channel must report version mismatch against legacy clients");

        var missing = NetworkComponentNegotiator.negotiate(server, server.subList(0, server.size() - 1));
        helper.assertTrue(
                !missing.success() && missing.failureReasons().containsKey(PacketSyncMaterialForms.ID),
                "The client must support authoritative form decisions");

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

            StructureLayoutLifecycle.tags(true);
            helper.assertTrue(layoutPackets(channel) == 1, "Binding tags must not send layouts ahead of sync");
            players.reloadResources();
            helper.assertTrue(layoutPackets(channel) == 2, "Reload must send exactly one more layout packet");
            var order = new java.util.ArrayList<String>();
            for (var packet : channel.outboundMessages()) {
                if (packet instanceof ClientboundCustomPayloadPacket message
                        && message.payload() instanceof MachinePayloads.MaterialFormsPayload forms
                        && forms.data().offset() == 0) order.add("forms");
                if (packet instanceof ClientboundUpdateTagsPacket) order.add("tags");
                if (packet instanceof ClientboundUpdateRecipesPacket) order.add("recipes");
            }
            helper.assertTrue(
                    order.equals(List.of("forms", "tags", "recipes", "forms", "tags", "recipes")),
                    "Expected login and reload decisions before vanilla play packets, got " + order);
        } finally {
            players.remove(player);
            channel.finishAndReleaseAll();
        }
        helper.succeed();
    }

    private static long layoutPackets(EmbeddedChannel channel) {
        return channel.outboundMessages().stream()
                .filter(packet -> packet instanceof ClientboundCustomPayloadPacket message
                        && message.payload() instanceof MachinePayloads.StructureLayoutsPayload)
                .count();
    }
}
