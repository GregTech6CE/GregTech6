package gregtech.network;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Common registration avoids loading client renderer/screen classes on dedicated servers. */
public final class MachinePayloads {
    private MachinePayloads() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToClient(
                        PacketSyncComponentCovers.TYPE,
                        PacketSyncComponentCovers.STREAM_CODEC,
                        (packet, context) -> context.enqueueWork(
                                () -> packet.apply(context.player().level())));
        event.registrar("2")
                .playToClient(
                        PacketSyncFluids.TYPE,
                        PacketSyncFluids.STREAM_CODEC,
                        (packet, context) -> context.enqueueWork(() -> packet.apply(context.player().containerMenu)));
        event.registrar("1")
                .playToClient(
                        PacketSyncStructureLayouts.TYPE,
                        PacketSyncStructureLayouts.STREAM_CODEC,
                        (packet, context) -> context.enqueueWork(packet::apply));
        event.registrar("1")
                .optional()
                .playToClient(
                        PacketSyncOreGeneration.TYPE,
                        PacketSyncOreGeneration.STREAM_CODEC,
                        (packet, context) -> context.enqueueWork(packet::apply));
        event.registrar("1")
                .optional()
                .playToServer(
                        PacketFillAdvancedCrafting.TYPE, PacketFillAdvancedCrafting.STREAM_CODEC, (packet, context) -> {
                            if (context.player() instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                                packet.apply(serverPlayer);
                        });
    }
}
