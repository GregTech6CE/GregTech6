package gregtech.network;

import gregtech.content.multiblock.StructureLayoutOverlayRuntime;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Server to client: addon structure layouts that replace the startup baseline. */
public record PacketSyncStructureLayouts(Map<String, String> layouts) {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt6ce", "sync_structure_layouts");

    public static void encode(PacketSyncStructureLayouts packet, FriendlyByteBuf buf) {
        StructureLayoutSync.write(buf, packet.layouts);
    }

    public static PacketSyncStructureLayouts decode(FriendlyByteBuf buf) {
        return new PacketSyncStructureLayouts(StructureLayoutSync.read(buf));
    }

    public void apply() {
        gregtech.client.StructureLayoutClient.accept(this);
    }

    public static void send(ServerPlayer player) {
        if (player.connection == null) return;
        PacketTransport.get()
                .sendStructureLayouts(
                        player, new PacketSyncStructureLayouts(StructureLayoutOverlayRuntime.documents()));
    }

    public static void send(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) send(player);
    }
}
