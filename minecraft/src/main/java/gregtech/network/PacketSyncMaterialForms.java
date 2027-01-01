package gregtech.network;

import static gregtech.engine.material.PackFormOverrides.MAX_KEY;
import static gregtech.engine.material.PackFormOverrides.MAX_ROLES;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialForm;
import gregtech.content.recipe.MachineRecipeOverlay;
import gregtech.engine.material.MaterialGeneration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

/** Required server decisions, including exclusions. The wire contains values, never runtime extractors. */
public record PacketSyncMaterialForms(
        long generation,
        boolean degraded,
        int offset,
        int total,
        Map<ResourceLocation, Optional<MaterialForm>> entries) {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt6ce", "sync_material_forms");

    // All keys are ASCII. Even 48 items with 32 pairs of maximum-length keys fit below 1 MiB.
    private static final int MAX_ENTRIES = 48;

    public PacketSyncMaterialForms {
        entries = Map.copyOf(entries);
        if (generation < 0
                || offset < 0
                || offset > total
                || entries.size() > total - offset
                || entries.size() > MAX_ENTRIES
                || (entries.isEmpty() && total != 0)) throw new IllegalArgumentException("Invalid material form batch");
    }

    public static void sync(@Nullable ServerPlayer player, PlayerList players) {
        if (player == null && players.getPlayers().isEmpty()) return;
        var entries = new TreeMap<ResourceLocation, Optional<MaterialForm>>();
        MaterialGeneration.publishedOverrides()
                .decisions()
                .forEach((item, form) ->
                        entries.put(BuiltInRegistries.ITEM.getKey(item), form.map(identity -> identity.value())));
        split(
                MachineRecipeOverlay.generation(),
                MachineRecipeOverlay.lastResult().failed(),
                entries,
                packet -> {
                    if (player != null) packet.send(player);
                    else players.getPlayers().forEach(packet::send);
                });
        if (player != null && player.connection != null) PacketTransport.get().refreshLoginTags(player);
    }

    private void send(ServerPlayer player) {
        if (player.connection != null) PacketTransport.get().sendMaterialForms(player, this);
    }

    static void split(
            long generation,
            boolean degraded,
            Map<ResourceLocation, Optional<MaterialForm>> entries,
            Consumer<PacketSyncMaterialForms> send) {
        var iterator = entries.entrySet().iterator();
        int offset = 0;
        // An empty batch removes the preceding generation's overrides.
        do {
            var batch = new LinkedHashMap<ResourceLocation, Optional<MaterialForm>>();
            while (iterator.hasNext() && batch.size() < MAX_ENTRIES) {
                var entry = iterator.next();
                batch.put(entry.getKey(), entry.getValue());
            }
            send.accept(new PacketSyncMaterialForms(generation, degraded, offset, entries.size(), batch));
            offset += batch.size();
        } while (iterator.hasNext());
    }

    public static void encode(PacketSyncMaterialForms packet, FriendlyByteBuf buf) {
        buf.writeVarLong(packet.generation());
        buf.writeBoolean(packet.degraded());
        buf.writeVarInt(packet.offset());
        buf.writeVarInt(packet.total());
        buf.writeVarInt(packet.entries().size());
        packet.entries().forEach((id, form) -> {
            buf.writeUtf(id.toString(), MAX_KEY);
            buf.writeBoolean(form.isPresent());
            form.ifPresent(value -> writeForm(buf, value));
        });
    }

    private static void writeForm(FriendlyByteBuf buf, MaterialForm form) {
        buf.writeUtf(form.form().name(), MAX_KEY);
        buf.writeUtf(form.primary().name(), MAX_KEY);
        if (form.roles().size() > MAX_ROLES) throw new IllegalArgumentException("Too many material form roles");
        buf.writeVarInt(form.roles().size());
        form.roles().forEach((role, value) -> {
            buf.writeUtf(role.toString(), MAX_KEY);
            if (value instanceof MaterialForm.MaterialRef ref) {
                buf.writeByte(0);
                buf.writeUtf(ref.material().name(), MAX_KEY);
            } else if (value instanceof MaterialForm.IdRef ref) {
                buf.writeByte(1);
                buf.writeUtf(ref.id().toString(), MAX_KEY);
            } else throw new IllegalArgumentException("Unknown material form role type");
        });
    }

    public static PacketSyncMaterialForms decode(FriendlyByteBuf buf) {
        long generation = buf.readVarLong();
        boolean degraded = buf.readBoolean();
        int offset = buf.readVarInt();
        int total = buf.readVarInt();
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_ENTRIES) throw new IllegalArgumentException("Invalid material form batch size");
        var entries = new LinkedHashMap<ResourceLocation, Optional<MaterialForm>>();
        for (int i = 0; i < count; i++) {
            var id = readId(buf);
            Optional<MaterialForm> form = buf.readBoolean() ? Optional.of(readForm(buf)) : Optional.empty();
            if (entries.put(id, form) != null) throw new IllegalArgumentException("Duplicate material form " + id);
        }
        return new PacketSyncMaterialForms(generation, degraded, offset, total, entries);
    }

    private static MaterialForm readForm(FriendlyByteBuf buf) {
        var form = new FormKey(buf.readUtf(MAX_KEY));
        var primary = new MaterialKey(buf.readUtf(MAX_KEY));
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_ROLES) throw new IllegalArgumentException("Invalid material form role count");
        var roles = new LinkedHashMap<DataKey, MaterialForm.RoleValue>();
        for (int i = 0; i < count; i++) {
            var key = readKey(buf);
            MaterialForm.RoleValue value = switch (buf.readUnsignedByte()) {
                case 0 -> new MaterialForm.MaterialRef(new MaterialKey(buf.readUtf(MAX_KEY)));
                case 1 -> new MaterialForm.IdRef(readKey(buf));
                default -> throw new IllegalArgumentException("Unknown material form role type");
            };
            if (roles.put(key, value) != null)
                throw new IllegalArgumentException("Duplicate material form role " + key);
        }
        return new MaterialForm(form, primary, roles);
    }

    private static DataKey readKey(FriendlyByteBuf buf) {
        var id = readId(buf);
        return new DataKey(id.getNamespace(), id.getPath());
    }

    private static ResourceLocation readId(FriendlyByteBuf buf) {
        var raw = buf.readUtf(MAX_KEY);
        var id = ResourceLocation.tryParse(raw);
        if (id == null || id.getPath().isEmpty() || !id.toString().equals(raw))
            throw new IllegalArgumentException("Invalid material form ID: " + raw);
        return id;
    }
}
