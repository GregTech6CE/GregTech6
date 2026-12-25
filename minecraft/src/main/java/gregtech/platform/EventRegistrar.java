package gregtech.platform;

import gregtech.ConfigFileFormatting;
import gregtech.bootstrap.registration.CreativeTabBootstrap;
import gregtech.bridge.platform.EventBusBridge;
import gregtech.bridge.platform.EventBusBridge.Priority;
import gregtech.bridge.platform.ModBus;
import gregtech.compat.common.CompatCraftingPack;
import gregtech.content.block.misc.LongDistanceTopology;
import gregtech.content.block.misc.PileItemExpireHandler;
import gregtech.content.block.tool.CrankInteractionEvents;
import gregtech.content.block.tool.ScaffoldMovement;
import gregtech.content.cover.ComponentCoverEvents;
import gregtech.content.cover.ComponentCoverFallbackEvents;
import gregtech.content.data.BlockHarvestEvents;
import gregtech.content.data.BlockLootPack;
import gregtech.content.data.MaterialTagPack;
import gregtech.content.data.RecipePublishing;
import gregtech.content.data.ToolBlockConversionEvents;
import gregtech.content.food.AfkHungerEvents;
import gregtech.content.food.CannedFoodInteractionEvents;
import gregtech.content.food.FoodStatEvents;
import gregtech.content.food.GTFoodItems;
import gregtech.content.hazard.BathingEffectEvents;
import gregtech.content.hazard.BreathingGasEvents;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.SneakPlacementHandler;
import gregtech.content.loot.LootTableInjection;
import gregtech.content.loot.MobDropEvents;
import gregtech.content.multiblock.VonDaGraaggSpawnInhibitor;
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
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.ToolBreakFatigue;
import gregtech.engine.tool.ToolRepairGuard;
import gregtech.event.AxeColumnEvents;
import gregtech.event.CrucibleInteractionHandler;
import gregtech.event.GTToolCombatEvents;
import gregtech.event.IgnitableBlockHandler;
import gregtech.event.LargeCrucibleCavityEvents;
import gregtech.event.LogStrippingEvents;
import gregtech.event.MaterialWashingHandler;
import gregtech.event.MultiblockMenuEvents;
import gregtech.event.OriginalItemFuelEvents;
import gregtech.event.ShapelessRecipeTooltipIndexEvents;
import gregtech.event.SmelteryInteractionHandler;
import gregtech.event.TankContainerInteractionHandler;
import gregtech.event.VanillaFlintAndSteelHandler;
import gregtech.event.VanillaWrenchHandler;
import gregtech.network.PacketSyncOreGeneration;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Central event registration wiring for shared mod-bus and game-bus listeners.
 * Business handlers accept plain Minecraft/Java types instead of loader event classes.
 */
public final class EventRegistrar {
    private EventRegistrar() {}

    public static void register(ModBus modBus) {
        registerModBus(modBus);
        registerGameBus();
    }

    /** Posts a block-break check on the active game event bus and returns true if not canceled. */
    public static boolean postBlockBreak(ServerLevel server, BlockPos pos, BlockState state, Player player) {
        return EventBusBridge.postBlockBreak(server, pos, state, player);
    }

    private static void registerModBus(ModBus modBus) {
        EventBusBridge.onConfigChanged(modBus, ConfigFileFormatting::format);
        EventBusBridge.onBuildCreativeTabContents(modBus, CreativeTabBootstrap::populateTabs);
        EventBusBridge.onAddPackFinders(modBus, (packType, addSource) -> {
            BlockLootPack.registerPacks(packType, addSource);
            MaterialTagPack.registerPacks(packType, addSource);
            RecipePublishing.registerPacks(packType, addSource);
        });
    }

