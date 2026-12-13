package gregtech.network;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Common registration avoids loading client renderer/screen classes on dedicated servers. */
public final class MachinePayloads {
    private MachinePayloads() {}

    /** Bumped on breaking mod/recipe network format changes; rejects mismatched clients at handshake. */
    public static final String PROTOCOL = "6";

    public static void register(RegisterPayloadHandlersEvent event) {
        var required = event.registrar(PROTOCOL);
        required.playToClient(
                PacketSyncComponentCovers.TYPE,
                PacketSyncComponentCovers.STREAM_CODEC,
                (packet, context) ->
                        context.enqueueWork(() -> packet.apply(context.player().level())));
        required.playToClient(
                PacketSyncFluids.TYPE,
                PacketSyncFluids.STREAM_CODEC,
                (packet, context) -> context.enqueueWork(() -> packet.apply(context.player().containerMenu)));
        required.playToClient(
                PacketSyncStructureLayouts.TYPE,
                PacketSyncStructureLayouts.STREAM_CODEC,
                (packet, context) -> context.enqueueWork(packet::apply));
        event.registrar("4")
                .optional()
                .playToClient(
                        PacketSyncOreGeneration.TYPE,
                        PacketSyncOreGeneration.STREAM_CODEC,
                        (packet, context) -> context.enqueueWork(packet::apply));
    }
}
