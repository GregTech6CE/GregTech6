package gregtech.bridge.platform;

import gregtech.platform.BlockRightClickContext;
import com.mojang.brigadier.CommandDispatcher;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import gregtech.bridge.stack.EnchantmentCompat;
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

/** Pure loader event-bus registration primitives and event-object adapters. */
public final class EventBusBridge {
    public enum Priority {
        HIGHEST,
        HIGH,
        NORMAL,
        LOW,
        LOWEST
    }

    @FunctionalInterface
    public interface CreativeTabContentsListener {
        void accept(
                ResourceKey<CreativeModeTab> tabKey,
                @Nullable HolderLookup.Provider lookup,
                Consumer<ItemStack> accept);
    }

    @FunctionalInterface
    public interface PlayerCloneListener {
        void accept(Player original, Player entity, boolean wasDeath);
    }

    @FunctionalInterface
    public interface ChunkWatchListener {
        void accept(ServerPlayer player, ServerLevel level, ChunkPos pos);
    }

    @FunctionalInterface
    public interface LeftClickBlockListener {
        void accept(Level level, BlockPos pos, Player player, InteractionHand hand, @Nullable Direction face);
    }

    @FunctionalInterface
    public interface EntityInteractListener {
        @Nullable InteractionResult interact(ItemStack stack, Player player, Entity target, InteractionHand hand);
    }

    @FunctionalInterface
    public interface BreakSpeedModifier {
        float modify(Player player, BlockState state, Optional<BlockPos> position, float currentSpeed);
    }

    @FunctionalInterface
    public interface BlockBreakListener {
        boolean shouldCancel(LevelAccessor level, BlockPos pos, BlockState state, Player player);
    }

    @FunctionalInterface
    public interface HarvestCheckModifier {
        boolean modify(Player player, BlockState targetBlock, boolean currentCanHarvest);
    }

    @FunctionalInterface
    public interface PistonPreBlocker {
        boolean shouldCancel(
                LevelAccessor level,
                boolean extending,
                BlockPos faceOffsetPos,
                Direction direction,
                Supplier<PistonStructureResolver> structureHelper);
    }

    @FunctionalInterface
    public interface BlockPlaceBlocker {
        boolean shouldCancel(LevelAccessor level, BlockPos pos, BlockState placedBlock);
    }

    @FunctionalInterface
    public interface FluidPlaceBlocker {
        boolean shouldCancel(LevelAccessor level, BlockPos pos, BlockState newState);
    }

    @FunctionalInterface
    public interface AnvilBlocker {
        boolean shouldCancel(ItemStack left, ItemStack right, Player player);
    }

    @FunctionalInterface
    public interface LivingDropsListener {
        void accept(LivingEntity entity, Collection<ItemEntity> drops, int looting, boolean recentlyHit);
    }

    @FunctionalInterface
    public interface SpawnInhibitor {
        boolean shouldDeny(ServerLevel level, double x, double y, double z);
    }

    @FunctionalInterface
    public interface IncomingDamageModifier {
        float modify(LivingEntity entity, DamageSource source, float amount);
    }

    @FunctionalInterface
    public interface LivingPreDamageListener {
        void accept(LivingEntity entity, DamageSource source, float amount, boolean requireServer);
    }

    private EventBusBridge() {}

    private static IEventBus gameBus() {
//? if >=1.21.1 {
        /*return NeoForge.EVENT_BUS;
*///?} else {
        return MinecraftForge.EVENT_BUS;
//?}
    }

    private static EventPriority toLoaderPriority(Priority priority) {
        return switch (priority) {
            case HIGHEST -> EventPriority.HIGHEST;
            case HIGH -> EventPriority.HIGH;
            case NORMAL -> EventPriority.NORMAL;
            case LOW -> EventPriority.LOW;
            case LOWEST -> EventPriority.LOWEST;
        };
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
                return EventBusBridge.isBlockUseDenied(event);
            }

            @Override
            public void allowBlockUse() {
                EventBusBridge.allowBlockUse(event);
            }

