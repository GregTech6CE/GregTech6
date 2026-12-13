package gregtech.api.internal;

import java.util.regex.Pattern;
import org.jetbrains.annotations.ApiStatus;

/** Shared name patterns so each check does not recompile a regex. */
@ApiStatus.Internal
public final class AddonNames {
    /** Loader mod id used as {@code addonId()}. Two to 64 characters. */
    public static final Pattern ADDON_ID = Pattern.compile("[a-z][a-z0-9_]{1,63}");
    /** Lower-case registry path: one to 64 characters. */
    public static final Pattern LOWER_PATH = Pattern.compile("[a-z][a-z0-9_]{0,63}");
    /** Material and composition names. */
    public static final Pattern MATERIAL = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");
    /** Recipe-map and structure-key names. */
    public static final Pattern RECIPE_MAP = Pattern.compile("[a-z0-9_.]+");
    /** Machine type: letters, digits and underscore. */
    public static final Pattern MACHINE_TYPE = Pattern.compile("[a-z0-9_]+");
    /** Texture path: {@code namespace:path.png}. */
    public static final Pattern TEXTURE = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+\\.png");
    /** Slash-separated path segments, each optionally using {@code .}, {@code _} or {@code -}. */
    public static final Pattern SEGMENT_PATH = Pattern.compile(
            "[a-z0-9]+(?:[._-][a-z0-9]+)*(?:/[a-z0-9]+(?:[._-][a-z0-9]+)*)*");
    /** Prefix name: lower-case first letter, then letters and digits, up to 64 characters. */
    public static final Pattern PREFIX_NAME = Pattern.compile("[a-z][A-Za-z0-9]{0,63}");
    /** Lower-case resource path: letters, digits and {@code / . _ -}. */
    public static final Pattern RESOURCE_PATH = Pattern.compile("[a-z0-9/._-]+");
    /** Resource namespace part: letters, digits and {@code . _ -}, no slash. */
    public static final Pattern RESOURCE_NAMESPACE = Pattern.compile("[a-z0-9_.-]+");

    private AddonNames() {}

    @ApiStatus.Internal
    public static boolean isReservedAddonId(String id) {
        return "gt6ce".equals(id) || "gregtech6".equals(id) || "minecraft".equals(id);
    }

    /** An addon may refer to built-in namespaces, but cannot claim them as its identity. */
    public static boolean isAddonId(String id) {
        return matches(ADDON_ID, id) && !isReservedAddonId(id);
    }

    public static String requireAddonId(String id) {
        if (!isAddonId(id)) {
            if (isReservedAddonId(id)) throw new IllegalArgumentException("Addon mod ID is reserved: " + id);
            throw new IllegalArgumentException("Invalid addon mod ID: " + id);
        }
        return id;
    }

    public static boolean matches(Pattern pattern, String value) {
        return value != null && pattern.matcher(value).matches();
    }
}
