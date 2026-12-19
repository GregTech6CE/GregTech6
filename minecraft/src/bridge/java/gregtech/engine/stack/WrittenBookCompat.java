package gregtech.engine.stack;

import com.google.gson.JsonParseException;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import java.util.ArrayList;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.Tag;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.component.WrittenBookContent;
*///?}

/** Cross-version written-book content read/write helpers bridging NBT tags and {@code DataComponents.WRITTEN_BOOK_CONTENT}. */
public final class WrittenBookCompat {
    private WrittenBookCompat() {}

    private static String titleOf(@Nullable CompoundTag data) {
        return data == null ? "" : data.getString("title");
    }

//? if >=1.21.1 {
    /*public static void writeBook(
            ItemStack stack, String title, String author, List<String> pages, boolean resolved) {
        List<Filterable<Component>> components = pages.stream()
                .map(page -> Filterable.<Component>passThrough(Component.literal(page)))
                .toList();
        stack.set(
                DataComponents.WRITTEN_BOOK_CONTENT,
                new WrittenBookContent(Filterable.passThrough(title), author, 0, components, resolved));
    }

    public static @Nullable CompoundTag exportBookData(Level level, ItemStack stack) {
        var content = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        var data = StackData.readOrEmpty(stack);
        if (content != null) {
            data.remove("filtered_title");
            data.remove("filtered_pages");
            data.putString("title", content.title().raw());
            content.title().filtered().ifPresent(t -> data.putString("filtered_title", t));
            data.putString("author", content.author());
            data.putInt("generation", content.generation());
            data.putBoolean("resolved", content.resolved());
            var pages = new ListTag();
            var filtered = new CompoundTag();
            for (int i = 0; i < content.pages().size(); i++) {
                var page = content.pages().get(i);
                pages.add(StringTag.valueOf(Component.Serializer.toJson(page.raw(), level.registryAccess())));
                if (page.filtered().isPresent()) {
                    filtered.putString(
                            String.valueOf(i),
                            Component.Serializer.toJson(page.filtered().get(), level.registryAccess()));
                }
            }
            data.put("pages", pages);
            if (!filtered.isEmpty()) data.put("filtered_pages", filtered);
        }
        var name = stack.get(DataComponents.CUSTOM_NAME);
        if (name != null) {
            var display = data.getCompound("display");
            display.putString("Name", Component.Serializer.toJson(name, level.registryAccess()));
            data.put("display", display);
        }
        return titleOf(data).isBlank() ? null : data;
    }

    public static boolean applyBookData(Level level, ItemStack stack, @Nullable CompoundTag data) {
        if (data == null || titleOf(data).isBlank()) return false;
        try {
            var pages = new ArrayList<Filterable<Component>>();
            var list = data.getList("pages", Tag.TAG_STRING);
            var filtered = data.getCompound("filtered_pages");
            for (int i = 0; i < list.size(); i++) {
                var raw = Component.Serializer.fromJson(list.getString(i), level.registryAccess());
                if (raw == null) return false;
                Optional<Component> filter = filtered.contains(String.valueOf(i), Tag.TAG_STRING)
                        ? Optional.<Component>ofNullable(Component.Serializer.fromJson(
                                filtered.getString(String.valueOf(i)), level.registryAccess()))
                        : Optional.empty();
                pages.add(new Filterable<>(raw, filter));
            }
            String title = titleOf(data);
            String nativeTitle = title.length() > 32 ? title.substring(0, 32) : title;
            var filteredTitle = data.contains("filtered_title", Tag.TAG_STRING)
                    ? Optional.of(data.getString("filtered_title"))
                    : Optional.<String>empty();
            var content = new WrittenBookContent(
                    new Filterable<>(nativeTitle, filteredTitle),
                    data.getString("author"),
                    data.getInt("generation"),
                    pages,
                    data.getBoolean("resolved"));
            Component name = null;
            if (data.getCompound("display").contains("Name", Tag.TAG_STRING)) {
                name = Component.Serializer.fromJson(
                        data.getCompound("display").getString("Name"), level.registryAccess());
            }
            StackData.write(stack, data.copy());
            stack.set(DataComponents.WRITTEN_BOOK_CONTENT, content);
            if (name != null) stack.set(DataComponents.CUSTOM_NAME, name);
            return true;
        } catch (JsonParseException | IllegalArgumentException malformed) {
            return false;
        }
    }
*///?} else {
    public static void writeBook(
            ItemStack stack, String title, String author, List<String> pages, boolean resolved) {
        StackData.update(stack, tag -> {
            tag.putString("title", title);
            tag.putString("author", author);
            var list = new ListTag();
            for (String page : pages) list.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(page))));
            tag.put("pages", list);
            tag.putBoolean("resolved", resolved);
        });
    }

    public static @Nullable CompoundTag exportBookData(Level level, ItemStack stack) {
        var data = StackData.read(stack);
        if (data == null) return null;
        return titleOf(data).isBlank() ? null : data;
    }

    public static boolean applyBookData(Level level, ItemStack stack, @Nullable CompoundTag data) {
        if (data == null || titleOf(data).isBlank()) return false;
        StackData.write(stack, data.copy());
        return true;
    }
//?}
}
