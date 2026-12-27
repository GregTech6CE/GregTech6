package gregtech.gametest;

import gregtech.testcompat.TestGameCompat;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

public final class GameTestPlayers {
    private GameTestPlayers() {}

    /** A real server menu/session without pretending to complete optional mods' client handshakes. */
    public static ServerPlayer menuPlayer(GameTestHelper helper) {
        return TestGameCompat.serverPlayer(helper.getLevel(), "menu-test", GameType.CREATIVE);
    }
}
