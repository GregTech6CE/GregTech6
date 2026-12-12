package gregtech.gametest;

import com.mojang.authlib.GameProfile;
import gregtech.content.recipe.StructureLayoutLifecycle;
import gregtech.network.PacketSyncStructureLayouts;
import io.netty.channel.embedded.EmbeddedChannel;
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
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class StructureLayoutSyncTests {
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
