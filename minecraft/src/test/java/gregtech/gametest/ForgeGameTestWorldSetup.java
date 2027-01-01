package gregtech.gametest;

//? if <1.21.1 {
import gregtech.engine.mod.GregTechIdentity;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

/**
 * Aligns Forge 1.20.1's {@link GameTestServer} game rules with MC 1.21.1's {@code TEST_GAME_RULES}.
 * Forge 1.20.1 boots {@link GameTestServer} through {@code net.minecraft.server.Main} with default
 * {@link GameRules}, leaving random ticks, fire tick, mob spawning, and weather cycling active.
 */
@EventBusSubscriber(modid = GregTechIdentity.MOD_ID, bus = EventBusSubscriber.Bus.FORGE)
final class ForgeGameTestWorldSetup {
    private ForgeGameTestWorldSetup() {}

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        if (!(event.getServer() instanceof GameTestServer server)) return;
        GameRules rules = server.getWorldData().getGameRules();
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_RANDOMTICKING).set(0, null);
        rules.getRule(GameRules.RULE_DOFIRETICK).set(false, null);
    }
}
//?} else {
/*final class ForgeGameTestWorldSetup {
    private ForgeGameTestWorldSetup() {}
}
*///?}
