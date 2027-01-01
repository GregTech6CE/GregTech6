package gregtech.content.tool;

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
        String value = (int) resistance + "." + (((int) (resistance * 10)) % 10);
        String ratingKey = resistance < 4
                ? "message.gt6ce.scanner.blast_resistance.terrible"
                : resistance < 12
                        ? "message.gt6ce.scanner.blast_resistance.ghast_proof"
                        : resistance < 16
                                ? "message.gt6ce.scanner.blast_resistance.creeper_proof"
                                : resistance <= 40
                                        ? "message.gt6ce.scanner.blast_resistance.tnt_proof"
                                        : "message.gt6ce.scanner.blast_resistance.strong_dynamite_proof";
        return new BlastResistanceInfo(value, ratingKey);
    }
}
