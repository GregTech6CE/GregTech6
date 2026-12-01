package gregtech.content.tool;

import gregtech.content.data.ToolBlockConversions;
import gregtech.content.block.machine.TankBlock;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.PocketToolItem;
import gregtech.content.item.behavior.ToolPlantHarvest;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.PoweredToolItem;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Owns the loot scope from native removal through player or machine drop settlement. */
public final class PlayerBlockHarvest {
    private static final ThreadLocal<Deque<Harvest>> HARVESTS = new ThreadLocal<>();

    private enum Publication {
        UNCLAIMED, EXPECTED, PUBLISHING, CLOSED
    }

    private enum RemovalSource {
        HARVEST_CALLBACK, ORIGINAL, OTHER
    }

    private enum RemovalTarget {
        PRESENT, VACATED, REPLACED
    }

    private static final class Harvest {
        final Player player;
        final ServerLevel level;
        final BlockPos pos;

        @Nullable
        final BlockEntity owner;

        final List<ItemStack> detachedDrops = new ArrayList<>();

        @Nullable
        BlockState state;

        @Nullable
        BlockState checkedPlant;

        boolean canHarvestPlant;

        @Nullable
        ToolBlockConversions.Plan plan;

        @Nullable
        ItemStack earlyConversionTool;

        @Nullable
        List<ItemStack> sampledLoot;

        @Nullable
        MachineLoot machineLoot;

        Publication publication = Publication.UNCLAIMED;
        boolean conversionWearCharged;
        boolean retainIce;

        Harvest(Player player, ServerLevel level, BlockPos pos) {
            this.player = player;
            this.level = level;
            this.pos = pos.immutable();
            this.owner = level.getBlockEntity(pos);
        }
    }

    private PlayerBlockHarvest() {}

    public static boolean run(Player player, ServerLevel level, BlockPos pos, BooleanSupplier destroy) {
        var harvest = new Harvest(player, level, pos);
        if (TankBlock.transferPending(harvest.owner)) return false;
        return run(harvest, destroy);
    }

    private static final class MachineLoot {
        final List<ItemStack> loot;
        final List<ItemEntity> removalDrops = new ArrayList<>();
        final UnaryOperator<ItemStack> insert;
        boolean removing = true;
        RemovalTarget target = RemovalTarget.PRESENT;
        // The outer remove operation invokes the callbacks of the original harvest target.
        RemovalSource removalSource = RemovalSource.HARVEST_CALLBACK;
        @Nullable BlockPos removalDropSource;
        @Nullable List<ItemEntity> awaitingDropEvent;

        MachineLoot(List<ItemStack> loot, UnaryOperator<ItemStack> insert) {
            this.loot = new ArrayList<>(loot);
            this.insert = insert;
        }
    }

    /** Uses the caller's preflighted loot and publishes the final drops after native removal. */
    public static boolean breakForMachine(Player actor, ServerLevel level, BlockPos pos, BlockState state,
            List<ItemStack> plannedLoot, UnaryOperator<ItemStack> insert, BooleanSupplier remove) {
        var harvest = new Harvest(actor, level, pos);
        var machine = new MachineLoot(plannedLoot, insert);
        harvest.machineLoot = machine;
        harvest.state = state;
        return run(harvest, () -> {
            boolean removed = remove.getAsBoolean();
            machine.removing = false;
            if (!removed || !dropsEnabled(level)) {
                // A later removal callback can disable block drops after inventory ejection.
                if (!level.restoringBlockSnapshots)
                    for (var entity : machine.removalDrops) level.addFreshEntity(entity);
                if (removed) harvest.detachedDrops.clear();
                return removed;
            }
            machine.loot.addAll(harvest.detachedDrops);
            // Owned overflow starts at the broken block. Native listeners can still move it.
            for (var entity : machine.removalDrops) {
                if (!entity.blockPosition().equals(pos))
                    entity.setPos(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            }
            harvest.publication = Publication.EXPECTED;
//? if >=1.21.1 {
/*            Block.dropResources(state, level, pos, harvest.owner, actor, ItemStack.EMPTY);
*///?} else {
            Block.dropResources(state, level, pos, harvest.owner, actor, ItemStack.EMPTY, false);
            // Forge has no final block-drops event. Route any native removal drops to the same output.
            for (var entity : machine.removalDrops) {
                if (!collectMachineDrop(entity, machine.insert)) level.addFreshEntity(entity);
            }
//?}
            harvest.detachedDrops.clear();
            return true;
        });
    }

    public static boolean dropsEnabled(ServerLevel level) {
        return !level.restoringBlockSnapshots && level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS);
    }

