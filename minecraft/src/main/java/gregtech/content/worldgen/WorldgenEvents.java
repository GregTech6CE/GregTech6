package gregtech.content.worldgen;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;

public final class WorldgenEvents {
    private WorldgenEvents() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("gt6ce")
                .requires(source -> source.hasPermission(2))
                .then(literal("worldgen").then(WorldgenLocate.command("locate"))));
        dispatcher.register(
                literal("locate").requires(source -> source.hasPermission(2)).then(WorldgenLocate.command("gt6ce")));
    }
}
