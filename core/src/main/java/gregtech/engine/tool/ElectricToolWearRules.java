package gregtech.engine.tool;

import gregtech.content.tool.ElectricToolCatalog;

/** Original GT6 electric material wear, shared independently of EU storage and platform NBT. */
public final class ElectricToolWearRules {
    /** GT6 {@code GT_Tool_JackHammer_HV.getToolDamagePerDropConversion}. */
    public static final int JACKHAMMER_CONVERSION_COST = 200;

    private ElectricToolWearRules() {}

    public static long maximum(long durability) {
        long base = Math.max(0, durability);
        return base > Long.MAX_VALUE / 100 ? Long.MAX_VALUE : Math.max(1, base * 100);
    }

    public static int chanceBound(int quality) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(10L, quality * 20L));
    }

    public static long addDamage(long old, long amount) {
        return old > Long.MAX_VALUE - amount ? Long.MAX_VALUE : old + amount;
    }

    /** Total EU/wear cost for a JackHammer block break with hammer drop conversion. */
    public static long jackHammerBreakConversionCost(float hardness, int blockCost, int conversions) {
        long breakCost = hardness > 0.0F ? (long) Math.ceil(blockCost * hardness) : 0L;
        long conversionCost = Math.max(0L, conversions) * (long) JACKHAMMER_CONVERSION_COST;
        return addDamage(breakCost, conversionCost);
    }

    public static int scrapRandomBound(String tool) {
        return switch (tool) {
            case "Drill", "Mining Drill" -> 3;
            case "Mixer", ElectricToolCatalog.JACKHAMMER_NAME -> 7;
            case "Chainsaw" -> 9;
            case "Wrench" -> 17;
            case "Screwdriver" -> 5;
            case "BuzzSaw" -> 17;
            case "Trimmer" -> 16;
            default -> throw new IllegalArgumentException("Unknown electric tool " + tool);
        };
    }
}