            @Override
            public void denyBlockUse() {
                EventBusBridge.denyBlockUse(event);
            }

            @Override
            public void denyItemUse() {
                EventBusBridge.denyItemUse(event);
            }
        };
    }

    // --- Mod-bus listeners ---

    public static void onConfigChanged(ModBus modBus, BiConsumer<String, Path> handler) {
        IEventBus raw = modBus.raw();
        raw.addListener((ModConfigEvent.Loading event) ->
                handler.accept(event.getConfig().getModId(), event.getConfig().getFullPath()));
        raw.addListener((ModConfigEvent.Reloading event) ->
                handler.accept(event.getConfig().getModId(), event.getConfig().getFullPath()));
    }

    public static void onBuildCreativeTabContents(ModBus modBus, CreativeTabContentsListener handler) {
        modBus.raw().addListener((BuildCreativeModeTabContentsEvent event) -> {
//? if >=1.21.1 {
            /*HolderLookup.Provider lookup = event.getParameters().holders();
*///?} else {
            HolderLookup.Provider lookup = null;
//?}
            handler.accept(event.getTabKey(), lookup, event::accept);
        });
    }

    public static void onAddPackFinders(ModBus modBus, BiConsumer<PackType, Consumer<RepositorySource>> handler) {
        modBus.raw().addListener((AddPackFindersEvent event) ->
                handler.accept(event.getPackType(), event::addRepositorySource));
    }

    // --- Game-bus ticks ---

    public static void onLevelTickPre(Priority priority, Consumer<Level> handler) {
        EventPriority loaderPriority = toLoaderPriority(priority);
//? if >=1.21.1 {
        /*gameBus().addListener(loaderPriority, (LevelTickEvent.Pre event) -> handler.accept(event.getLevel()));
*///?} else {
        gameBus().addListener(loaderPriority, (TickEvent.LevelTickEvent event) -> {
            if (event.phase == TickEvent.Phase.START) handler.accept(event.level);
        });
//?}
    }

    public static void onLevelTickPost(Priority priority, Consumer<Level> handler) {
        EventPriority loaderPriority = toLoaderPriority(priority);
//? if >=1.21.1 {
        /*gameBus().addListener(loaderPriority, (LevelTickEvent.Post event) -> handler.accept(event.getLevel()));
*///?} else {
        gameBus().addListener(loaderPriority, (TickEvent.LevelTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) handler.accept(event.level);
        });
//?}
    }

    public static void onPlayerTickPost(Priority priority, Consumer<Player> handler) {
        EventPriority loaderPriority = toLoaderPriority(priority);
//? if >=1.21.1 {
        /*gameBus().addListener(loaderPriority, (PlayerTickEvent.Post event) -> handler.accept(event.getEntity()));
*///?} else {
        gameBus().addListener(loaderPriority, (TickEvent.PlayerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) handler.accept(event.player);
        });
