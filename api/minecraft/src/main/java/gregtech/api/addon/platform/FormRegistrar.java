package gregtech.api.addon.platform;

import gregtech.api.material.DataKey;
import gregtech.api.material.form.MaterialForm;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Item identities for {@link AddonFormContributor#register}. Explicit declarations are resolved
 * together; conflicting identities abort startup. Bindings never grant native item behavior.
 */
public interface FormRegistrar {
    /**
     * Binds one existing item to a fixed identity.
     *
     * @param item registered non-air item
     * @param form known form and material with structural roles; ores require a host ID
     */
    void bind(Item item, MaterialForm form);

    /**
     * Binds one item with stack-dependent structural roles. The form and primary material are fixed.
     * Only roles present on the base may be read, and their value types must not change.
     *
     * @param item registered non-air item
     * @param base catalog identity, including all role keys and their default values
     * @param extractor pure, thread-safe reader for those roles, installed on both sides
     */
    void bindDynamic(Item item, MaterialForm base, RoleExtractor extractor);

    /** Reads the declared structural roles, independent of material amounts, names and stack count. */
    @FunctionalInterface
    interface RoleExtractor {
        /**
         * Do not query other item bindings, access the world, or retain the input.
         *
         * @param stack detached copy of the queried stack
         * @return all declared roles, or null for invalid stack data; invalid results reject the stack
         */
        @Nullable Map<DataKey, MaterialForm.RoleValue> extract(ItemStack stack);
    }
}
