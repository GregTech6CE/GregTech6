package gregtech.engine.energy;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.OptionalLong;

/** Pure-Java slider mapping, magnetic snap, clamping, parsing, and formatting for creative energy UIs. */
public final class CreativeEnergyMath {
    /** Normalized slider proximity within which dragging snaps gently to a preset tick. */
    public static final double SNAP_THRESHOLD = 0.018D;

    private CreativeEnergyMath() {}

    public static long clampRate(CreativeEnergySpec spec, long value) {
        return Math.max(spec.minRate(), Math.min(spec.maxRate(), value));
    }

    public static int clampPackets(CreativeEnergySpec spec, int value) {
        return Math.max(1, Math.min(spec.maxPackets(), value));
    }

    /** Overflow-safe multiplicative total output calculation. */
    public static long safeTotal(long rate, int packets) {
        if (rate <= 0L || packets <= 0) return 0L;
        return rate > Long.MAX_VALUE / packets ? Long.MAX_VALUE : rate * packets;
    }

    private static final long KIBI = 1_024L;
    private static final long MEBI = 1_048_576L;
    private static final long GIBI = 1_073_741_824L;

    /**
     * Parses a positive integer string with optional commas, spaces, and 1024-based
     * {@code k}/{@code M}/{@code G} suffixes (including decimal prefixes such as {@code 1.5k}).
     */
    public static OptionalLong parseAmount(String raw, long min, long max) {
        if (raw == null) return OptionalLong.empty();
        String cleaned = raw.trim().replace(",", "").replace("_", "").replace(" ", "");
        if (cleaned.isEmpty()) return OptionalLong.empty();

        long multiplier = 1L;
        char last = cleaned.charAt(cleaned.length() - 1);
        if (last == 'k' || last == 'K') {
            multiplier = KIBI;
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        } else if (last == 'm' || last == 'M') {
            multiplier = MEBI;
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        } else if (last == 'g' || last == 'G') {
            multiplier = GIBI;
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        if (cleaned.isEmpty()) return OptionalLong.empty();

        try {
            long parsed;
            if (cleaned.indexOf('.') >= 0) {
                double d = Double.parseDouble(cleaned);
                if (!Double.isFinite(d) || d <= 0.0D) return OptionalLong.empty();
                double scaled = d * multiplier;
                if (!Double.isFinite(scaled) || scaled > Long.MAX_VALUE) {
                    parsed = max;
                } else {
                    parsed = Math.round(scaled);
                }
            } else {
                long base = Long.parseLong(cleaned);
                if (base <= 0L) return OptionalLong.empty();
                if (base > Long.MAX_VALUE / multiplier) {
                    parsed = max;
                } else {
                    parsed = base * multiplier;
                }
            }
            return OptionalLong.of(Math.max(min, Math.min(max, parsed)));
        } catch (NumberFormatException ignored) {
            return OptionalLong.empty();
        }
    }

    /** Maps a rate value onto [0.0, 1.0] across piecewise-logarithmic preset segments. */
    public static double rateToRatio(long[] presets, long value) {
        int n = presets.length;
        if (n <= 1) return 0.0D;
        if (value <= presets[0]) return 0.0D;
        if (value >= presets[n - 1]) return 1.0D;
        int segments = n - 1;
        for (int i = 0; i < segments; i++) {
            long lo = presets[i];
            long hi = presets[i + 1];
            if (value <= hi) {
                double local = (Math.log(value) - Math.log(lo)) / (Math.log(hi) - Math.log(lo));
                return (i + Math.max(0.0D, Math.min(1.0D, local))) / segments;
            }
        }
        return 1.0D;
    }

    /** Maps a normalized [0.0, 1.0] slider ratio to a rate value with optional magnetic snapping. */
    public static long ratioToRate(long[] presets, double ratio, boolean snap) {
        int n = presets.length;
        if (n == 0) return 1L;
        if (n == 1) return presets[0];
        double clamped = Math.max(0.0D, Math.min(1.0D, ratio));
        int segments = n - 1;
        double scaled = clamped * segments;
        int nearest = (int) Math.round(scaled);
        if (snap && Math.abs(clamped - (double) nearest / segments) <= SNAP_THRESHOLD) {
            return presets[nearest];
        }
        int seg = Math.min(segments - 1, (int) Math.floor(scaled));
        double local = scaled - seg;
        long lo = presets[seg];
        long hi = presets[seg + 1];
        double value = Math.exp(Math.log(lo) + local * (Math.log(hi) - Math.log(lo)));
        return Math.max(lo, Math.min(hi, Math.round(value)));
    }

    /** Returns the matching preset index, or -1 if the value is between presets or outside the slider range. */
    public static int exactPresetIndex(long[] presets, long value) {
        for (int i = 0; i < presets.length; i++) {
            if (presets[i] == value) return i;
        }
        return -1;
    }

    /** Steps cleanly to the next higher (+1) or lower (-1) preset; keeps out-of-range values when stepping further out. */
    public static long stepPreset(long[] presets, long current, int delta) {
        if (presets.length == 0) return Math.max(1L, current);
        if (delta > 0) {
            for (long preset : presets) {
                if (preset > current) return preset;
            }
            return current;
        }
        if (delta < 0) {
            for (int i = presets.length - 1; i >= 0; i--) {
                if (presets[i] < current) return presets[i];
            }
            return current;
        }
        return current;
    }

    /** Linear mapping for integer packet count [1 .. maxPackets]. */
    public static double packetsToRatio(int packets, int maxPackets) {
        if (maxPackets <= 1) return 0.0D;
        int clamped = Math.max(1, Math.min(maxPackets, packets));
        return (double) (clamped - 1) / (maxPackets - 1);
    }

    public static int ratioToPackets(double ratio, int maxPackets) {
        if (maxPackets <= 1) return 1;
        double clamped = Math.max(0.0D, Math.min(1.0D, ratio));
        return 1 + (int) Math.round(clamped * (maxPackets - 1));
    }

    /** Compact 1024-based axis tick label: 8, 512, 2K, 128K, 1M. */
    public static String formatTickLabel(long value) {
        if (value >= GIBI) return (value / GIBI) + "G";
        if (value >= MEBI) return (value / MEBI) + "M";
        if (value >= KIBI) return (value / KIBI) + "K";
        return Long.toString(value);
    }

    /** Comma-grouped readable integer for footer summaries and tooltips. */
    public static String formatWithCommas(long value) {
        return NumberFormat.getIntegerInstance(Locale.ROOT).format(value);
    }
}