    @Nullable
    private static Harvest machineRemoval(LevelAccessor level, BlockPos pos) {
        var harvest = current();
        return harvest != null && harvest.level == level && harvest.pos.equals(pos)
                && harvest.machineLoot != null && harvest.machineLoot.removing ? harvest : null;
    }

    private static boolean originalTarget(Harvest harvest, BlockState state, @Nullable BlockEntity owner) {
        return harvest.machineLoot.target == RemovalTarget.PRESENT
                && state.is(harvest.state.getBlock()) && owner == harvest.owner;
    }

    /** A chunk write has installed the replacement, but the callback still belongs to the departing block. */
    public static void withBlockRemoval(LevelChunk chunk, Level level, BlockPos pos, BlockState oldState,
            BlockState replacement, Runnable remove) {
        var harvest = machineRemoval(level, pos);
        if (harvest == null) {
            remove.run();
            return;
        }
        var machine = harvest.machineLoot;
        boolean original = originalTarget(harvest, oldState, chunk.getBlockEntities().get(pos));
        if (!oldState.is(replacement.getBlock())) {
            machine.target = original && replacement.is(oldState.getFluidState().createLegacyBlock().getBlock())
                    ? RemovalTarget.VACATED
                    : RemovalTarget.REPLACED;
        }
        var previous = machine.removalSource;
        machine.removalSource = original ? RemovalSource.ORIGINAL : RemovalSource.OTHER;
        try {
            remove.run();
        } finally {
            machine.removalSource = previous;
        }
    }

    /** Native destroy requests loot before changing the block, so its live owner identifies the request. */
    public static void publishNativeDestroyLoot(Level level, BlockPos pos, BlockState state,
            @Nullable BlockEntity owner, Runnable publish) {
        var harvest = machineRemoval(level, pos);
        if (harvest == null) {
            publish.run();
            return;
        }
        if (originalTarget(harvest, state, owner)) return;
        var machine = harvest.machineLoot;
        var previous = machine.removalSource;
        machine.removalSource = RemovalSource.OTHER;
        try {
            publish.run();
        } finally {
            machine.removalSource = previous;
        }
    }

    private static boolean ownsRemovalDrops(Harvest harvest) {
        return switch (harvest.machineLoot.removalSource) {
            case ORIGINAL -> true;
            case OTHER -> false;
            case HARVEST_CALLBACK -> switch (harvest.machineLoot.target) {
                // Neighbor updates can eject sourced drops after the original callback returns.
                case VACATED -> true;
                case REPLACED -> false;
                case PRESENT -> originalTarget(harvest, harvest.level.getBlockState(harvest.pos),
                        harvest.level.getBlockEntity(harvest.pos));
            };
        };
    }

    public static boolean defersMachineLoot(LevelAccessor level, BlockPos pos, BlockState state,
            @Nullable BlockEntity owner, @Nullable Entity breaker) {
        var harvest = machineRemoval(level, pos);
        if (harvest == null || (owner != null && owner != harvest.owner)
                || (breaker != null && breaker != harvest.player) || !state.is(harvest.state.getBlock())) return false;
        // The outer callback can publish its original state after installing a replacement.
        return (harvest.machineLoot.removalSource == RemovalSource.HARVEST_CALLBACK && state == harvest.state)
                || ownsRemovalDrops(harvest);
    }