    private static void registerGameBus() {
        // Level tick (PRE)
        EventBusBridge.onLevelTickPre(Priority.NORMAL, ElectricNetworks::tick);
        EventBusBridge.onLevelTickPre(Priority.NORMAL, FluidPipeTickPhases::start);

        // Level tick (POST)
        EventBusBridge.onLevelTickPost(Priority.NORMAL, ReactorNetwork::end);
        EventBusBridge.onLevelTickPost(Priority.NORMAL, ItemPipeNetworks::end);
        EventBusBridge.onLevelTickPost(Priority.NORMAL, ComponentCoverFallbackEvents::onLevelTickPost);
        EventBusBridge.onLevelTickPost(Priority.LOWEST, StructureScheduler::tick);
        EventBusBridge.onLevelTickPost(Priority.LOWEST, SensorSampling::finish);
        EventBusBridge.onLevelTickPost(Priority.LOWEST, MaterialWashingHandler::tick);

        // Player tick (POST)
        EventBusBridge.onPlayerTickPost(Priority.NORMAL, ScaffoldMovement::onPlayerTick);
        EventBusBridge.onPlayerTickPost(Priority.NORMAL, AfkHungerEvents::onPlayerTick);
        EventBusBridge.onPlayerTickPost(Priority.NORMAL, PlayerRadiation::tick);
        EventBusBridge.onPlayerTickPost(Priority.NORMAL, EnchantmentInventoryMigration::tick);

        // Living tick (PRE / LOWEST)
        EventBusBridge.onLivingTickPre(Priority.LOWEST, BathingEffectEvents::onLivingTick);
        EventBusBridge.onLivingTickPre(Priority.LOWEST, BreathingGasEvents::onLivingTick);

        // Player lifecycle
        EventBusBridge.onPlayerClone(PlayerRadiation::clonePlayer);
        EventBusBridge.onPlayerLoggedOut(CrankInteractionEvents::logout);

        // Chunk & level lifecycle
        EventBusBridge.onChunkLoad((level, pos) -> {
            LongDistanceTopology.chunkLoaded(level);
            StructureScheduler.chunkLoaded(level, pos);
        });
        EventBusBridge.onChunkUnload(StructureScheduler::chunkUnloaded);
        EventBusBridge.onLevelUnload(level -> {
            ReactorNetwork.unload(level);
            ElectricNetworks.unload(level);
            FluidPipeTickPhases.unload(level);
            ItemPipeNetworks.unload(level);
            StructureScheduler.unloadLevel(level);
            SensorSampling.unload(level);
        });
        EventBusBridge.onCreateSpawnPosition(OriginSpawnEvents::createSpawn);
        EventBusBridge.onChunkWatchSync(
                ComponentCoverFallbackEvents::onChunkSent,
                ComponentCoverFallbackEvents::onChunkWatched,
                ComponentCoverFallbackEvents::onServerStopped);

        // Server, datapack, reload, command lifecycle
        EventBusBridge.onServerStarted(Priority.HIGHEST, MachineRecipeLifecycle::started);
        EventBusBridge.onServerStarted(Priority.NORMAL, ShapelessRecipeTooltipIndexEvents::onServerStarted);
        EventBusBridge.onServerStarted(Priority.LOW, StructureLayoutLifecycle::started);

        EventBusBridge.onServerStopped(server -> {
            ReactorNetwork.stopped();
            MachineRecipeLifecycle.stopped(server);
            WorldgenDatapackLoader.onServerStopped();
        });

        EventBusBridge.onTagsUpdated(Priority.LOW, updateStatic -> {
            MachineRecipeLifecycle.tags(updateStatic);
            StructureLayoutLifecycle.tags(updateStatic);
        });

        EventBusBridge.onDatapackSync(Priority.HIGH, (player, players) -> MachineRecipeLifecycle.syncing(players));
        EventBusBridge.onDatapackSync(Priority.NORMAL, (player, players) -> {
            AdvancedCraftingRecipeReload.reloaded(player);
            StructureLayoutLifecycle.sync(player, players);
            PacketSyncOreGeneration.sync(player, players);
        });
        EventBusBridge.onDatapackSync(Priority.LOWEST, ShapelessRecipeTooltipIndexEvents::onDatapackSync);

        EventBusBridge.onAddReloadListeners((recipeManager, addListener) -> {
            WorldgenDatapackLoader.addReloadListeners(addListener);
            CompatCraftingPack.addReloadListeners(recipeManager, addListener);
        });
        EventBusBridge.onRegisterCommands(WorldgenEvents::register);

        // Player interaction: RightClickBlock (separate listeners preserve cancel short-circuiting)
        EventBusBridge.onRightClickBlock(
                Priority.HIGHEST, event -> CrankInteractionEvents.blockClick(event.player(), event.pos()));
        EventBusBridge.onRightClickBlock(Priority.HIGHEST, ComponentCoverEvents::use);
        EventBusBridge.onRightClickBlock(Priority.HIGHEST, TankContainerInteractionHandler::use);
        EventBusBridge.onRightClickBlock(Priority.HIGHEST, VanillaFlintAndSteelHandler::ignite);
        EventBusBridge.onRightClickBlock(Priority.HIGHEST, VanillaWrenchHandler::click);
        EventBusBridge.onRightClickBlock(Priority.HIGH, SneakPlacementHandler::onRightClickBlock);
        EventBusBridge.onRightClickBlock(Priority.HIGH, CrucibleInteractionHandler::onRightClickBlock);
        EventBusBridge.onRightClickBlock(Priority.HIGH, IgnitableBlockHandler::ignite);
        EventBusBridge.onRightClickBlock(Priority.HIGH, SmelteryInteractionHandler::onRightClickBlock);
        EventBusBridge.onRightClickBlock(Priority.NORMAL, LogStrippingEvents::strip);
        EventBusBridge.onRightClickBlock(Priority.LOWEST, MultiblockMenuEvents::use);

        // Player interaction: LeftClickBlock, RightClickItem, EntityInteract
        EventBusBridge.onLeftClickBlock(
                Priority.HIGHEST, (level, pos, player, hand, face) -> CrankInteractionEvents.blockAttack(player, pos));
        EventBusBridge.onLeftClickBlock(Priority.HIGH, SmelteryInteractionHandler::onLeftClickBlock);
        EventBusBridge.onRightClickItem(Priority.HIGHEST, CrankInteractionEvents::airUse);
        EventBusBridge.onEntityInteract(CannedFoodInteractionEvents::interact);

        // Block mining, harvest, breaking, placement, piston, fluid
        EventBusBridge.onBreakSpeed(
                Priority.NORMAL,
                (player, state, position, currentSpeed) -> position.map(
                                pos -> AxeColumnEvents.speed(player, state, pos, currentSpeed))
                        .orElse(currentSpeed));
        EventBusBridge.onBreakSpeed(
                Priority.LOWEST,
                (player, state, position, currentSpeed) ->
                        BlockHarvestEvents.rejectsBreakSpeed(player, state) ? 0.0F : currentSpeed);
        EventBusBridge.onBlockBreak(
                Priority.HIGHEST, (level, pos, state, player) -> BlockHarvestEvents.rejectsBreakBlock(player, state));
        EventBusBridge.onBlockBreak(Priority.HIGH, (level, pos, state, player) -> {
            SmelteryInteractionHandler.onBlockBreak(level, pos, state, player);
            return false;
        });
        EventBusBridge.onBlockBreak(
                Priority.NORMAL,
                (level, pos, state, player) -> ToolBlockConversionEvents.convertBlockDrops(level, pos, player));
        EventBusBridge.onHarvestCheck(BlockHarvestEvents::harvest);
        EventBusBridge.onPistonPre(LargeCrucibleCavityEvents::blocksPistonMove);
        EventBusBridge.onEntityPlaceBlock(LargeCrucibleCavityEvents::blocksEntityPlace);
        EventBusBridge.onFluidPlaceBlock(LargeCrucibleCavityEvents::blocksFluidPlace);

        // Item expiry, use finish, destruction, repair, fuel
        EventBusBridge.onItemExpire(Priority.HIGHEST, PileItemExpireHandler::onItemExpire);
        EventBusBridge.onItemUseFinish(Priority.NORMAL, GTFoodItems::onItemUseFinish);
        EventBusBridge.onItemUseFinish(Priority.LOWEST, FoodStatEvents::onItemUseFinish);
        EventBusBridge.onPlayerDestroyItem(ToolBreakFatigue::onBreak);
        EventBusBridge.onAnvilUpdate(ToolRepairGuard::blocksAnvil);
        EventBusBridge.onGrindstonePlace(ToolRepairGuard::blocksGrindstone);
        EventBusBridge.onFurnaceFuelBurnTime(OriginalItemFuelEvents::burnTime);

        // Loot, mob drops, mob spawn inhibition
        EventBusBridge.onLootTableLoad(LootTableInjection::onLootTableLoad);
        EventBusBridge.onLivingDrops(Priority.LOWEST, (dead, drops, looting, recentlyHit) -> {
            if (dead.level().isClientSide || dead instanceof Player) return;
            MobDropEvents.apply(dead, drops, looting, recentlyHit);
        });
        EventBusBridge.onMobSpawnPositionCheck(VonDaGraaggSpawnInhibitor::inhibitsSpawn);

        // Tool combat & attribute refresh
        EventBusBridge.onMainhandAttackDamageModifier(
                GTToolHelper::isTool,
                GTToolHelper::isUsable,
                GTToolHelper::getCombatDamage,
                GTToolItem.ATTACK_DAMAGE_MODIFIER_ID);
        EventBusBridge.onLivingIncomingDamage(GTToolCombatEvents::wrenchDamage);
        EventBusBridge.onLivingPreDamage(GTToolCombatEvents::applyWrenchCooldown);
    }
}
