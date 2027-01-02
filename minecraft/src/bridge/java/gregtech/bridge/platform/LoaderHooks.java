package gregtech.bridge.platform;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
*///?} else {
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.server.ServerLifecycleHooks;
//?}

/** Thin platform facade for loader event hooks and vanilla furnace burn time lookup. */
public final class LoaderHooks {
    private LoaderHooks() {}

    /** Preserve tool modification cancellation and overrides even on GT-specific tillable soil. */
    @Nullable
    public static BlockState tillState(BlockState state, UseOnContext context, @Nullable BlockState gtResult) {
//? if >=1.21.1 {
        /*var action = net.neoforged.neoforge.common.ItemAbilities.HOE_TILL;
        if (gtResult == null) return state.getToolModifiedState(context, action, false);
        var result = EventHooks.onToolUse(state, context, action, false);
*///?} else {
        var action = net.minecraftforge.common.ToolActions.HOE_TILL;
        if (gtResult == null) return state.getToolModifiedState(context, action, false);
        var result = ForgeEventFactory.onToolUse(state, context, action, false);
//?}
        return result == state ? gtResult : result;
    }

    public static boolean allowBlockBreak(ServerPlayer player, BlockPos pos, BlockState state) {
        var mode = player.gameMode.getGameModeForPlayer();
//? if >=1.21.1 {
        /*return !net.neoforged.neoforge.common.CommonHooks.fireBlockBreak(player.level(), mode, player, pos, state)
                .isCanceled();
*///?} else {
        return ForgeHooks.onBlockBreakEvent(player.level(), mode, player, pos) != -1;
//?}
    }

    public static boolean isModLoaded(String modId) {
        var mods = ModList.get();
        return mods != null && mods.isLoaded(modId);
    }

    public static @Nullable MinecraftServer currentServer() {
        return ServerLifecycleHooks.getCurrentServer();
    }

    public static Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    public static String addonApiVersion() {
        return ModList.get()
                .getModContainerById(gregtech.engine.mod.GregTechIdentity.MOD_ID)
                .map(container -> container.getModInfo().getModProperties().get("apiVersion"))
                .map(Object::toString)
                .orElse("unknown");
    }

    public static String loaderId() {
//? if >=1.21.1 {
/*        return "neoforge";
*///?} else {
        return "forge";
//?}
    }

    public static void firePlayerCraftingEvent(Player player, ItemStack crafted, Container craftMatrix) {
//? if >=1.21.1 {
/*        EventHooks.firePlayerCraftingEvent(player, crafted, craftMatrix);
*///?} else {
        ForgeEventFactory.firePlayerCraftingEvent(player, crafted, craftMatrix);
//?}
    }

    public static boolean onExplosionStart(Level level, Explosion explosion) {
//? if >=1.21.1 {
/*        return EventHooks.onExplosionStart(level, explosion);
*///?} else {
        return ForgeEventFactory.onExplosionStart(level, explosion);
//?}
    }

    public static void onExplosionDetonate(Level level, Explosion explosion, List<Entity> list, double diameter) {
//? if >=1.21.1 {
/*        EventHooks.onExplosionDetonate(level, explosion, list, diameter);
*///?} else {
        ForgeEventFactory.onExplosionDetonate(level, explosion, list, diameter);
//?}
    }

    public static void onPlayerDestroyItem(Player player, ItemStack original, @Nullable InteractionHand hand) {
//? if >=1.21.1 {
/*        EventHooks.onPlayerDestroyItem(player, original, hand);
*///?} else {
        ForgeEventFactory.onPlayerDestroyItem(player, original, hand);
//?}
    }

    public static int vanillaBurnTime(ItemStack stack, @Nullable RecipeType<?> recipeType) {
//? if >=1.21.1 {
/*        return stack.getBurnTime(recipeType);
*///?} else {
        return ForgeHooks.getBurnTime(stack, recipeType);
//?}
    }

    /**
     * Lists shipped server-data resources under {@code data/<namespace>/<directory>/**<suffix>}
     * across all loaded mod files in a single directory walk per matching mod root.
     * Returns an empty set when {@link ModList} is unavailable (for example in standalone unit tests).
     */
    public static Set<ResourceLocation> listModDataResources(
            @Nullable Collection<String> namespaces, @Nullable String directory, @Nullable String suffix) {
        var mods = ModList.get();
        if (mods == null || namespaces == null || namespaces.isEmpty()) return Set.of();
        String[] dirSegments = splitPathSegments(directory);
        if (dirSegments.length == 0) return Set.of();
        String normalizedSuffix = suffix == null ? "" : suffix;
        String normalizedPrefix = String.join("/", dirSegments) + "/";
        var seenFiles = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        var found = new HashSet<ResourceLocation>();
        for (var modFileInfo : mods.getModFiles()) {
            if (modFileInfo == null) continue;
            var modFile = modFileInfo.getFile();
            if (modFile == null || !seenFiles.add(modFile)) continue;
            for (String namespace : namespaces) {
                if (namespace == null || namespace.isEmpty()) continue;
                String[] segments = new String[2 + dirSegments.length];
                segments[0] = "data";
                segments[1] = namespace;
                System.arraycopy(dirSegments, 0, segments, 2, dirSegments.length);
                Path root = modFile.findResource(segments);
                collectRelativeDataResources(root, namespace, normalizedPrefix, normalizedSuffix, found);
            }
        }
        return found;
    }

    static String[] splitPathSegments(@Nullable String directory) {
        if (directory == null || directory.isEmpty()) return new String[0];
        var parts = new ArrayList<String>();
        for (String raw : directory.split("/")) {
            if (!raw.isEmpty()) parts.add(raw);
        }
        return parts.toArray(String[]::new);
    }

    static void collectRelativeDataResources(
            @Nullable Path root,
            String namespace,
            String normalizedPrefix,
            String suffix,
            Set<ResourceLocation> out) {
        if (root == null || !Files.isDirectory(root)) return;
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(Files::isRegularFile).forEach(file -> {
                String rel = toForwardSlashPath(root.relativize(file));
                if (rel.isEmpty() || (!suffix.isEmpty() && !rel.endsWith(suffix))) return;
                ResourceLocation id = ResourceLocation.tryBuild(namespace, normalizedPrefix + rel);
                if (id != null) out.add(id);
            });
        } catch (IOException | UncheckedIOException e) {
            Mc.logger().warn("Failed to scan mod data resources under {} ({})", root, namespace, e);
        }
    }

    private static String toForwardSlashPath(Path relative) {
        int count = relative.getNameCount();
        if (count == 0) return "";
        var sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append('/');
            sb.append(relative.getName(i).toString());
        }
        return sb.toString();
    }
}