    /** Ejection callbacks supply their source block even when they spawn the item in another cell. */
    public static boolean captureMachineRemovalDrop(Level level, BlockPos source, Entity entity) {
        if (!(entity instanceof ItemEntity item)) return false;
        var harvest = machineRemoval(level, source);
        if (harvest == null || !ownsRemovalDrops(harvest)) return false;
        if (harvest.level.restoringBlockSnapshots) return true;
        // Direct inventory ejection still spawns natively with block drops disabled.
        if (!dropsEnabled(harvest.level)) return false;
        harvest.machineLoot.removalDrops.add(item);
        return true;
    }

    /** Carries the source block's position from a native removal callback to the item spawn. */
    public static void withRemovalDropSource(Level level, BlockPos source, Runnable spawn) {
        var harvest = current();
        var machine = harvest == null ? null : harvest.machineLoot;
        if (machine == null || !machine.removing || harvest.level != level) {
            spawn.run();
            return;
        }
        var previous = machine.removalDropSource;
        machine.removalDropSource = source;
        try {
            spawn.run();
        } finally {
            machine.removalDropSource = previous;
        }
    }

    public static boolean captureSourcedRemovalDrop(Level level, Entity entity) {
        var harvest = current();
        var machine = harvest == null ? null : harvest.machineLoot;
        var source = machine == null ? null : machine.removalDropSource;
        return source != null && captureMachineRemovalDrop(level, source, entity);
    }

    /** A native player harvest can publish its prepared state once during the block's harvest callback. */
    public static void publishPlayerHarvest(Level level, BlockPos pos, Player player, Runnable destroy) {
        var harvest = active(level, pos, player);
        if (harvest == null || harvest.machineLoot != null || harvest.publication != Publication.UNCLAIMED) {
            destroy.run();
            return;
        }
        harvest.publication = Publication.EXPECTED;
        try {
            destroy.run();
        } finally {
            if (harvest.publication == Publication.EXPECTED) harvest.publication = Publication.UNCLAIMED;
        }
    }

    /** Only the claimed dropResources invocation sees the harvest plan, including during nested events. */
    public static void publishDrops(BlockState state, Level level, BlockPos pos, @Nullable Entity breaker,
            Runnable publish) {
        var harvest = current();
        if (harvest == null) {
            publish.run();
            return;
        }
        var previous = harvest.publication;
        boolean claimed = previous == Publication.EXPECTED && harvest.state == state
                && harvest.level == level && harvest.pos.equals(pos) && harvest.player == breaker;
        harvest.publication = claimed ? Publication.PUBLISHING : Publication.CLOSED;
        try {
            publish.run();
        } finally {
            harvest.publication = claimed ? Publication.CLOSED : previous;
        }
    }

    @Nullable
    private static MachineLoot machinePublication() {
        var harvest = current();
        return harvest != null && harvest.publication == Publication.PUBLISHING ? harvest.machineLoot : null;
    }

    /** Leaves the native collector in charge of publishing items that overflow the machine. */
    @Nullable
    public static UnaryOperator<ItemStack> machineCollector() {
        var machine = machinePublication();
        return machine == null ? null : machine.insert;
    }

    /** Binds NeoForge's final drop event to the list from this exact native publication. */
    public static void publishDropEvent(List<ItemEntity> drops, Runnable publish) {
        var machine = machinePublication();
        if (machine == null) {
            publish.run();
            return;
        }
        drops.addAll(machine.removalDrops);
        machine.awaitingDropEvent = drops;
        try {
            publish.run();
        } finally {
            machine.awaitingDropEvent = null;
        }
    }

    @Nullable
    public static UnaryOperator<ItemStack> claimDropEvent(List<ItemEntity> drops) {
        var machine = machinePublication();
        if (machine == null || machine.awaitingDropEvent != drops) return null;
        machine.awaitingDropEvent = null;
        return machine.insert;
    }

    /** Returns true when a drop has no item left to spawn. */
    public static boolean collectMachineDrop(ItemEntity entity, UnaryOperator<ItemStack> insert) {
        if (!entity.isAlive() || entity.getItem().isEmpty()) return true;
        var remainder = insert.apply(entity.getItem());
        if (remainder.isEmpty()) return true;
        entity.setItem(remainder);
        return false;
    }

