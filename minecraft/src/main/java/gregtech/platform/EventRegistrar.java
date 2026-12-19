package gregtech.platform;

import gregtech.ConfigFileFormatting;
import gregtech.bootstrap.registration.CreativeTabBootstrap;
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
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
//? if >=1.21.1 {
/*import gregtech.content.item.GTToolItem;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
*///?} else {
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.GrindstoneEvent;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemExpireEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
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

    /** Posts a block-break check on the active game event bus and returns true if not canceled. */
    public static boolean postBlockBreak(ServerLevel server, BlockPos pos, BlockState state, Player player) {
        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(server, pos, state, player);
        gameBus().post(event);
        return !event.isCanceled();
    }

    /** Adapts a loader right-click-block event to {@link BlockRightClickContext}. */
    public static BlockRightClickContext rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        return new BlockRightClickContext() {
            @Override
            public Level level() {
                return event.getLevel();
            }

            @Override
            public Player player() {
                return event.getEntity();
            }

            @Override
            public InteractionHand hand() {
                return event.getHand();
            }

            @Override
            public BlockPos pos() {
                return event.getPos();
            }

            @Override
            public BlockHitResult hitVec() {
                return event.getHitVec();
            }

            @Override
            public ItemStack itemStack() {
                return event.getItemStack();
            }

            @Override
            public boolean isCanceled() {
                return event.isCanceled();
            }

            @Override
            public void cancel(InteractionResult result) {
                event.setCanceled(true);
                event.setCancellationResult(result);
            }

            @Override
            public boolean isBlockUseDenied() {
                return EventRegistrar.isBlockUseDenied(event);
            }

            @Override
            public void allowBlockUse() {
                EventRegistrar.allowBlockUse(event);
            }

            @Override
            public void denyBlockUse() {
                EventRegistrar.denyBlockUse(event);
            }

            @Override
            public void denyItemUse() {
                EventRegistrar.denyItemUse(event);
            }
        };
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
        gameBus.addListener((PlayerEvent.PlayerLoggedOutEvent event) ->
                CrankInteractionEvents.logout(event.getEntity()));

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

        gameBus.addListener((AddReloadListenerEvent event) -> {
            WorldgenDatapackLoader.addReloadListeners(event::addListener);
            CompatCraftingPack.addReloadListeners(event.getServerResources().getRecipeManager(), event::addListener);
        });
        gameBus.addListener((RegisterCommandsEvent event) ->
                WorldgenEvents.register(event.getDispatcher()));

        // Player interaction: RightClickBlock (separate listeners preserve cancel short-circuiting)
        gameBus.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.RightClickBlock event) ->
                CrankInteractionEvents.blockClick(event.getEntity(), event.getPos()));
        gameBus.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.RightClickBlock event) ->
                ComponentCoverEvents.use(rightClickBlock(event)));
        gameBus.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.RightClickBlock event) ->
                TankContainerInteractionHandler.use(rightClickBlock(event)));
        gameBus.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.RightClickBlock event) ->
                VanillaFlintAndSteelHandler.ignite(rightClickBlock(event)));
        gameBus.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.RightClickBlock event) ->
                VanillaWrenchHandler.click(rightClickBlock(event)));
        gameBus.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickBlock event) ->
                SneakPlacementHandler.onRightClickBlock(rightClickBlock(event)));
        gameBus.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickBlock event) ->
                CrucibleInteractionHandler.onRightClickBlock(rightClickBlock(event)));
        gameBus.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickBlock event) ->
                IgnitableBlockHandler.ignite(rightClickBlock(event)));
        gameBus.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickBlock event) ->
                SmelteryInteractionHandler.onRightClickBlock(rightClickBlock(event)));
        gameBus.addListener((PlayerInteractEvent.RightClickBlock event) ->
                LogStrippingEvents.strip(rightClickBlock(event)));
        gameBus.addListener(EventPriority.LOWEST, (PlayerInteractEvent.RightClickBlock event) ->
                MultiblockMenuEvents.use(rightClickBlock(event)));

        // Player interaction: LeftClickBlock, RightClickItem, EntityInteract
        gameBus.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.LeftClickBlock event) ->
                CrankInteractionEvents.blockAttack(event.getEntity(), event.getPos()));
        gameBus.addListener(EventPriority.HIGH, (PlayerInteractEvent.LeftClickBlock event) ->
                SmelteryInteractionHandler.onLeftClickBlock(
                        event.getLevel(), event.getPos(), event.getEntity(), event.getHand(), event.getFace()));
        gameBus.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.RightClickItem event) ->
                CrankInteractionEvents.airUse(event.getLevel(), event.getEntity()));
        gameBus.addListener((PlayerInteractEvent.EntityInteract event) -> {
            InteractionResult outcome = CannedFoodInteractionEvents.interact(
                    event.getItemStack(), event.getEntity(), event.getTarget(), event.getHand());
            if (outcome != null) {
                event.setCanceled(true);
                event.setCancellationResult(outcome);
            }
        });

        // Block mining, harvest, breaking, placement, piston, fluid
        gameBus.addListener((PlayerEvent.BreakSpeed event) ->
                event.getPosition().ifPresent(pos -> event.setNewSpeed(
                        AxeColumnEvents.speed(event.getEntity(), event.getState(), pos, event.getNewSpeed()))));
        gameBus.addListener(EventPriority.LOWEST, (PlayerEvent.BreakSpeed event) -> {
            if (BlockHarvestEvents.rejectsBreakSpeed(event.getEntity(), event.getState())) {
                event.setNewSpeed(0.0F);
            }
        });
        gameBus.addListener(EventPriority.HIGHEST, (BlockEvent.BreakEvent event) -> {
            if (BlockHarvestEvents.rejectsBreakBlock(event.getPlayer(), event.getState())) {
                event.setCanceled(true);
            }
        });
        gameBus.addListener(EventPriority.HIGH, (BlockEvent.BreakEvent event) ->
                SmelteryInteractionHandler.onBlockBreak(
                        event.getLevel(), event.getPos(), event.getState(), event.getPlayer()));
        gameBus.addListener((BlockEvent.BreakEvent event) -> {
            if (ToolBlockConversionEvents.convertBlockDrops(event.getLevel(), event.getPos(), event.getPlayer())) {
                event.setCanceled(true);
            }
        });
        gameBus.addListener((PlayerEvent.HarvestCheck event) -> {
            boolean current = event.canHarvest();
            boolean updated = BlockHarvestEvents.harvest(event.getEntity(), event.getTargetBlock(), current);
            if (updated != current) event.setCanHarvest(updated);
        });
        gameBus.addListener((PistonEvent.Pre event) -> {
            if (LargeCrucibleCavityEvents.blocksPistonMove(
                    event.getLevel(),
                    event.getPistonMoveType().isExtend,
                    event.getFaceOffsetPos(),
                    event.getDirection(),
                    event::getStructureHelper)) {
                event.setCanceled(true);
            }
        });
        gameBus.addListener((BlockEvent.EntityPlaceEvent event) -> {
            if (LargeCrucibleCavityEvents.blocksEntityPlace(event.getLevel(), event.getPos(), event.getPlacedBlock())) {
                event.setCanceled(true);
            }
        });
        gameBus.addListener((BlockEvent.FluidPlaceBlockEvent event) -> {
            if (LargeCrucibleCavityEvents.blocksFluidPlace(event.getLevel(), event.getPos(), event.getNewState())) {
                event.setNewState(Blocks.AIR.defaultBlockState());
            }
        });

        // Item expiry, use finish, destruction, repair, fuel
        gameBus.addListener(EventPriority.HIGHEST, (ItemExpireEvent event) -> {
            int extraLife = PileItemExpireHandler.onItemExpire(event.getEntity());
            if (extraLife < 0) return;
            if (extraLife > 0) event.setExtraLife(extraLife);
//? if >=1.21.1 {
//?} else {
            event.setCanceled(true);
//?}
        });
        gameBus.addListener((LivingEntityUseItemEvent.Finish event) ->
                GTFoodItems.onItemUseFinish(event.getEntity(), event.getItem()));
        gameBus.addListener(EventPriority.LOWEST, (LivingEntityUseItemEvent.Finish event) ->
                FoodStatEvents.onItemUseFinish(event.getEntity(), event.getItem()));
        gameBus.addListener((PlayerDestroyItemEvent event) ->
                ToolBreakFatigue.onBreak(event.getEntity(), event.getOriginal()));
        gameBus.addListener((AnvilUpdateEvent event) -> {
            if (ToolRepairGuard.blocksAnvil(event.getLeft(), event.getRight(), event.getPlayer())) {
                event.setCanceled(true);
            }
        });
        gameBus.addListener((GrindstoneEvent.OnPlaceItem event) -> {
            if (ToolRepairGuard.blocksGrindstone(event.getTopItem(), event.getBottomItem())) {
                event.setCanceled(true);
            }
        });
        gameBus.addListener((FurnaceFuelBurnTimeEvent event) -> {
            Integer time = OriginalItemFuelEvents.burnTime(event.getItemStack(), event.getBurnTime());
            if (time != null) event.setBurnTime(time);
        });

        // Loot, mob drops, mob spawn inhibition
        gameBus.addListener((LootTableLoadEvent event) ->
                LootTableInjection.onLootTableLoad(event.getName(), event.getTable()));
        gameBus.addListener(EventPriority.LOWEST, (LivingDropsEvent event) -> {
            var dead = event.getEntity();
            if (dead.level().isClientSide || dead instanceof Player) return;
//? if >=1.21.1 {
            /*int looting = event.getSource().getEntity() instanceof LivingEntity attacker
                    ? gregtech.engine.stack.EnchantmentCompat.looting(attacker)
                    : 0;
*///?} else {
            int looting = event.getLootingLevel();
//?}
            MobDropEvents.apply(dead, event.getDrops(), looting, event.isRecentlyHit());
        });
        gameBus.addListener((MobSpawnEvent.PositionCheck event) -> {
            if (VonDaGraaggSpawnInhibitor.inhibitsSpawn(
                    event.getLevel().getLevel(), event.getX(), event.getY(), event.getZ())) {
//? if >=1.21.1 {
                /*event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
*///?} else {
                event.setResult(Event.Result.DENY);
//?}
            }
        });

        // Tool combat & attribute refresh
