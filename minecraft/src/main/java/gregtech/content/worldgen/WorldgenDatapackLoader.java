package gregtech.content.worldgen;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import gregtech.engine.mod.GregTechIdentity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
*///?} else {
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
//?}
import org.slf4j.Logger;

/**
 * Loads datapack-driven worldgen settings ({@code data/gt6ce/gt6ce_worldgen/*.json} and
 * {@code data/<ns>/gt6ce_worldgen/overrides/*.json}) on world load and {@code /reload}.
 */
public final class WorldgenDatapackLoader extends SimpleJsonResourceReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();
    private static final String OVERRIDES_PREFIX = "overrides/";

    public WorldgenDatapackLoader() {
        super(GSON, WorldgenDatapackConfig.DATA_FOLDER);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager resources, ProfilerFiller profiler) {
        var baseDocs = new LinkedHashMap<String, String>();
        var overrideEntries = new ArrayList<Map.Entry<ResourceLocation, JsonElement>>();

        for (var entry : entries.entrySet()) {
            ResourceLocation id = entry.getKey();
            String path = id.getPath();
            if (path.startsWith(OVERRIDES_PREFIX)) {
                overrideEntries.add(entry);
            } else if (GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace())
                    && (WorldgenDatapackConfig.INDICATORS_DOC.equals(path)
                            || WorldgenDatapackConfig.ROCK_STRATA_DOC.equals(path)
                            || WorldgenDatapackConfig.ORE_LAYERS_DOC.equals(path)
                            || WorldgenDatapackConfig.ORE_VEINS_DOC.equals(path)
                            || WorldgenDatapackConfig.SMALL_ORES_DOC.equals(path)
                            || WorldgenDatapackConfig.BEDROCK_ORES_DOC.equals(path))) {
                baseDocs.put(path, GSON.toJson(entry.getValue()));
            } else {
                LOGGER.warn(
                        "[gregtech] Ignoring unrecognized worldgen datapack entry {} (base documents must live under data/gt6ce/{}/<doc>.json; partial patches under data/<ns>/{}/overrides/*.json)",
                        id,
                        WorldgenDatapackConfig.DATA_FOLDER,
                        WorldgenDatapackConfig.DATA_FOLDER);
            }
        }

        overrideEntries.sort(Comparator.comparing(e -> e.getKey().toString()));
        var overrideDocs = new ArrayList<String>(overrideEntries.size());
        for (var entry : overrideEntries) {
            overrideDocs.add(GSON.toJson(entry.getValue()));
        }

        var changedBaseDocs = new LinkedHashMap<String, String>();
        baseDocs.forEach((doc, json) -> {
            if (!WorldgenDatapackConfig.isBundledDefault(doc, json)) {
                changedBaseDocs.put(doc, json);
            }
        });

        var merged = WorldgenDatapackConfig.merge(
                baseDocs, overrideDocs, msg -> LOGGER.warn("[gregtech] Worldgen datapack: {}", msg));
        WorldgenDatapackConfig.install(merged, new WorldgenDatapackConfig.SyncPayload(changedBaseDocs, overrideDocs));
        OreSourceCatalog.reloadDatapack();
        GTBedrockOreDimensions.clearCache();
        LOGGER.info(
                "[gregtech] Loaded worldgen datapack config: {} strata, {} layer dims, {} vein dims, {} override patch(es)",
                merged.strata().specs().size(),
                merged.layersByDimension().size(),
                merged.veinsByDimension().size(),
                overrideDocs.size());
    }

    //? if >=1.21.1 {
    /*@EventBusSubscriber(modid = GregTechIdentity.MOD_ID)
    *///?} else {
    @Mod.EventBusSubscriber(modid = GregTechIdentity.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    //?}
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void onAddReloadListeners(AddReloadListenerEvent event) {
            event.addListener(new WorldgenDatapackLoader());
        }

        @SubscribeEvent
        public static void onServerStopped(ServerStoppedEvent event) {
            WorldgenDatapackConfig.resetToDefaults();
            OreSourceCatalog.reloadDatapack();
            GTBedrockOreDimensions.clearCache();
        }
    }
}
