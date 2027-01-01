package gregtech.network;

import java.util.Objects;
import net.minecraft.server.level.ServerPlayer;

/** Node-supplied wire transport for shared GregTech sync packets. */
public interface PacketTransport {
    void sendComponentCovers(ServerPlayer player, PacketSyncComponentCovers packet);

    void sendFluids(ServerPlayer player, PacketSyncFluids packet);

    void sendMaterialForms(ServerPlayer player, PacketSyncMaterialForms packet);

    /** Forge already sends a play tag packet on login. */
    default void refreshLoginTags(ServerPlayer player) {}

    void sendOreGeneration(ServerPlayer player, PacketSyncOreGeneration packet);

    void sendStructureLayouts(ServerPlayer player, PacketSyncStructureLayouts packet);

    void sendSetCreativeTankFluid(PacketSetCreativeTankFluid packet);

    void sendUpdateCreativeEnergy(PacketUpdateCreativeEnergy packet);

    static void bind(PacketTransport transport) {
        Holder.bind(transport);
    }

    static PacketTransport get() {
        return Holder.get();
    }

    final class Holder {
        private static volatile PacketTransport instance;

        private Holder() {}

        private static synchronized void bind(PacketTransport transport) {
            Objects.requireNonNull(transport, "packet transport");
            if (instance != null) {
                throw new IllegalStateException("PacketTransport is already bound");
            }
            instance = transport;
        }

        private static PacketTransport get() {
            PacketTransport current = instance;
            if (current == null) {
                throw new IllegalStateException("PacketTransport is not bound");
            }
            return current;
        }
    }
}
