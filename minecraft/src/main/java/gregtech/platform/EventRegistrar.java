package gregtech.platform;

import gregtech.ConfigFileFormatting;
import gregtech.bootstrap.registration.CreativeTabBootstrap;
import gregtech.content.block.misc.LongDistanceTopology;
import gregtech.content.block.tool.ScaffoldMovement;
import gregtech.content.cover.ComponentCoverFallbackEvents;
import gregtech.content.data.BlockLootPack;
import gregtech.content.data.MaterialTagPack;
import gregtech.content.data.RecipePublishing;
import gregtech.content.food.AfkHungerEvents;
import gregtech.content.hazard.BathingEffectEvents;
import gregtech.content.hazard.BreathingGasEvents;
import gregtech.content.nuclear.PlayerRadiation;
import gregtech.content.nuclear.ReactorNetwork;
import gregtech.content.recipe.AdvancedCraftingRecipeReload;
import gregtech.content.recipe.MachineRecipeLifecycle;
import gregtech.content.recipe.StructureLayoutLifecycle;
import gregtech.content.tool.EnchantmentInventoryMigration;
import gregtech.content.transport.energy.ElectricNetworks;
import gregtech.content.transport.pipe.fluid.FluidPipeTickPhases;
import gregtech.content.transport.pipe.item.ItemPipeNetworks;
import gregtech.content.worldgen.WorldgenDatapackLoader;
import gregtech.content.worldgen.WorldgenEvents;
import gregtech.content.worldgen.center.OriginSpawnEvents;
import gregtech.engine.multiblock.tracking.StructureScheduler;
import gregtech.engine.sensor.SensorSampling;
import gregtech.event.MaterialWashingHandler;
import gregtech.event.ShapelessRecipeTooltipIndexEvents;
import gregtech.network.PacketSyncOreGeneration;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
*///?} else {
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.config.ModConfigEvent;
//?}

/**
 * Central zero-reflection event registration bridge for shared mod-bus and game-bus listeners.
 * Business handlers accept plain Minecraft/Java types instead of loader event classes.
 */
public final class EventRegistrar {
    private EventRegistrar() {}

    public static void register(IEventBus modBus) {
        registerModBus(modBus);
        registerGameBus(gameBus());
    }

    private static IEventBus gameBus() {
//? if >=1.21.1 {
        /*return NeoForge.EVENT_BUS;
*///?} else {
        return MinecraftForge.EVENT_BUS;
//?}
    }

