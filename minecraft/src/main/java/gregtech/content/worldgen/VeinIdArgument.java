package gregtech.content.worldgen;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * Parses a case-insensitive vein or ore-layer identifier token with an optional {@code namespace:} prefix.
 *
 * <p>Unlike {@link net.minecraft.commands.arguments.ResourceLocationArgument}, uppercase ASCII letters are accepted so
 * {@code WorldgenLocate#normalizeVeinQuery} can match vein IDs case-insensitively while preserving any explicit
 * namespace prefix (such as {@code minecraft:} or {@code other:}) for rejection.
 */
final class VeinIdArgument implements ArgumentType<String> {
    private static final SimpleCommandExceptionType INVALID_ID =
            new SimpleCommandExceptionType(Component.translatable("argument.id.invalid"));
    private static final Collection<String> EXAMPLES = List.of("galena_sphalerite", "gt6ce:coal", "Coal");

    private VeinIdArgument() {}

    static VeinIdArgument veinId() {
        return new VeinIdArgument();
    }

    static String getVeinId(CommandContext<?> context, String name) {
        return context.getArgument(name, String.class);
    }

    @Override
    public String parse(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        while (reader.canRead() && isAllowedChar(reader.peek())) {
            reader.skip();
        }
        String token = reader.getString().substring(start, reader.getCursor());
        if (token.isEmpty()) {
            throw INVALID_ID.createWithContext(reader);
        }
        return token;
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    private static boolean isAllowedChar(char c) {
        return (c >= '0' && c <= '9')
                || (c >= 'a' && c <= 'z')
                || (c >= 'A' && c <= 'Z')
                || c == '_'
                || c == ':'
                || c == '/'
                || c == '.'
                || c == '-';
    }
}
