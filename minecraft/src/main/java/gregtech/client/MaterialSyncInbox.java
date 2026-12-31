package gregtech.client;

import gregtech.api.material.form.MaterialForm;
import gregtech.network.PacketSyncMaterialForms;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;

/** Client thread only. One ordered play connection carries the batches, recipes and tags. */
final class MaterialSyncInbox {
    record Ready(long generation, boolean degraded, Map<ResourceLocation, Optional<MaterialForm>> entries) {}

    private Connection connection;
    private long generation = -1;
    private boolean degraded;
    private boolean recipes;
    private boolean tags;
    private int total;
    private Map<ResourceLocation, Optional<MaterialForm>> pending;

    void receive(@Nullable Connection active, Connection sender, PacketSyncMaterialForms packet) {
        if (active != sender || sender.isMemoryConnection()) return;
        boolean login = sender != connection;
        if (login || packet.generation() > generation) {
            if (packet.offset() != 0) throw new IllegalArgumentException("Missing initial material form batch");
            connection = sender;
            generation = packet.generation();
            degraded = packet.degraded();
            total = packet.total();
            recipes = false;
            tags = false;
            pending = new LinkedHashMap<>();
        }
        if (packet.generation() < generation || pending == null) return;
        if (degraded != packet.degraded() || total != packet.total() || packet.offset() != pending.size())
            throw new IllegalArgumentException("Inconsistent material form batch");
        packet.entries().forEach((item, form) -> {
            if (pending.put(item, form) != null) throw new IllegalArgumentException("Duplicate material form " + item);
        });
    }

    boolean waitingForTags() {
        return pending != null && recipes && !tags;
    }

    @Nullable
    Ready recipes(Connection sender) {
        if (sender != connection) return null;
        recipes = true;
        return takeReady();
    }

    @Nullable
    Ready tags(Connection sender) {
        if (sender != connection) return null;
        tags = true;
        return takeReady();
    }

    /** Both loaders send all GT batches before either vanilla play event. */
    private @Nullable Ready takeReady() {
        if (pending == null || !recipes || !tags) return null;
        if (pending.size() != total) throw new IllegalStateException("Incomplete material form sync");
        var ready = new Ready(generation, degraded, Map.copyOf(pending));
        pending = null;
        return ready;
    }

    boolean disconnect(@Nullable Connection closing) {
        if (connection == null || (closing != null && closing != connection)) return false;
        connection = null;
        pending = null;
        generation = -1;
        return true;
    }
}
