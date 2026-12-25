package gregtech.content.book;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.bridge.stack.StackData;
import gregtech.content.item.GuideBookItem;
import gregtech.content.registry.ContentRegistrar;
import gregtech.content.registry.RegisteredItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Registers {@code gt6ce:guide_book} and builds guide/manual stacks from {@link GuideBookCatalog}. */
public final class GTBooks {
    private static RegisteredItem<Item> guideBook;

    private GTBooks() {}

    public static void register(ContentRegistrar registrar) {
        if (guideBook != null) return;
        guideBook = registrar.item(
                REGISTRY_NAMESPACE, "guide_book", () -> new GuideBookItem(new Item.Properties().stacksTo(64)));
    }

    public static Item item() {
        return guideBook.get();
    }

    public static ItemStack guideStack() {
        return new ItemStack(guideBook.get());
    }

    public static ItemStack manualStack(GuideBookCatalog.ManualEntry entry) {
        ItemStack stack = guideStack();
        StackData.putString(stack, GuideBookItem.PAGE_KEY, entry.pagePath());
        return stack;
    }

    public static ItemStack bookStack(String legacyKey) {
        return GuideBookCatalog.byLegacyKey(legacyKey).map(GTBooks::manualStack).orElse(ItemStack.EMPTY);
    }
}
