package gregtech.engine.tool;

import gregtech.content.tool.MaterialToolEnchantments;
import gregtech.engine.stack.EnchantmentCompat;
import gregtech.engine.stack.RegistryContext;
import gregtech.engine.stack.StackData;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Applies the original material table to real enchantment data, retaining player enchantments.
 *
 * <p>1.21 enchantments use the active data-pack registry, never detached holders.</p>
 */
public final class GTToolEnchantments {
    private GTToolEnchantments() {}

    private static final String APPLIED = "gt.material_enchantments.v2";

    public static void applyCurrent(ItemStack stack) {
        apply(stack, RegistryContext.currentActive());
    }

    /** Enchantment holders resolve against the active data pack, so a detached lookup is a no-op. */
    public static void apply(ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        if (stack.isEmpty()) return;
        var data = StackData.readOrEmpty(stack);
        if (!data.contains(GTToolHelper.ROOT)) return;
        boolean applied = EnchantmentCompat.rebindAndApply(
                stack,
                lookup,
                data.getBoolean(APPLIED),
                MaterialToolEnchantments::id,
                () -> applicableEnchantments(stack));
        if (applied) {
            StackData.update(stack, tag -> {
                tag.remove("gt.material_enchantments.v1");
                tag.putBoolean(APPLIED, true);
            });
        }
    }

    private static Map<String, Integer> applicableEnchantments(ItemStack stack) {
        var material = GTToolHelper.getHead(stack);
        if (stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric) {
            String original = electric.definition().original();
            var flags = gregtech.content.tool.OriginalToolFlags.of(original);
            return MaterialToolEnchantments.of(flags.mining(), flags.weapon(), flags.ranged(), material);
        }
        return MaterialToolEnchantments.of(GTToolHelper.getType(stack).definition(), material);
    }
}
