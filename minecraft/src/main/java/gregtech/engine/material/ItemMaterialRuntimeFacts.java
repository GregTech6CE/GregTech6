package gregtech.engine.material;

import gregtech.bridge.stack.StackData;
import java.util.Objects;
import net.minecraft.world.item.ItemStack;

/** Content-supplied item-stack semantics used by the material runtime. */
public final class ItemMaterialRuntimeFacts {
    @FunctionalInterface
    public interface StoredContentsPolicy {
        boolean hasStoredContents(ItemStack stack);

        default boolean hasInvalidPayload(ItemStack stack) {
            return false;
        }

        default Durability compositionDurability(ItemStack stack) {
            return null;
        }
    }

    public record Durability(int remaining, int maximum) {}

    private static volatile StoredContentsPolicy storedContents = ItemMaterialRuntimeFacts::conservativeStoredContents;

    private ItemMaterialRuntimeFacts() {}

    public static StoredContentsPolicy install(StoredContentsPolicy policy) {
        StoredContentsPolicy next = Objects.requireNonNull(policy, "policy");
        StoredContentsPolicy previous = storedContents;
        storedContents = next;
        return previous;
    }

    public static boolean hasStoredContents(ItemStack stack) {
        return storedContents.hasStoredContents(stack);
    }

    public static boolean hasInvalidPayload(ItemStack stack) {
        return storedContents.hasInvalidPayload(stack);
    }

    public static Durability compositionDurability(ItemStack stack) {
        var durability = storedContents.compositionDurability(stack);
        if (durability != null) return durability;
        int maximum = stack.getMaxDamage();
        if (!stack.isDamaged() || maximum <= 0) return null;
        int remaining = Math.max(0, Math.min(maximum, maximum - stack.getDamageValue()));
        return new Durability(remaining, maximum);
    }

    private static boolean conservativeStoredContents(ItemStack stack) {
        var tag = StackData.read(stack);
        return tag != null
                && (!tag.getCompound("BlockEntityTag").isEmpty()
                        || tag.contains("Items")
                        || tag.contains("EntityTag")
                        || tag.contains("ChargedProjectiles"));
    }
}