    private static boolean run(Harvest harvest, BooleanSupplier destroy) {
        var harvests = HARVESTS.get();
        if (harvests == null) {
            harvests = new ArrayDeque<>();
            HARVESTS.set(harvests);
        }
        harvests.push(harvest);
        try {
            boolean destroyed = destroy.getAsBoolean();
            // A break can remove a host without publishing its ordinary loot.
            for (var drop : harvest.detachedDrops) Block.popResource(harvest.level, harvest.pos, drop);
            return destroyed;
        } finally {
            harvests.pop();
            if (harvests.isEmpty()) HARVESTS.remove();
        }
    }

    @Nullable
    private static Harvest current() {
        var harvests = HARVESTS.get();
        return harvests == null ? null : harvests.peek();
    }

    public static boolean deferRemovalDrop(BlockEntity owner, ItemStack drop) {
        var harvest = current();
        if (harvest == null || harvest.owner != owner) return false;
        if (!harvest.player.isCreative()) harvest.detachedDrops.add(drop);
        return true;
    }

    @Nullable
    private static Harvest active(Level level, BlockPos pos, @Nullable Entity player) {
        var harvest = current();
        return harvest != null && harvest.player == player && harvest.level == level && harvest.pos.equals(pos)
                ? harvest
                : null;
    }

    public static boolean usesGrassToolRules(Player player, ItemStack tool) {
        return !player.isCreative() && (tool.getItem() instanceof GTToolItem || tool.getItem() instanceof PoweredToolItem);
    }

    /** Forge checks harvest before early plant loot, and NeoForge checks it afterward. */
    public static boolean checkHarvest(BlockGetter level, BlockPos pos, BlockState state, Player player,
            BooleanSupplier check) {
        if (!(state.getBlock() instanceof DoublePlantBlock) || ToolPlantHarvest.isGrass(state)
                || !(level instanceof ServerLevel server)) return check.getAsBoolean();
        var harvest = active(server, pos, player);
        if (harvest == null || harvest.machineLoot != null) return check.getAsBoolean();
        if (harvest.checkedPlant != state) {
            harvest.canHarvestPlant = check.getAsBoolean();
            harvest.checkedPlant = state;
        }
        return harvest.canHarvestPlant;
    }

    //? if >=1.21.1 {
    /*public static void prepareEarlyGrassDrops(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        if (!state.is(Blocks.TALL_GRASS)) return;
        var harvest = active(level, pos, player);
        if (harvest != null) prepareBeforePlantDrops(harvest, state);
    }
    *///?}

    /** Double plants publish their real loot from playerWillDestroy and later harvest with an air state. */
    public static void prepareEarlyPlantDrops(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        var harvest = active(level, pos, player);
        // Grass uses the decision from the native player break before this callback.
        if (harvest == null || harvest.machineLoot != null || player.isCreative() || ToolPlantHarvest.isGrass(state)) return;
//? if >=1.21.1 {
/*        boolean allowed = checkHarvest(level, pos, state, player, () -> state.canHarvestBlock(level, pos, player));
*///?} else {
        boolean allowed = harvest.checkedPlant == state && harvest.canHarvestPlant;
//?}
        if (allowed) {
            prepareBeforePlantDrops(harvest, state);
        } else {
            harvest.state = state;
        }
    }

    private static void prepareBeforePlantDrops(Harvest harvest, BlockState state) {
        var tool = harvest.player.getMainHandItem();
        prepare(harvest.level, harvest.pos, state, harvest.player);
        if (harvest.plan != null && harvest.plan.damage() > 0) harvest.earlyConversionTool = tool;
    }

