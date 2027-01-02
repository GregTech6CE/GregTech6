package gregtech.testcompat;

import com.mojang.authlib.GameProfile;
import gregtech.bridge.stack.NbtCompat;
import gregtech.engine.fluid.FluidAmount;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Test-only player and block-interaction compatibility helpers across Forge 1.20.1 and NeoForge 1.21.1.
 */
public final class TestGameCompat {
    private TestGameCompat() {}

    public static FluidAmount taggedWater(String value) {
        var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var data = new CompoundTag();
        data.putString("FluidName", "minecraft:water");
        data.putInt("Amount", 500);
        var marker = new CompoundTag();
        marker.putString("marker", value);
        data.put("Tag", marker);
        var water = NbtCompat.readFluid(data, lookup);
        if (water.isPlain()) throw new AssertionError("Lost test fluid metadata");
        return water;
    }

    /** Creates a survival mock player for GameTests. */
    public static Player mockPlayer(GameTestHelper helper) {
        return mockPlayer(helper, GameType.SURVIVAL);
    }

    /** Creates a {@link ServerPlayer} with an embedded silent packet listener in {@code gameType}. */
    public static ServerPlayer serverPlayer(ServerLevel level, String name, GameType gameType) {
        return serverPlayer(level, name, gameType, null);
    }

    public static ServerPlayer serverPlayer(
            ServerLevel level, String name, GameType gameType, @Nullable Consumer<Packet<?>> packetSink) {
        return serverPlayer(level, name, gameType, packetSink, null);
    }

//? if >=1.21.1 {
    /*public static Player mockPlayer(GameTestHelper helper, GameType gameType) {
        var player = helper.makeMockPlayer(gameType);
        player.getAbilities().instabuild = gameType == GameType.CREATIVE;
        return player;
    }

    public static ServerPlayer serverPlayer(
            ServerLevel level, String name, GameType gameType, @Nullable Consumer<Packet<?>> packetSink,
            @Nullable Consumer<EquipmentSlot> breakSink) {
        var profile = new GameProfile(UUID.randomUUID(), name);
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        var player = new ServerPlayer(
                level.getServer(), level, profile, net.minecraft.server.level.ClientInformation.createDefault()) {
            @Override
            public void onEquippedItemBroken(net.minecraft.world.item.Item item, EquipmentSlot slot) {
                if (breakSink != null) breakSink.accept(slot);
                super.onEquippedItemBroken(item, slot);
            }
        };
        player.connection = new ServerGamePacketListenerImpl(
                level.getServer(),
                connection,
                player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false)) {
            @Override
            public void send(Packet<?> packet) {
                if (packetSink != null) packetSink.accept(packet);
            }

            @Override
            public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
                if (packetSink != null) packetSink.accept(packet);
            }
        };
        player.setGameMode(gameType);
        return player;
    }

    public static ServerPlayer placedServerPlayer(ServerLevel level, String name) {
        var profile = new GameProfile(UUID.randomUUID(), name);
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        var player = new ServerPlayer(
                level.getServer(), level, profile, net.minecraft.server.level.ClientInformation.createDefault());
        try {
            level.getServer()
                    .getPlayerList()
                    .placeNewPlayer(
                            connection,
                            player,
                            net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
        } catch (UnsupportedOperationException unsentLoginPayload) {
            // The embedded connection has no negotiated client channels; the player is registered already.
        }
        return player;
    }

    public static boolean useItemOn(
            BlockState state,
            ItemStack stack,
            Level level,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        return state.useItemOn(stack, level, player, hand, hit).consumesAction();
    }

    public static ItemStack cloneItemStack(BlockState state, Level level, BlockPos pos, Player player) {
        return state.getBlock()
                .getCloneItemStack(
                        state, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false), level, pos, player);
    }

    public static List<SoundEvent> captureLevelSounds(ServerLevel level, BlockPos targetPos, Runnable action) {
        List<SoundEvent> recorded = new ArrayList<>();
        Consumer<net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition> listener = event -> {
            if (event.getLevel() == level
                    && event.getSound() != null
                    && BlockPos.containing(event.getPosition()).equals(targetPos)) {
                recorded.add(event.getSound().value());
            }
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(listener);
        try {
            action.run();
        } finally {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(listener);
        }
        return recorded;
    }
*///?} else {
    /** Creates a mock player configured for {@code gameType} (survival or creative). */
    public static Player mockPlayer(GameTestHelper helper, GameType gameType) {
        var player = helper.makeMockPlayer();
        player.getAbilities().instabuild = gameType == GameType.CREATIVE;
        return player;
    }

    /** Creates a {@link ServerPlayer} with an embedded connection forwarding outbound packets to {@code packetSink}. */
    public static ServerPlayer serverPlayer(
            ServerLevel level, String name, GameType gameType, @Nullable Consumer<Packet<?>> packetSink,
            @Nullable Consumer<EquipmentSlot> breakSink) {
        var profile = new GameProfile(UUID.randomUUID(), name);
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        var player = new ServerPlayer(level.getServer(), level, profile) {
            @Override
            public void broadcastBreakEvent(EquipmentSlot slot) {
                if (breakSink != null) breakSink.accept(slot);
                super.broadcastBreakEvent(slot);
            }
        };
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), connection, player) {
            @Override
            public void send(Packet<?> packet) {
                if (packetSink != null) packetSink.accept(packet);
            }

            @Override
            public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
                if (packetSink != null) packetSink.accept(packet);
            }
        };
        player.setGameMode(gameType);
        return player;
    }

    /** Registers a real {@link ServerPlayer} in the server's {@code PlayerList} using an embedded connection. */
    public static ServerPlayer placedServerPlayer(ServerLevel level, String name) {
        var profile = new GameProfile(UUID.randomUUID(), name);
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        var player = new ServerPlayer(level.getServer(), level, profile);
        try {
            level.getServer().getPlayerList().placeNewPlayer(connection, player);
        } catch (UnsupportedOperationException unsentLoginPayload) {
            // The embedded connection has no negotiated client channels; the player is registered already.
        }
        return player;
    }

    /** Invokes item-on-block interaction directly without falling through to empty-hand use on 1.21.1. */
    public static boolean useItemOn(
            BlockState state,
            ItemStack stack,
            Level level,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        return state.use(level, player, hand, hit).consumesAction();
    }

    /** Invokes pick-block cloning across Forge 1.20.1 and NeoForge 1.21.1. */
    public static ItemStack cloneItemStack(BlockState state, Level level, BlockPos pos, Player player) {
        return state.getBlock().getCloneItemStack(level, pos, state);
    }

    /** Captures positional level sounds emitted at {@code targetPos} during {@code action}. */
    public static List<SoundEvent> captureLevelSounds(ServerLevel level, BlockPos targetPos, Runnable action) {
        List<SoundEvent> recorded = new ArrayList<>();
        Consumer<net.minecraftforge.event.PlayLevelSoundEvent.AtPosition> listener = event -> {
            if (event.getLevel() == level
                    && event.getSound() != null
                    && BlockPos.containing(event.getPosition()).equals(targetPos)) {
                recorded.add(event.getSound().value());
            }
        };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
        try {
            action.run();
        } finally {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
        }
        return recorded;
    }
//?}
}