//?}
    }

    public static void onLivingTickPre(Priority priority, Consumer<LivingEntity> handler) {
        EventPriority loaderPriority = toLoaderPriority(priority);
//? if >=1.21.1 {
        /*gameBus().addListener(loaderPriority, (EntityTickEvent.Pre event) -> {
            if (event.getEntity() instanceof LivingEntity entity) handler.accept(entity);
        });
*///?} else {
        gameBus().addListener(loaderPriority, (LivingEvent.LivingTickEvent event) -> handler.accept(event.getEntity()));
//?}
    }

    // --- Player, chunk & level lifecycle ---

    public static void onPlayerClone(PlayerCloneListener handler) {
        gameBus().addListener((PlayerEvent.Clone event) ->
                handler.accept(event.getOriginal(), event.getEntity(), event.isWasDeath()));
    }

    public static void onPlayerLoggedOut(Consumer<Player> handler) {
        gameBus().addListener((PlayerEvent.PlayerLoggedOutEvent event) -> handler.accept(event.getEntity()));
    }

    public static void onChunkLoad(BiConsumer<LevelAccessor, ChunkPos> handler) {
        gameBus().addListener((ChunkEvent.Load event) ->
                handler.accept(event.getLevel(), event.getChunk().getPos()));
    }

    public static void onChunkUnload(BiConsumer<LevelAccessor, ChunkPos> handler) {
        gameBus().addListener((ChunkEvent.Unload event) ->
                handler.accept(event.getLevel(), event.getChunk().getPos()));
    }

    public static void onLevelUnload(Consumer<LevelAccessor> handler) {
        gameBus().addListener((LevelEvent.Unload event) -> handler.accept(event.getLevel()));
    }

    public static void onCreateSpawnPosition(Predicate<LevelAccessor> shouldCancel) {
        gameBus().addListener((LevelEvent.CreateSpawnPosition event) -> {
            if (shouldCancel.test(event.getLevel())) event.setCanceled(true);
        });
    }

    public static void onChunkWatchSync(
            BiConsumer<ServerPlayer, ChunkPos> onSentImmediate,
            ChunkWatchListener onWatchDeferred,
            Runnable onDeferredReset) {
//? if >=1.21.1 {
        /*gameBus().addListener((ChunkWatchEvent.Sent event) ->
                onSentImmediate.accept(event.getPlayer(), event.getPos()));
*///?} else {
        gameBus().addListener((ChunkWatchEvent.Watch event) ->
                onWatchDeferred.accept(event.getPlayer(), event.getLevel(), event.getPos()));
        gameBus().addListener((ServerStoppedEvent event) -> onDeferredReset.run());
//?}
    }

    // --- Server, datapack, reload & commands ---

    public static void onServerStarted(Priority priority, Consumer<MinecraftServer> handler) {
        gameBus().addListener(toLoaderPriority(priority), (ServerStartedEvent event) ->
                handler.accept(event.getServer()));
    }

    public static void onServerStopped(Consumer<MinecraftServer> handler) {
        gameBus().addListener((ServerStoppedEvent event) -> handler.accept(event.getServer()));
    }

    public static void onTagsUpdated(Priority priority, Consumer<Boolean> handler) {
        gameBus().addListener(toLoaderPriority(priority), (TagsUpdatedEvent event) ->
                handler.accept(event.shouldUpdateStaticData()));
    }

    public static void onDatapackSync(Priority priority, BiConsumer<@Nullable ServerPlayer, PlayerList> handler) {
        gameBus().addListener(toLoaderPriority(priority), (OnDatapackSyncEvent event) ->
                handler.accept(event.getPlayer(), event.getPlayerList()));
    }

    public static void onAddReloadListeners(BiConsumer<RecipeManager, Consumer<PreparableReloadListener>> handler) {
        gameBus().addListener((AddReloadListenerEvent event) ->
                handler.accept(event.getServerResources().getRecipeManager(), event::addListener));
    }

    public static void onRegisterCommands(Consumer<CommandDispatcher<CommandSourceStack>> handler) {
        gameBus().addListener((RegisterCommandsEvent event) -> handler.accept(event.getDispatcher()));
    }

    // --- Player interactions ---

    public static void onRightClickBlock(Priority priority, Consumer<BlockRightClickContext> handler) {
        gameBus().addListener(toLoaderPriority(priority), (PlayerInteractEvent.RightClickBlock event) ->
                handler.accept(rightClickBlock(event)));
    }

    public static void onLeftClickBlock(Priority priority, LeftClickBlockListener handler) {
        gameBus().addListener(toLoaderPriority(priority), (PlayerInteractEvent.LeftClickBlock event) ->
                handler.accept(event.getLevel(), event.getPos(), event.getEntity(), event.getHand(), event.getFace()));
    }

    public static void onRightClickItem(Priority priority, BiConsumer<Level, Player> handler) {
        gameBus().addListener(toLoaderPriority(priority), (PlayerInteractEvent.RightClickItem event) ->
                handler.accept(event.getLevel(), event.getEntity()));
    }

    public static void onEntityInteract(EntityInteractListener handler) {
        gameBus().addListener((PlayerInteractEvent.EntityInteract event) -> {
            InteractionResult outcome =
                    handler.interact(event.getItemStack(), event.getEntity(), event.getTarget(), event.getHand());
            if (outcome != null) {
                event.setCanceled(true);
                event.setCancellationResult(outcome);
            }
        });
    }

    // --- Mining, harvest, block/piston/fluid ---

    public static void onBreakSpeed(Priority priority, BreakSpeedModifier handler) {
        gameBus().addListener(toLoaderPriority(priority), (PlayerEvent.BreakSpeed event) -> {
            float current = event.getNewSpeed();
            float updated = handler.modify(event.getEntity(), event.getState(), event.getPosition(), current);
            if (updated != current) event.setNewSpeed(updated);
        });
    }

    public static void onBlockBreak(Priority priority, BlockBreakListener handler) {
        gameBus().addListener(toLoaderPriority(priority), (BlockEvent.BreakEvent event) -> {
            if (handler.shouldCancel(event.getLevel(), event.getPos(), event.getState(), event.getPlayer())) {
                event.setCanceled(true);
            }
        });
    }

    public static void onHarvestCheck(HarvestCheckModifier handler) {
        gameBus().addListener((PlayerEvent.HarvestCheck event) -> {
            boolean current = event.canHarvest();
            boolean updated = handler.modify(event.getEntity(), event.getTargetBlock(), current);
            if (updated != current) event.setCanHarvest(updated);
        });
    }

    public static void onPistonPre(PistonPreBlocker handler) {
        gameBus().addListener((PistonEvent.Pre event) -> {
            if (handler.shouldCancel(
                    event.getLevel(),
                    event.getPistonMoveType().isExtend,
                    event.getFaceOffsetPos(),
                    event.getDirection(),
                    event::getStructureHelper)) {
                event.setCanceled(true);
            }
        });
    }

    public static void onEntityPlaceBlock(BlockPlaceBlocker handler) {
        gameBus().addListener((BlockEvent.EntityPlaceEvent event) -> {
            if (handler.shouldCancel(event.getLevel(), event.getPos(), event.getPlacedBlock())) {
                event.setCanceled(true);
            }
        });
    }

    public static void onFluidPlaceBlock(FluidPlaceBlocker handler) {
        gameBus().addListener((BlockEvent.FluidPlaceBlockEvent event) -> {
            if (handler.shouldCancel(event.getLevel(), event.getPos(), event.getNewState())) {
                event.setNewState(Blocks.AIR.defaultBlockState());
            }
        });
    }

    // --- Items, repair & fuel ---

    public static void onItemExpire(Priority priority, ToIntFunction<ItemEntity> handler) {
        gameBus().addListener(toLoaderPriority(priority), (ItemExpireEvent event) -> {
            int extraLife = handler.applyAsInt(event.getEntity());
            if (extraLife < 0) return;
            if (extraLife > 0) event.setExtraLife(extraLife);
//? if <1.21.1 {
            event.setCanceled(true);
//?}
        });
    }

    public static void onItemUseFinish(Priority priority, BiConsumer<LivingEntity, ItemStack> handler) {
        gameBus().addListener(toLoaderPriority(priority), (LivingEntityUseItemEvent.Finish event) ->
                handler.accept(event.getEntity(), event.getItem()));
    }

    public static void onPlayerDestroyItem(BiConsumer<Player, ItemStack> handler) {
        gameBus().addListener((PlayerDestroyItemEvent event) ->
                handler.accept(event.getEntity(), event.getOriginal()));
    }

    public static void onAnvilUpdate(AnvilBlocker handler) {
        gameBus().addListener((AnvilUpdateEvent event) -> {
            if (handler.shouldCancel(event.getLeft(), event.getRight(), event.getPlayer())) {
                event.setCanceled(true);
            }
        });
    }

    public static void onGrindstonePlace(BiPredicate<ItemStack, ItemStack> shouldCancel) {
        gameBus().addListener((GrindstoneEvent.OnPlaceItem event) -> {
            if (shouldCancel.test(event.getTopItem(), event.getBottomItem())) {
                event.setCanceled(true);
            }
        });
    }

    public static void onFurnaceFuelBurnTime(BiFunction<ItemStack, Integer, @Nullable Integer> handler) {
        gameBus().addListener((FurnaceFuelBurnTimeEvent event) -> {
            Integer time = handler.apply(event.getItemStack(), event.getBurnTime());
            if (time != null) event.setBurnTime(time);
        });
    }

    // --- Loot, mob drops & spawn inhibition ---

    public static void onLootTableLoad(BiConsumer<ResourceLocation, LootTable> handler) {
        gameBus().addListener((LootTableLoadEvent event) -> handler.accept(event.getName(), event.getTable()));
    }

    public static void onLivingDrops(Priority priority, LivingDropsListener handler) {
        gameBus().addListener(toLoaderPriority(priority), (LivingDropsEvent event) -> {
//? if >=1.21.1 {
            /*int looting = event.getSource().getEntity() instanceof LivingEntity attacker
                    ? EnchantmentCompat.looting(attacker)
                    : 0;
*///?} else {
            int looting = event.getLootingLevel();
//?}
            handler.accept(event.getEntity(), event.getDrops(), looting, event.isRecentlyHit());
        });
    }

    public static void onMobSpawnPositionCheck(SpawnInhibitor shouldDeny) {
        gameBus().addListener((MobSpawnEvent.PositionCheck event) -> {
            if (shouldDeny.shouldDeny(event.getLevel().getLevel(), event.getX(), event.getY(), event.getZ())) {
//? if >=1.21.1 {
                /*event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
*///?} else {
                event.setResult(Event.Result.DENY);
//?}
            }
        });
    }

    // --- Tool combat & dynamic mainhand attack-damage attribute sync ---

    public static void onMainhandAttackDamageModifier(
            Predicate<ItemStack> matchesItem,
            Predicate<ItemStack> isUsable,
            ToDoubleFunction<ItemStack> combatDamage,
            ResourceLocation modifierId) {
//? if >=1.21.1 {
        /*gameBus().addListener((ItemAttributeModifierEvent event) -> {
            ItemStack stack = event.getItemStack();
            if (!matchesItem.test(stack)) return;
            for (var entry : event.getModifiers()) {
                var modifier = entry.modifier();
                if (!entry.attribute().equals(Attributes.ATTACK_DAMAGE)
                        || entry.slot() != EquipmentSlotGroup.MAINHAND
                        || !modifier.id().equals(modifierId)) continue;
                if (!isUsable.test(stack)) {
                    event.removeModifier(entry.attribute(), modifier.id());
                    return;
                }
                double damage = combatDamage.applyAsDouble(stack);
                if (modifier.amount() != damage) {
                    event.replaceModifier(
                            entry.attribute(),
                            new AttributeModifier(modifier.id(), damage, modifier.operation()),
                            entry.slot());
                }
                return;
            }
        });
*///?}
    }

    public static void onLivingIncomingDamage(IncomingDamageModifier modifier) {
//? if >=1.21.1 {
        /*gameBus().addListener((LivingIncomingDamageEvent event) -> {
            float damage = modifier.modify(event.getEntity(), event.getSource(), event.getAmount());
            if (damage > event.getAmount()) event.setAmount(damage);
        });
*///?}
    }

    public static void onLivingPreDamage(LivingPreDamageListener listener) {
//? if >=1.21.1 {
        /*gameBus().addListener((LivingDamageEvent.Pre event) ->
                listener.accept(event.getEntity(), event.getSource(), event.getNewDamage(), false));
*///?} else {
        gameBus().addListener((LivingHurtEvent event) ->
                listener.accept(event.getEntity(), event.getSource(), event.getAmount(), true));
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
//?}
}
