package gregtech.bootstrap;

import com.mojang.logging.LogUtils;
import gregtech.api.addon.GregTechAddons;
import gregtech.api.mod.ModData;
import gregtech.content.recipe.RecipeDump;
import gregtech.api.material.MaterialComponent;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemCompositionSource;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;

//? if >=1.21.1 {
/*import net.neoforged.neoforge.event.server.ServerStartedEvent;
*///?} else {
import net.minecraftforge.event.server.ServerStartedEvent;
//?}

/**
 * Development-only snapshot of the state the startup sequence produced, written when the server
 * reports that it started. Enabled by {@code -Dgt6ce.bootDump=<dir>} or
 * {@code GT6CE_BOOT_DUMP=<dir>}; every file is sorted so two runs can be compared with a plain
 * directory diff.
 */
public final class BootDump {
    public static final String PROPERTY = "gt6ce.bootDump";
    public static final String ENVIRONMENT = "GT6CE_BOOT_DUMP";

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<String> BOOT_TRACE = Collections.synchronizedList(new ArrayList<>());
    private static final String TARGET = target();

    private BootDump() {}

    private static String target() {
        String value = System.getProperty(PROPERTY);
        if (value == null || value.isBlank()) value = System.getenv(ENVIRONMENT);
        return value == null || value.isBlank() ? null : value;
    }

    /** Records one completed boot step; only {@link #write} consumes the list. */
    public static void record(String line) {
        if (TARGET == null) return;
        BOOT_TRACE.add(line);
    }

    /** Hooks the dump onto the game bus; the platform entry calls this once. */
    public static void install() {
        if (TARGET == null) return;
        //? if >=1.21.1 {
        /*net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                net.neoforged.bus.api.EventPriority.LOWEST, BootDump::onServerStarted);
        *///?} else {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                net.minecraftforge.eventbus.api.EventPriority.LOWEST, BootDump::onServerStarted);
        //?}
    }

    private static void onServerStarted(ServerStartedEvent event) {
        try {
            write(Paths.get(TARGET), event.getServer());
        } catch (RuntimeException | IOException failure) {
            LOGGER.error("[gregtech] Boot dump to {} failed", TARGET, failure);
        }
    }

    private static void write(Path directory, MinecraftServer server) throws IOException {
        Files.createDirectories(directory);
        Path machineRecipes = directory.resolve("machine-recipes");
        Files.createDirectories(machineRecipes);

        writeLines(directory.resolve("registries.txt"), registries());
        writeLines(directory.resolve("compositions.txt"), compositions());
        writeLines(directory.resolve("crafting.txt"), crafting(server));
        for (RecipeMap map : RecipeMap.RECIPE_MAP_LIST) {
            if (map.internalName.isEmpty()) continue;
            List<String> rows = new ArrayList<>();
            for (Recipe recipe : map.allRecipes()) rows.add(RecipeDump.recipeJson(recipe, true).toString());
            Collections.sort(rows);
            writeLines(machineRecipes.resolve(RecipeDump.fileName(map.internalName) + ".txt"), rows);
        }
        List<String> trace;
        synchronized (BOOT_TRACE) {
            trace = new ArrayList<>(BOOT_TRACE);
        }
        writeLines(directory.resolve("boot-trace.txt"), trace);
    }

    private static void writeLines(Path file, List<String> lines) throws IOException {
        StringBuilder text = new StringBuilder();
        for (String line : lines) text.append(line).append('\n');
        Files.writeString(file, text.toString(), StandardCharsets.UTF_8);
    }

