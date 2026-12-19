package gregtech.content.book;

import gregtech.engine.stack.WrittenBookCompat;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** Native book serialization around the one shared source text catalog. */
public final class GTBooks {
    private GTBooks() {}

    public static List<String> names() {
        return GTBookContent.names();
    }

    public static String titleOf(String name) {
        return GTBookContent.titleOf(name);
    }

    public static String authorOf(String name) {
        return GTBookContent.authorOf(name);
    }

    public static List<String> pagesOf(String name) {
        return GTBookContent.pagesOf(name);
    }

    public static ItemStack bookStack(String name) {
        String title = GTBookContent.vanillaTitleOf(name);
        if (title == null) return ItemStack.EMPTY;
        var pages = pagesOf(name);
        var stack = gregtech.content.registry.GTColoredBooks.stack(ColoredBookRules.manualCover(name, pages.size()));
        WrittenBookCompat.writeBook(stack, title, authorOf(name), pages, true);
        return stack;
    }
}
