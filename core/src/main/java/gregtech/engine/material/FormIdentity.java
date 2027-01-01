package gregtech.engine.material;

import gregtech.api.material.*;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialForm;
import gregtech.api.material.form.MaterialForm.*;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.*;

/** The public value is the entire identity. Resolved delegates are catalog accelerators only. */
public final class FormIdentity {
    public static final DataKey HOST = new DataKey("gt6ce", "host");
    private final MaterialForm value;
    private final Key key;
    private final GTMaterial material;
    private final MaterialPrefix prefix;
    private final BlockMaterialPrefix blockPrefix;

    /** Lossy index projection; a key alone never certifies a component. */
    public record Key(String prefix, String material) {
        public Key {
            prefix = PrefixRegistry.sourceName(prefix);
        }
    }

    private FormIdentity(
            String name,
            GTMaterial primary,
            Map<DataKey, RoleValue> roles,
            MaterialPrefix prefix,
            BlockMaterialPrefix blockPrefix) {
        this.material = primary.resolve();
        this.prefix = prefix;
        this.blockPrefix = blockPrefix;
        this.key = new Key(name, material.getName());
        this.value = new MaterialForm(
                new FormKey(prefix == null ? key.prefix() : prefix.getName()), new MaterialKey(key.material()), roles);
    }

    public MaterialForm value() {
        return value;
    }

    public Key key() {
        return key;
    }

    public String name() {
        return key.prefix();
    }

    public GTMaterial material() {
        return material;
    }

    public MaterialPrefix prefix() {
        return prefix;
    }

    public BlockMaterialPrefix blockPrefix() {
        return blockPrefix;
    }

    public Map<DataKey, RoleValue> roles() {
        return value.roles();
    }

    /** Whether the roles are exactly those declared by this prefix for the primary material. */
    public boolean hasStandardStructure() {
        if (prefix == null) return blockPrefix != null && roles().isEmpty();
        if (roles().isEmpty()) return prefix.fixedComponents(material).isEmpty();
        return equals(item(prefix, material));
    }

    public String hostId() {
        return roles().get(HOST) instanceof IdRef host ? host.id().path() : null;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FormIdentity form && value.equals(form.value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    @Override
    public String toString() {
        return value.toString();
    }

    public static MaterialRef part(GTMaterial material) {
        return new MaterialRef(new MaterialKey(material.resolve().getName()));
    }

    public static FormIdentity item(MaterialPrefix prefix, GTMaterial material) {
        var parts = prefix.fixedComponents(material.resolve());
        if (parts.isEmpty()) return new FormIdentity(prefix.getName(), material, Map.of(), prefix, null);
        var roles = new HashMap<DataKey, RoleValue>();
        for (var part : parts) {
            if (roles.put(new DataKey("gt6ce", part.role()), part(part.material())) != null)
                throw new IllegalStateException("Duplicate role " + part.role() + " for " + prefix.getName());
        }
        return new FormIdentity(prefix.getName(), material, roles, prefix, null);
    }

    public static FormIdentity block(BlockMaterialPrefix prefix, GTMaterial material) {
        return new FormIdentity(prefix.getName(), material, Map.of(), null, prefix);
    }

    public static FormIdentity named(String name, GTMaterial material, Map<DataKey, RoleValue> roles) {
        return new FormIdentity(name, material, roles, null, null);
    }

    public FormIdentity withRoles(Map<DataKey, RoleValue> roles) {
        return roles.equals(roles()) ? this : new FormIdentity(name(), material, roles, prefix, blockPrefix);
    }

    public static FormIdentity ore(String name, GTMaterial material, BlockMaterialPrefix blockPrefix, String hostId) {
        return new FormIdentity(
                name, material, Map.of(HOST, new IdRef(new DataKey("gt6ce", hostId))), null, blockPrefix);
    }

    public static FormIdentity resolve(MaterialForm form) {
        var name = form.form().name();
        var material = checkedMaterial(form.primary());
        var prefix = PrefixRegistry.byName(name);
        var block = BlockPrefixRegistry.byName(name);
        if (prefix == null
                && block == null
                && bareWireSize(name) == 0
                && !(name.startsWith("cableGt") && bareWireSize("wire" + name.substring(5)) > 0))
            throw new IllegalArgumentException("Unknown form " + name);
        var roles = new HashMap<DataKey, RoleValue>();
        form.roles().forEach((key, value) -> {
            if (key.equals(HOST)
                    && (!(value instanceof IdRef host) || !host.id().namespace().equals("gt6ce")))
                throw new IllegalArgumentException("Expected a GT host id");
            roles.put(key, value instanceof MaterialRef ref ? part(checkedMaterial(ref.material())) : value);
        });
        return new FormIdentity(name, material, roles, prefix, block);
    }

    private static GTMaterial checkedMaterial(MaterialKey key) {
        if (key.name().equals("Empty")) return MaterialSentinels.EMPTY;
        var material = GTMaterialRegistry.get(key.name());
        if (!material.isValid()) throw new IllegalArgumentException("Unknown material " + key.name());
        return material.resolve();
    }

    public static String wireName(int size, boolean insulated) {
        return String.format(Locale.ROOT, insulated ? "cableGt%02d" : "wireGt%02d", size);
    }

    public static int bareWireSize(String name) {
        if (name.length() != 8
                || !name.startsWith("wireGt")
                || !Character.isDigit(name.charAt(6))
                || !Character.isDigit(name.charAt(7))) return 0;
        int size = (name.charAt(6) - '0') * 10 + name.charAt(7) - '0';
        return size >= 1 && size <= 16 ? size : 0;
    }
}