    private static List<String> registries() {
        Set<String> namespaces = namespaces();
        List<String> lines = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (!namespaces.contains(id.getNamespace())) continue;
            lines.add("item " + id + " class=" + item.getClass().getName() + " maxStack=" + maxStack(item));
        }
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!namespaces.contains(id.getNamespace())) continue;
            var state = block.defaultBlockState();
            lines.add("block " + id
                    + " class=" + block.getClass().getName()
                    + " mapColor=" + block.defaultMapColor().id
                    + " hardness=" + block.defaultDestroyTime()
                    + " resistance=" + block.getExplosionResistance()
                    + " sound=" + soundId(state.getSoundType().getBreakSound())
                    + " requiresCorrectToolForDrops=" + state.requiresCorrectToolForDrops());
        }
        for (var type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            ResourceLocation id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type);
            if (namespaces.contains(id.getNamespace())) lines.add("block_entity_type " + id);
        }
        for (var menu : BuiltInRegistries.MENU) {
            ResourceLocation id = BuiltInRegistries.MENU.getKey(menu);
            if (namespaces.contains(id.getNamespace())) lines.add("menu " + id);
        }
        for (var fluid : BuiltInRegistries.FLUID) {
            ResourceLocation id = BuiltInRegistries.FLUID.getKey(fluid);
            if (namespaces.contains(id.getNamespace())) lines.add("fluid " + id);
        }
        for (RecipeSerializer<?> serializer : BuiltInRegistries.RECIPE_SERIALIZER) {
            ResourceLocation id = BuiltInRegistries.RECIPE_SERIALIZER.getKey(serializer);
            if (namespaces.contains(id.getNamespace())) lines.add("recipe_serializer " + id);
        }
        Collections.sort(lines);
        return lines;
    }

    private static int maxStack(Item item) {
        //? if >=1.21.1 {
        /*return item.getDefaultMaxStackSize();
        *///?} else {
        return item.getMaxStackSize();
        //?}
    }

    private static String soundId(SoundEvent sound) {
        ResourceLocation id = BuiltInRegistries.SOUND_EVENT.getKey(sound);
        return String.valueOf(id);
    }

    private static Set<String> namespaces() {
        Set<String> namespaces = new TreeSet<>();
        namespaces.add(GregTechIdentity.REGISTRY_NAMESPACE);
        namespaces.addAll(ModData.MODS.keySet());
        namespaces.addAll(GregTechAddons.registeredIds());
        return namespaces;
    }

    private static List<String> compositions() {
        List<String> lines = new ArrayList<>();
        for (var entry : ItemMaterialRegistry.entries().entrySet()) {
            ItemComposition composition = entry.getValue();
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(entry.getKey());
            if (id == null) continue;
            lines.add(id
                    + " primary=" + composition.material().getName()
                    + " amount=" + composition.amount()
                    + " components=" + components(composition.components())
                    + " sources=" + sources(composition.sources()));
        }
        Collections.sort(lines);
        return lines;
    }

    private static String components(List<MaterialComponent> components) {
        return components.stream()
                .map(component -> component.material().resolve().getName() + "x" + component.amount())
                .collect(Collectors.joining(",", "[", "]"));
    }

    private static String sources(List<ItemCompositionSource> sources) {
        return sources.stream()
                .map(source -> source.kind().name() + ":" + source.description())
                .collect(Collectors.joining(" | ", "[", "]"));
    }

    private static List<String> crafting(MinecraftServer server) {
        List<String> lines = new ArrayList<>();
        //? if >=1.21.1 {
        /*for (var holder : server.getRecipeManager().getRecipes()) {
            if (unstableForeignCooking(holder.id(), holder.value().getType())) continue;
            lines.add(serializerId(holder.value().getSerializer()) + " " + holder.id());
        }
        *///?} else {
        for (net.minecraft.world.item.crafting.Recipe<?> recipe :
                server.getRecipeManager().getRecipes()) {
            if (unstableForeignCooking(recipe.getId(), recipe.getType())) continue;
            lines.add(serializerId(recipe.getSerializer()) + " " + recipe.getId());
        }
        //?}
        Collections.sort(lines);
        return lines;
    }

    /**
     * The recipe bridge rewrites foreign cooking rows from the datapack tag order, which varies
     * between processes. Keep GT6's own cooking rows and every non-cooking row.
     */
    private static boolean unstableForeignCooking(ResourceLocation id, RecipeType<?> type) {
        return !GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace())
                && (type == RecipeType.SMELTING || type == RecipeType.BLASTING);
    }

    private static String serializerId(RecipeSerializer<?> serializer) {
        ResourceLocation id = BuiltInRegistries.RECIPE_SERIALIZER.getKey(serializer);
        return id == null ? "unknown" : id.toString();
    }
}