    private static void registerModBus(IEventBus modBus) {
        modBus.addListener((ModConfigEvent.Loading event) ->
                ConfigFileFormatting.format(event.getConfig().getModId(), event.getConfig().getFullPath()));
        modBus.addListener((ModConfigEvent.Reloading event) ->
                ConfigFileFormatting.format(event.getConfig().getModId(), event.getConfig().getFullPath()));
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
//? if >=1.21.1 {
            /*HolderLookup.Provider lookup = event.getParameters().holders();
*///?} else {
            HolderLookup.Provider lookup = null;
//?}
            CreativeTabBootstrap.populateTabs(event.getTabKey(), lookup, event::accept);
        });
        modBus.addListener((AddPackFindersEvent event) -> {
            BlockLootPack.registerPacks(event.getPackType(), event::addRepositorySource);
            MaterialTagPack.registerPacks(event.getPackType(), event::addRepositorySource);
            RecipePublishing.registerPacks(event.getPackType(), event::addRepositorySource);
        });
    }

    private static void registerGameBus(IEventBus gameBus) {
        // Level tick (PRE)
        onLevelTickPre(gameBus, EventPriority.NORMAL, ElectricNetworks::tick);
        onLevelTickPre(gameBus, EventPriority.NORMAL, FluidPipeTickPhases::start);

        // Level tick (POST)
        onLevelTickPost(gameBus, EventPriority.NORMAL, ReactorNetwork::end);
        onLevelTickPost(gameBus, EventPriority.NORMAL, ItemPipeNetworks::end);
        onLevelTickPost(gameBus, EventPriority.NORMAL, ComponentCoverFallbackEvents::onLevelTickPost);
        onLevelTickPost(gameBus, EventPriority.LOWEST, StructureScheduler::tick);
        onLevelTickPost(gameBus, EventPriority.LOWEST, SensorSampling::finish);
        onLevelTickPost(gameBus, EventPriority.LOWEST, MaterialWashingHandler::tick);

        // Player tick (POST)
        onPlayerTickPost(gameBus, EventPriority.NORMAL, ScaffoldMovement::onPlayerTick);
        onPlayerTickPost(gameBus, EventPriority.NORMAL, AfkHungerEvents::onPlayerTick);
        onPlayerTickPost(gameBus, EventPriority.NORMAL, PlayerRadiation::tick);
        onPlayerTickPost(gameBus, EventPriority.NORMAL, EnchantmentInventoryMigration::tick);

        // Living tick (PRE / LOWEST)
        onLivingTickPre(gameBus, EventPriority.LOWEST, BathingEffectEvents::onLivingTick);
        onLivingTickPre(gameBus, EventPriority.LOWEST, BreathingGasEvents::onLivingTick);

        // Player lifecycle
        gameBus.addListener((PlayerEvent.Clone event) ->
                PlayerRadiation.clonePlayer(event.getOriginal(), event.getEntity(), event.isWasDeath()));

        // Chunk & level lifecycle
        gameBus.addListener((ChunkEvent.Load event) -> {
            LongDistanceTopology.chunkLoaded(event.getLevel());
            StructureScheduler.chunkLoaded(event.getLevel(), event.getChunk().getPos());
        });
        gameBus.addListener((ChunkEvent.Unload event) ->
                StructureScheduler.chunkUnloaded(event.getLevel(), event.getChunk().getPos()));
        gameBus.addListener((LevelEvent.Unload event) -> {
            var level = event.getLevel();
            ReactorNetwork.unload(level);
            ElectricNetworks.unload(level);
            FluidPipeTickPhases.unload(level);
            ItemPipeNetworks.unload(level);
            StructureScheduler.unloadLevel(level);
            SensorSampling.unload(level);
        });
        gameBus.addListener((LevelEvent.CreateSpawnPosition event) -> {
            if (OriginSpawnEvents.createSpawn(event.getLevel())) event.setCanceled(true);
        });
//? if >=1.21.1 {
        /*gameBus.addListener((ChunkWatchEvent.Sent event) ->
                ComponentCoverFallbackEvents.onChunkSent(event.getPlayer(), event.getPos()));
*///?} else {
        gameBus.addListener((ChunkWatchEvent.Watch event) ->
                ComponentCoverFallbackEvents.onChunkWatched(event.getPlayer(), event.getLevel(), event.getPos()));
        gameBus.addListener((ServerStoppedEvent event) -> ComponentCoverFallbackEvents.onServerStopped());
//?}

        // Server, datapack, reload, command lifecycle
        gameBus.addListener(EventPriority.HIGHEST, (ServerStartedEvent event) ->
                MachineRecipeLifecycle.started(event.getServer()));
        gameBus.addListener((ServerStartedEvent event) ->
                ShapelessRecipeTooltipIndexEvents.onServerStarted(event.getServer()));
        gameBus.addListener(EventPriority.LOW, (ServerStartedEvent event) ->
                StructureLayoutLifecycle.started(event.getServer()));

        gameBus.addListener((ServerStoppedEvent event) -> {
            ReactorNetwork.stopped();
            MachineRecipeLifecycle.stopped(event.getServer());
            WorldgenDatapackLoader.onServerStopped();
        });

        gameBus.addListener(EventPriority.LOW, (TagsUpdatedEvent event) -> {
            boolean updateStatic = event.shouldUpdateStaticData();
            MachineRecipeLifecycle.tags(updateStatic);
            StructureLayoutLifecycle.tags(updateStatic);
        });

        gameBus.addListener(EventPriority.HIGH, (OnDatapackSyncEvent event) ->
                MachineRecipeLifecycle.syncing(event.getPlayerList()));
        gameBus.addListener((OnDatapackSyncEvent event) -> {
            var player = event.getPlayer();
            var players = event.getPlayerList();
            AdvancedCraftingRecipeReload.reloaded(player);
            StructureLayoutLifecycle.sync(player, players);
            PacketSyncOreGeneration.sync(player, players);
        });
        gameBus.addListener(EventPriority.LOWEST, (OnDatapackSyncEvent event) ->
                ShapelessRecipeTooltipIndexEvents.onDatapackSync(event.getPlayer(), event.getPlayerList()));

        gameBus.addListener((AddReloadListenerEvent event) ->
                WorldgenDatapackLoader.addReloadListeners(event::addListener));
        gameBus.addListener((RegisterCommandsEvent event) ->
                WorldgenEvents.register(event.getDispatcher()));
    }

//? if >=1.21.1 {
    /*private static void onLevelTickPre(IEventBus gameBus, EventPriority priority, Consumer<Level> handler) {
        gameBus.addListener(priority, (LevelTickEvent.Pre event) -> handler.accept(event.getLevel()));
    }

    private static void onLevelTickPost(IEventBus gameBus, EventPriority priority, Consumer<Level> handler) {
        gameBus.addListener(priority, (LevelTickEvent.Post event) -> handler.accept(event.getLevel()));
    }

    private static void onPlayerTickPost(IEventBus gameBus, EventPriority priority, Consumer<Player> handler) {
        gameBus.addListener(priority, (PlayerTickEvent.Post event) -> handler.accept(event.getEntity()));
    }

    private static void onLivingTickPre(IEventBus gameBus, EventPriority priority, Consumer<LivingEntity> handler) {
        gameBus.addListener(priority, (EntityTickEvent.Pre event) -> {
            if (event.getEntity() instanceof LivingEntity entity) handler.accept(entity);
        });
    }
*///?} else {
    private static void onLevelTickPre(IEventBus gameBus, EventPriority priority, Consumer<Level> handler) {
        gameBus.addListener(priority, (TickEvent.LevelTickEvent event) -> {
            if (event.phase == TickEvent.Phase.START) handler.accept(event.level);
        });
    }

    private static void onLevelTickPost(IEventBus gameBus, EventPriority priority, Consumer<Level> handler) {
        gameBus.addListener(priority, (TickEvent.LevelTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) handler.accept(event.level);
        });
    }

    private static void onPlayerTickPost(IEventBus gameBus, EventPriority priority, Consumer<Player> handler) {
        gameBus.addListener(priority, (TickEvent.PlayerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) handler.accept(event.player);
        });
    }

    private static void onLivingTickPre(IEventBus gameBus, EventPriority priority, Consumer<LivingEntity> handler) {
        gameBus.addListener(priority, (LivingEvent.LivingTickEvent event) -> handler.accept(event.getEntity()));
    }
//?}
}