//? if >=1.21.1 {
        /*gameBus.addListener((ItemAttributeModifierEvent event) -> {
            ItemStack stack = event.getItemStack();
            if (!GTToolHelper.isTool(stack)) return;
            for (var entry : event.getModifiers()) {
                var modifier = entry.modifier();
                if (!entry.attribute().equals(Attributes.ATTACK_DAMAGE) || entry.slot() != EquipmentSlotGroup.MAINHAND
                        || !modifier.id().equals(GTToolItem.ATTACK_DAMAGE_MODIFIER_ID)) continue;
                if (!GTToolHelper.isUsable(stack)) {
                    event.removeModifier(entry.attribute(), modifier.id());
                    return;
                }
                float damage = GTToolHelper.getCombatDamage(stack);
                if (modifier.amount() != damage) {
                    event.replaceModifier(entry.attribute(),
                            new AttributeModifier(modifier.id(), damage, modifier.operation()), entry.slot());
                }
                return;
            }
        });
        gameBus.addListener((LivingIncomingDamageEvent event) -> {
            float damage = GTToolCombatEvents.wrenchDamage(event.getEntity(), event.getSource(), event.getAmount());
            if (damage > event.getAmount()) event.setAmount(damage);
        });
        gameBus.addListener((LivingDamageEvent.Pre event) ->
                GTToolCombatEvents.applyWrenchCooldown(event.getEntity(), event.getSource(), event.getNewDamage(), false));
*///?} else {
        gameBus.addListener((LivingHurtEvent event) ->
                GTToolCombatEvents.applyWrenchCooldown(event.getEntity(), event.getSource(), event.getAmount(), true));
