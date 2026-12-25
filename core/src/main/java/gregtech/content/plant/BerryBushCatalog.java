package gregtech.content.plant;

/** Shared tint and identity of the string-producing cotton bush. */
public class BerryBushCatalog {
    protected BerryBushCatalog() {}

    /** GT6 {@code BushesGT} colours of one berry type. */
    public record BerryType(String id, int bush, int bloom, int immature, int berry) {}

    public static final BerryType DEFAULT = new BerryType("minecraft:string", 0x22cc22, 0x33cc33, 0x44cc44, 0xeeeeee);
    /** GT6 renders a bush that has no berry yet in this colour. */
    public static final int NO_BERRY_COLOUR = 0xff00ff;

    /** Stable block identity; cotton is the original string-producing default bush. */
    public static String blockPath(String id) {
        if (id == null || id.isEmpty()) return "bush";
        int colon = id.indexOf(':');
        if (colon >= 0) id = id.substring(colon + 1);
        return byId(id) == null ? null : "bush_cotton";
    }

    public static BerryType byId(String id) {
        if ("minecraft:string".equals(id) || "string".equals(id) || "default".equals(id)) return DEFAULT;
        return null;
    }

    /** The tint colour of a stage's render layer, exactly as GT6's {@code getRenderPasses2} picks it. */
    public static int stageColour(BerryType type, int stage) {
        BerryType resolved = type == null ? DEFAULT : type;
        return switch (stage) {
            case 1 -> resolved.bloom();
            case 2 -> resolved.immature();
            case 3 -> resolved.berry();
            default -> resolved.bush();
        };
    }

    /** Source inventory pass: cotton bushes show immature berries. */
    public static int inventoryColour(BerryType type) {
        return type == null ? NO_BERRY_COLOUR : type.immature();
    }
}