    public static void prepare(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        var harvest = active(level, pos, player);
        if (harvest == null || harvest.state == state) return;
        harvest.state = state;
        ItemStack tool = player.getMainHandItem();
        var owner = level.getBlockEntity(pos);
        harvest.plan = ToolBlockConversions.plan(level, state, tool, () -> {
            harvest.sampledLoot = Block.getDrops(state, level, pos, owner, player, tool);
            return harvest.sampledLoot;
        });
        if (harvest.plan != null
                || state.hasBlockEntity()
                || state.getDestroySpeed(level, pos) < 0
                || !player.mayBuild()
                || !level.mayInteract(player, pos)) return;

        Block block = state.getBlock();
        boolean ice = block instanceof IceBlock || state.is(Blocks.PACKED_ICE);
        boolean pocketSaw = tool.getItem() instanceof PocketToolItem pocket
                && pocket.activeType() == GTToolType.SAW
                && GTToolHelper.isUsable(tool);
        List<ItemStack> drops = null;
        if (pocketSaw && (ice || state.is(BlockTags.LEAVES))) {
            drops = List.of(new ItemStack(block));
            harvest.retainIce = ice;
        } else if (tool.getItem() instanceof ElectricToolItem electric && tool.isCorrectToolForDrops(state)) {
            if (electric.toolName().equals("Chainsaw")) {
                if (ice) {
                    var item = new ItemStack(block);
                    if (!item.isEmpty()) {
                        drops = Block.getDrops(state, level, pos, owner, player, tool);
                        if (drops.isEmpty()) {
                            drops = List.of(item);
                            harvest.retainIce = true;
                        }
                    }
                } else {
                    drops = ElectricChainsawHarvest.shearLeaves(level, pos, state, player, tool);
                }
            } else if (electric.toolName().equals("Trimmer")) {
                var drop = ElectricUtilityHarvest.trimmerDrop(level, state);
                if (!drop.isEmpty()) drops = List.of(drop);
            }
        }
        if (drops != null) harvest.plan = new ToolBlockConversions.Plan(drops, 0);
    }

    public static ItemStack earlyConversionTool(ItemStack tool, Level level, BlockPos pos, Player player) {
        var harvest = active(level, pos, player);
        return harvest != null && harvest.earlyConversionTool != null ? harvest.earlyConversionTool : tool;
    }

    public static boolean chargeConversionWear(
            ItemStack tool, Level level, BlockState state, BlockPos pos, Player player) {
        var harvest = active(level, pos, player);
        if (harvest == null || harvest.state != state || harvest.plan == null || harvest.plan.damage() <= 0)
            return false;
        if (!harvest.conversionWearCharged) {
            harvest.conversionWearCharged = true;
            GTToolHelper.damageForUse(tool, harvest.plan.damage(), player);
        }
        return true;
    }

    public static List<ItemStack> drops(
            BlockState state,
            ServerLevel level,
            BlockPos pos,
            @Nullable BlockEntity owner,
            @Nullable Entity breaker,
            ItemStack tool,
            Supplier<List<ItemStack>> ordinaryLoot) {
        var machine = machinePublication();
        if (machine != null) return machine.loot;
        var harvest = active(level, pos, breaker);
        if (harvest == null || harvest.publication != Publication.PUBLISHING) return ordinaryLoot.get();
        var drops = harvest.plan == null ? harvest.sampledLoot : harvest.plan.drops();
        if (drops == null) drops = ordinaryLoot.get();
        var plant = GTToolHelper.isUsable(tool)
                ? ToolPlantHarvest.drop(GTToolHelper.getType(tool), tool, level, state)
                : ItemStack.EMPTY;
        boolean hasDetachedDrops = harvest.owner == owner && !harvest.detachedDrops.isEmpty();
        if (plant.isEmpty() && !hasDetachedDrops) return drops;
        var combined = new ArrayList<>(drops);
        if (!plant.isEmpty()) combined.add(plant);
        if (hasDetachedDrops) {
            combined.addAll(harvest.detachedDrops);
            harvest.detachedDrops.clear();
        }
        return combined;
    }

    public static boolean retainsIce(Level level, BlockPos pos, Player player, BlockState state) {
        var harvest = active(level, pos, player);
        return harvest != null && harvest.state == state && harvest.retainIce;
    }
}