//?}
    }

//? if >=1.21.1 {
    /*private static boolean isBlockUseDenied(PlayerInteractEvent.RightClickBlock event) {
        return event.getUseBlock() == TriState.FALSE;
    }

    private static void allowBlockUse(PlayerInteractEvent.RightClickBlock event) {
        event.setUseBlock(TriState.TRUE);
    }

    private static void denyBlockUse(PlayerInteractEvent.RightClickBlock event) {
        event.setUseBlock(TriState.FALSE);
    }

    private static void denyItemUse(PlayerInteractEvent.RightClickBlock event) {
        event.setUseItem(TriState.FALSE);
    }

    private static void onLevelTickPre(IEventBus gameBus, EventPriority priority, Consumer<Level> handler) {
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
    private static boolean isBlockUseDenied(PlayerInteractEvent.RightClickBlock event) {
        return event.getUseBlock() == Event.Result.DENY;
    }

    private static void allowBlockUse(PlayerInteractEvent.RightClickBlock event) {
        event.setUseBlock(Event.Result.ALLOW);
    }

    private static void denyBlockUse(PlayerInteractEvent.RightClickBlock event) {
        event.setUseBlock(Event.Result.DENY);
    }

    private static void denyItemUse(PlayerInteractEvent.RightClickBlock event) {
        event.setUseItem(Event.Result.DENY);
    }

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
