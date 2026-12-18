package gregtech;

import java.nio.file.Files;
import java.nio.file.Path;

public final class ConfigFileFormatting {
    private ConfigFileFormatting() {}

    public static void format(String modId, Path path) {
        if (!gregtech.engine.mod.GregTechIdentity.MOD_ID.equals(modId)) return;
        try {
            if (!Files.isRegularFile(path)) return;
            String before = Files.readString(path);
            String after = gregtech.util.ConfigSpacing.format(before);
            if (!before.equals(after)) Files.writeString(path, after);
        } catch (java.io.IOException failure) {
            com.mojang.logging.LogUtils.getLogger().warn("Cannot format configuration {}", path, failure);
        }
    }
}
