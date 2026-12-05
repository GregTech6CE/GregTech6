package gregtech.compat.common;

import java.util.List;
import net.minecraft.world.item.ItemStack;

/** One viewer workstation slot: either a single block or a same-family group cycling in place. */
public record WorkstationGroup(String key, List<ItemStack> stacks) {
    public WorkstationGroup {
        if (key == null || key.isEmpty()) throw new IllegalArgumentException("Workstation group key must not be empty");
        stacks = stacks.stream()
                .filter(stack -> stack != null && !stack.isEmpty())
                .toList();
        if (stacks.isEmpty())
            throw new IllegalArgumentException("Workstation group must contain at least one stack: " + key);
    }

    public boolean isCycling() {
        return stacks.size() > 1;
    }

    public ItemStack representative() {
        return stacks.get(0);
    }
}
