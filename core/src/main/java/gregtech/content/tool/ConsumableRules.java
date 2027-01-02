package gregtech.content.tool;

import gregtech.engine.block.OriginalBlockTooltipRules;

/** Counter, ignition-unit cost and original scanner text independent of platform item storage. */
public final class ConsumableRules {
    private ConsumableRules() {}

    public static long remainingAfter(long remaining, long amount) {
        return Math.max(0L, remaining - amount);
    }

    public static long ignitionUnits(long cost) {
        return (cost + 9999) / 10000;
    }

    public record BlastResistanceInfo(String formattedValue, String ratingKey) {}

    public static BlastResistanceInfo blastResistanceInfo(double resistance) {
        String value = OriginalBlockTooltipRules.blastNumber(resistance);
        String ratingKey = switch (OriginalBlockTooltipRules.blastRating(resistance)) {
            case TERRIBLE -> "message.gt6ce.scanner.blast_resistance.terrible";
            case GHAST -> "message.gt6ce.scanner.blast_resistance.ghast_proof";
            case CREEPER -> "message.gt6ce.scanner.blast_resistance.creeper_proof";
            case TNT -> "message.gt6ce.scanner.blast_resistance.tnt_proof";
            case DYNAMITE, IC2_NUKE_UNPROTECTED -> "message.gt6ce.scanner.blast_resistance.strong_dynamite_proof";
        };
        return new BlastResistanceInfo(value, ratingKey);
    }
}
