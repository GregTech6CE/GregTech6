package gregtech.engine.material;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.mojang.logging.LogUtils;
import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialForm;
import gregtech.engine.material.form.FormResolution;
import gregtech.engine.material.form.FormResolution.Declaration;
import gregtech.engine.material.form.FormResolution.Priority;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;

/** Server-resolved inputs to the next generation. Empty values shadow lower-priority declarations. */
public final class PackFormOverrides {
    public static final int MAX_ROLES = 32;
    public static final int MAX_KEY = 256;
    private static final String DIRECTORY = "gt6ce_forms";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile Map<Item, Optional<FormIdentity>> decisions = Map.of();

    private PackFormOverrides() {}

    public static Map<Item, Optional<FormIdentity>> current() {
        return decisions;
    }

    public static void receive(Map<Item, Optional<FormIdentity>> overrides) {
        decisions = Map.copyOf(overrides);
    }

    public static void load(ResourceManager resources) {
        var files = resources.listResources(DIRECTORY, id -> id.getPath().endsWith(".json"));
        var declarations = new LinkedHashMap<Item, List<Declaration<FormIdentity>>>();
        new TreeMap<>(files).forEach((path, resource) -> {
            var source = resource.sourcePackId() + "/" + path;
            var target = target(path);
            var item = target == null ? Items.AIR : BuiltInRegistries.ITEM.get(target);
            if (item == Items.AIR) {
                LOGGER.warn("Unregistered or invalid form target in {}", source);
                return;
            }
            var origin = ItemMaterialForms.registeredOrigin(item);
            if (origin != null && origin != ItemMaterialForms.Origin.UNIFICATION) {
                LOGGER.warn("Ignoring {} for {}: explicit binding from {}", source, target, origin);
                return;
            }
            Optional<FormIdentity> binding;
            try (var reader = resource.openAsReader()) {
                binding = parse(reader);
            } catch (IOException | RuntimeException failure) {
                LOGGER.warn("Excluding {}: invalid {}: {}", target, source, failure.getMessage());
                binding = Optional.empty();
            }
            declarations
                    .computeIfAbsent(item, ignored -> new ArrayList<>())
                    .add(new Declaration<>(Priority.PACK_OVERRIDE, source, binding));
        });
        var result = new LinkedHashMap<Item, Optional<FormIdentity>>();
        declarations.forEach((item, choices) -> {
            var resolved = FormResolution.resolve(choices);
            if (resolved.conflict())
                LOGGER.warn(
                        "Excluding {}: conflicting forms from {}",
                        BuiltInRegistries.ITEM.getKey(item),
                        resolved.sources());
            result.put(item, resolved.binding());
        });
        receive(result);
    }

    /** The target survives even a syntax error in the document. */
    static ResourceLocation target(ResourceLocation path) {
        var raw = path.getPath();
        if (!raw.startsWith(DIRECTORY + "/") || !raw.endsWith(".json")) return null;
        var name = raw.substring(DIRECTORY.length() + 1, raw.length() - 5);
        int slash = name.indexOf('/');
        if (slash < 1 || slash == name.length() - 1 || name.length() > MAX_KEY) return null;
        return ResourceLocation.tryParse(name.substring(0, slash) + ":" + name.substring(slash + 1));
    }

    /** Read fields directly: a JSON object tree would silently replace duplicate role keys. */
    static Optional<FormIdentity> parse(Reader source) throws IOException {
        var reader = new JsonReader(source);
        reader.beginObject();
        Optional<FormIdentity> result = switch (reader.nextName()) {
            case "exclude" -> {
                if (!reader.nextBoolean()) throw new IllegalArgumentException("Expected exclude: true");
                yield Optional.empty();
            }
            case "bind" -> Optional.of(readBinding(reader));
            default -> throw new IllegalArgumentException("Expected bind or exclude");
        };
        reader.endObject();
        if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("Trailing form data");
        return result;
    }

    private static FormIdentity readBinding(JsonReader reader) throws IOException {
        FormKey form = null;
        MaterialKey primary = null;
        Map<DataKey, MaterialForm.RoleValue> roles = null;
        reader.beginObject();
        while (reader.hasNext()) {
            var field = reader.nextName();
            if (field.equals("form") && form == null) form = new FormKey(text(reader));
            else if (field.equals("primary") && primary == null) primary = new MaterialKey(text(reader));
            else if (field.equals("roles") && roles == null) roles = readRoles(reader);
            else throw new IllegalArgumentException("Unknown or repeated field: " + field);
        }
        reader.endObject();
        if (form == null || primary == null) throw new IllegalArgumentException("Missing form or primary");
        var identity = ItemFormDeclarations.resolve(new MaterialForm(form, primary, roles == null ? Map.of() : roles));
        var value = identity.value();
        checkLength(value.form().name());
        checkLength(value.primary().name());
        for (var role : value.roles().values())
            if (role instanceof MaterialForm.MaterialRef ref)
                checkLength(ref.material().name());
        return identity;
    }

    private static Map<DataKey, MaterialForm.RoleValue> readRoles(JsonReader reader) throws IOException {
        var roles = new LinkedHashMap<DataKey, MaterialForm.RoleValue>();
        reader.beginObject();
        while (reader.hasNext()) {
            if (roles.size() >= MAX_ROLES) throw new IllegalArgumentException("Too many form roles");
            var key = id(reader.nextName());
            reader.beginObject();
            MaterialForm.RoleValue value = switch (reader.nextName()) {
                case "material" -> new MaterialForm.MaterialRef(new MaterialKey(text(reader)));
                case "id" -> new MaterialForm.IdRef(id(text(reader)));
                default -> throw new IllegalArgumentException("Expected material or id for " + key);
            };
            reader.endObject();
            if (roles.put(key, value) != null) throw new IllegalArgumentException("Duplicate role " + key);
        }
        reader.endObject();
        return roles;
    }

    private static DataKey id(String value) {
        checkLength(value);
        int separator = value.indexOf(':');
        if (separator < 1) throw new IllegalArgumentException("Expected namespaced id: " + value);
        return new DataKey(value.substring(0, separator), value.substring(separator + 1));
    }

    private static String text(JsonReader reader) throws IOException {
        if (reader.peek() != JsonToken.STRING) throw new IllegalArgumentException("Expected a string");
        var value = reader.nextString();
        checkLength(value);
        return value;
    }

    private static void checkLength(String value) {
        if (value.length() > MAX_KEY) throw new IllegalArgumentException("Form key exceeds " + MAX_KEY + " characters");
    }
}
