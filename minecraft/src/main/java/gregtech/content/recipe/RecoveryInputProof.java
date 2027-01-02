package gregtech.content.recipe;

import gregtech.api.material.MaterialComponent;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemMaterialRegistry;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * A per-item plan owns the item it was computed for, not all ingredients of the same form.
 * Compare physical components rather than source labels: a reload can change either independently.
 */
record RecoveryInputProof(
        Item item, List<MaterialComponent> components, Function<ItemStack, Optional<ItemComposition>> recoverableLookup)
        implements Predicate<ItemStack> {
    RecoveryInputProof {
        components = List.copyOf(components);
        if (components.isEmpty()) throw new IllegalArgumentException("Empty recovery input");
        Objects.requireNonNull(recoverableLookup, "recoverableLookup");
    }

    RecoveryInputProof(Item item, List<MaterialComponent> components) {
        this(item, components, ItemMaterialRegistry::recoverableComposition);
    }

    @Override
    public boolean test(ItemStack stack) {
        return !stack.isDamaged() && matchesRemaining(stack);
    }

    /** Only a plan computed from the remaining material may consume a damaged stack. */
    boolean matchesRemaining(ItemStack stack) {
        return stack.is(item)
                && recoverableLookup
                        .apply(stack)
                        .filter(data -> data.components().equals(components))
                        .isPresent();
    }
}
