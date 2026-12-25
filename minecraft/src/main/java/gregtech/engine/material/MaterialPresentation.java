package gregtech.engine.material;

import gregtech.api.material.*;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.Objects;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Minecraft display boundary for the single shared material model. */
public final class MaterialPresentation {
    private MaterialPresentation() {}

    public static MutableComponent name(GTMaterial material) {
        return Component.translatableWithFallback(material.getTranslationKey(), material.getDisplayNameFallback());
    }

    /**
     * Compiles a pure-Java {@link NameExpr} AST 1:1 into a wire-safe vanilla
     * {@link MutableComponent} tree using only {@code Component.translatable} and
     * {@code Component.translatableWithFallback} — zero {@code Language.getInstance()} probing,
     * zero baked {@code Component.literal}, and zero {@code ClientLanguage} mixins required.
     */
    public static MutableComponent toComponent(NameExpr expr) {
        Objects.requireNonNull(expr, "expr");
        if (expr instanceof NameExpr.Key key) {
            return key.fallback() != null
                    ? Component.translatableWithFallback(key.key(), key.fallback())
                    : Component.translatable(key.key());
        }
        if (expr instanceof NameExpr.Material mat) {
            String baseKey = "material.gt6ce." + mat.matId();
            MutableComponent base = mat.fallback() != null
                    ? Component.translatableWithFallback(baseKey, mat.fallback())
                    : Component.translatable(baseKey);
            if (mat.slot() != null && !mat.slot().isEmpty()) {
                return Component.translatableWithFallback(baseKey + "." + mat.slot(), "%s", base);
            }
            return base;
        }
        if (expr instanceof NameExpr.Format fmt) {
            var args = fmt.args();
            Object[] compArgs = new Object[args.size()];
            for (int i = 0; i < args.size(); i++) {
                compArgs[i] = toComponent(args.get(i));
            }
            MutableComponent base = Component.translatable(fmt.baseKey(), compArgs);
            if (fmt.qualifier() == null || fmt.qualifier().isEmpty()) {
                return base;
            }
            Object[] extendedArgs = new Object[compArgs.length + 1];
            System.arraycopy(compArgs, 0, extendedArgs, 0, compArgs.length);
            extendedArgs[compArgs.length] = base;
            return Component.translatableWithFallback(
                    fmt.baseKey() + "." + fmt.qualifier(), "%" + (compArgs.length + 1) + "$s", extendedArgs);
        }
        if (expr instanceof NameExpr.Override override) {
            return Component.translatableWithFallback(override.key(), "%s", toComponent(override.fallback()));
        }
        throw new AssertionError(
                "Unhandled NameExpr variant: " + expr.getClass().getName());
    }

    /**
     * Wire-safe, language-neutral material form name compiled directly from
     * {@link MaterialNameResolver#expressionFor(String, GTMaterial)} (with {@code legacyFallback}
     * preserved for addon prefixes outside the built-in catalog).
     */
    public static MutableComponent formName(String prefix, GTMaterial material, Component legacyFallback) {
        GTMaterial resolved = material.resolve();
        if ("rockGt".equals(prefix) && resolved.has(MaterialProperty.STONE) && !resolved.has(MaterialProperty.WOOD)) {
            String oredictKey = PrefixRegistry.sourceTranslationKey(prefix, material.getName());
            if ("Stone".equals(resolved.getName())) {
                return Component.translatableWithFallback(
                        oredictKey, "%s", Component.translatable("item.gt6ce.pebble_stone"));
            }
            Component mat = toComponent(new NameExpr.Material(
                    resolved.getName().toLowerCase(java.util.Locale.ROOT), "rock", resolved.getDisplayNameFallback()));
            Component legacyStone = Component.translatableWithFallback(
                    "item.gt6ce.rock_gt_stone", "%2$s", mat, Component.translatable("item.gt6ce.rock_gt", mat));
            Component stoneRock =
                    Component.translatableWithFallback("item.gt6ce.rock_gt.stone", "%2$s", mat, legacyStone);
            return Component.translatableWithFallback(oredictKey, "%s", stoneRock);
        }
        NameExpr expr = MaterialNameResolver.expressionFor(prefix, material);
        if (expr != null) {
            return toComponent(expr);
        }
        String key = PrefixRegistry.sourceTranslationKey(prefix, material.getName());
        return Component.translatableWithFallback(key, "%s", legacyFallback);
    }
}
