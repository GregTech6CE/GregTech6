package gregtech.api.material.form;

import gregtech.api.internal.AddonRuntime;

/**
 * Prefix names GregTech already generates, such as {@code dust}, {@code dustTiny}, {@code ingot} and {@code plantGtBerry},
 * plus prefixes an addon declared with {@code PrefixDeclaration}. Aliases known to GregTech, such as {@code casingSmall}
 * for the item casing, resolve here. {@link #exists} is true for an addon prefix after material startup.
 */
public final class GregTechPrefixes {
    private GregTechPrefixes() {}

    public static boolean exists(String name) { return AddonRuntime.services().prefixExists(name); }
}
