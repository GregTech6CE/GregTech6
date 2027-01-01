package gregtech.engine.addon;

import com.mojang.logging.LogUtils;
import gregtech.api.addon.AddonFailures;
import gregtech.api.addon.platform.AddonFormContributor;
import gregtech.api.addon.platform.FormRegistrar;
import gregtech.api.internal.AddonNames;
import gregtech.api.material.form.MaterialForm;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemFormDeclarations;
import gregtech.engine.material.ItemMaterialForms;
import java.util.Objects;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/** The item registry must be complete, but normal form queries are not yet available. */
public final class AddonFormRegistrar implements FormRegistrar {
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
    private final String addon;
    private Thread owner = Thread.currentThread();

    private AddonFormRegistrar(String addon) {
        this.addon = addon;
    }

    public static void collect() {
        var contributors = new TreeMap<String, AddonFormContributor>();
        for (var provider :
                ServiceLoader.load(AddonFormContributor.class, AddonFormContributor.class.getClassLoader())) {
            String id;
            try {
                id = AddonNames.requireAddonId(provider.addonId());
            } catch (RuntimeException failure) {
                throw AddonFailures.of(
                        "Invalid form contributor: " + provider.getClass().getName(), failure);
            }
            if (contributors.putIfAbsent(id, provider) != null)
                throw new IllegalStateException("Duplicate form contributor for " + id);
        }
        contributors.forEach((addon, contributor) -> {
            var registrar = new AddonFormRegistrar(addon);
            try {
                contributor.register(registrar);
            } catch (RuntimeException failure) {
                throw AddonFailures.of("Item form declarations failed for " + addon, failure);
            } finally {
                registrar.owner = null;
            }
        });
    }

    @Override
    public void bind(Item item, MaterialForm form) {
        declare(item, form, null);
    }

    @Override
    public void bindDynamic(Item item, MaterialForm base, RoleExtractor extractor) {
        declare(item, base, Objects.requireNonNull(extractor, "extractor"));
    }

    private void declare(Item item, MaterialForm form, @Nullable RoleExtractor extractor) {
        if (owner != Thread.currentThread()) throw new IllegalStateException("Form registration closed for " + addon);
        var id = BuiltInRegistries.ITEM.getKey(Objects.requireNonNull(item, "item"));
        if (id == null || item == Items.AIR || BuiltInRegistries.ITEM.get(id) != item)
            throw new IllegalArgumentException("Unregistered or empty item: " + id);
        FormIdentity base;
        try {
            base = ItemFormDeclarations.resolve(form);
            if (extractor != null && base.roles().isEmpty())
                throw new IllegalArgumentException("A role extractor needs declared roles");
        } catch (RuntimeException failure) {
            throw new IllegalArgumentException("Invalid form declaration for " + id, failure);
        }
        ItemMaterialForms.registerAddon(item, base, extractor == null ? null : new StackRoles(base, extractor), addon);
    }

    private record StackRoles(FormIdentity base, RoleExtractor reader) implements Function<ItemStack, FormIdentity> {
        @Override
        public @Nullable FormIdentity apply(ItemStack stack) {
            try {
                var roles = reader.extract(stack.copy());
                if (roles == null) return null;
                var value = new MaterialForm(base.value().form(), base.value().primary(), roles);
                if (!base.roles().keySet().equals(value.roles().keySet())) return null;
                for (var role : value.roles().entrySet()) {
                    if (!base.roles().get(role.getKey()).getClass().isInstance(role.getValue())) return null;
                }
                return value.equals(base.value()) ? base : ItemFormDeclarations.resolve(value);
            } catch (RuntimeException failure) {
                var id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                if (REPORTED.add(id)) LogUtils.getLogger().warn("Invalid extracted roles for {}", id, failure);
                return null;
            }
        }
    }
}
