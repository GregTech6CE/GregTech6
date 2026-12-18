package gregtech.content.multiblock;

import gregtech.content.multiblock.MultiblockSceneFilter.Cell;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;
import org.jspecify.annotations.Nullable;

/** Assigns multiblock preview cells into ordered cumulative build stages (auto-derived or attribute-overridden). */
public final class MultiblockStagePlanner {
    private static final List<String> AUTO_ORDER = List.of("foundation", "core", "shell", "cap", "extension");

    private MultiblockStagePlanner() {}

    /** When {@code labelOverride} is null, callers localize via {@code guideme.gt6ce.scene.stage.<key>}. */
    public record Stage(String key, @Nullable String labelOverride) {}

    public record Plan(List<Stage> stages, int[] cellStage) {}

    /** Derives non-empty stages from shell classification and vertical bounds. */
    public static Plan auto(List<Cell> cells, boolean[] outerShell) {
        int count = cells.size();
        if (count == 0) return new Plan(List.of(), new int[0]);

        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (Cell cell : cells) {
            if (cell.repeating()) continue;
            minY = Math.min(minY, cell.y());
            maxY = Math.max(maxY, cell.y());
        }
        if (minY == Integer.MAX_VALUE) {
            for (Cell cell : cells) {
                minY = Math.min(minY, cell.y());
                maxY = Math.max(maxY, cell.y());
            }
        }

        int[] bucket = new int[count];
        for (int i = 0; i < count; i++) {
            Cell cell = cells.get(i);
            if (cell.repeating()) bucket[i] = 4;
            else if (cell.y() == minY) bucket[i] = 0;
            else if (!cell.controller() && !outerShell[i]) bucket[i] = 1;
            else if (cell.y() == maxY) bucket[i] = 3;
            else bucket[i] = 2;
        }

        List<Stage> candidates = new ArrayList<>(AUTO_ORDER.size());
        for (String key : AUTO_ORDER) candidates.add(new Stage(key, null));
        return compact(candidates, bucket);
    }

    /**
     * Parses a semicolon-separated stage spec such as {@code y=-2;y=-1..1;role=CASING;part=coil;rest}.
     * Falls back to {@link #auto} when {@code spec} is null or blank.
     */
    public static Plan parse(@Nullable String spec, List<Cell> cells, boolean[] outerShell) {
        if (spec == null || spec.isBlank()) return auto(cells, outerShell);
        List<ParsedStage> parsed = new ArrayList<>();
        for (String raw : spec.split(";")) {
            String token = raw.trim();
            if (token.isEmpty()) continue;
            parsed.add(parseStage(token));
        }
        if (parsed.isEmpty()) return auto(cells, outerShell);

        int count = cells.size();
        int[] rawStage = new int[count];
        Arrays.fill(rawStage, -1);
        for (int s = 0; s < parsed.size(); s++) {
            BiPredicate<Cell, Boolean> matcher = parsed.get(s).matcher();
            for (int i = 0; i < count; i++) {
                if (rawStage[i] < 0 && matcher.test(cells.get(i), outerShell[i])) rawStage[i] = s;
            }
        }

        boolean hasLeftover = false;
        int leftoverIndex = parsed.size();
        for (int i = 0; i < count; i++) {
            if (rawStage[i] < 0) {
                rawStage[i] = leftoverIndex;
                hasLeftover = true;
            }
        }

        List<Stage> candidates = new ArrayList<>(parsed.size() + (hasLeftover ? 1 : 0));
        for (ParsedStage entry : parsed) candidates.add(entry.stage());
        if (hasLeftover) candidates.add(new Stage("rest", null));
        return compact(candidates, rawStage);
    }

    private static Plan compact(List<Stage> candidates, int[] rawStage) {
        int[] remap = new int[candidates.size()];
        Arrays.fill(remap, -1);
        List<Stage> stages = new ArrayList<>();
        for (int s = 0; s < candidates.size(); s++) {
            boolean used = false;
            for (int value : rawStage) {
                if (value == s) {
                    used = true;
                    break;
                }
            }
            if (used) {
                remap[s] = stages.size();
                stages.add(candidates.get(s));
            }
        }

        int[] assigned = new int[rawStage.length];
        for (int i = 0; i < rawStage.length; i++) assigned[i] = remap[rawStage[i]];
        return new Plan(List.copyOf(stages), assigned);
    }

    private record ParsedStage(Stage stage, BiPredicate<Cell, Boolean> matcher) {}

    private static ParsedStage parseStage(String token) {
        String[] clauses = token.split(",");
        List<BiPredicate<Cell, Boolean>> matchers = new ArrayList<>(clauses.length);
        for (String rawClause : clauses) {
            String clause = rawClause.trim();
            if (clause.isEmpty()) throw new IllegalArgumentException("Empty stage clause in '" + token + "'");
            matchers.add(parseClause(clause));
        }
        BiPredicate<Cell, Boolean> combined = (cell, outer) -> {
            for (BiPredicate<Cell, Boolean> clause : matchers) {
                if (clause.test(cell, outer)) return true;
            }
            return false;
        };
        String normalized = token.toLowerCase(Locale.ROOT);
        if (normalized.equals("rest") || normalized.equals("*"))
            return new ParsedStage(new Stage("rest", null), combined);
        if (normalized.equals("core") || normalized.equals("interior"))
            return new ParsedStage(new Stage("core", null), combined);
        if (normalized.equals("shell")) return new ParsedStage(new Stage("shell", null), combined);
        if (normalized.equals("repeat") || normalized.equals("extension"))
            return new ParsedStage(new Stage("extension", null), combined);
        return new ParsedStage(new Stage("custom", token), combined);
    }

    private static BiPredicate<Cell, Boolean> parseClause(String clause) {
        String lower = clause.toLowerCase(Locale.ROOT);
        if (lower.equals("rest") || lower.equals("*")) return (cell, outer) -> true;
        if (lower.equals("core") || lower.equals("interior")) return (cell, outer) -> !cell.controller() && !outer;
        if (lower.equals("shell")) return (cell, outer) -> outer;
        if (lower.equals("repeat") || lower.equals("extension")) return (cell, outer) -> cell.repeating();

        int eq = clause.indexOf('=');
        if (eq <= 0 || eq == clause.length() - 1)
            throw new IllegalArgumentException("Unknown stage spec '" + clause + "'");
        String key = clause.substring(0, eq).trim().toLowerCase(Locale.ROOT);
        String value = clause.substring(eq + 1).trim();
        return switch (key) {
            case "y" -> parseYClause(value);
            case "role" -> (cell, outer) -> cell.role().name().equalsIgnoreCase(value);
            case "part" -> {
                String needle = value.toLowerCase(Locale.ROOT);
                yield (cell, outer) -> cell.partKey() != null
                        && cell.partKey().toLowerCase(Locale.ROOT).contains(needle);
            }
            default -> throw new IllegalArgumentException("Unknown stage key '" + key + "'");
        };
    }

    private static BiPredicate<Cell, Boolean> parseYClause(String value) {
        int dots = value.indexOf("..");
        if (dots < 0) {
            int exact = parseInt(value);
            return (cell, outer) -> cell.y() == exact;
        }
        String left = value.substring(0, dots).trim();
        String right = value.substring(dots + 2).trim();
        int low = left.isEmpty() ? Integer.MIN_VALUE : parseInt(left);
        int high = right.isEmpty() ? Integer.MAX_VALUE : parseInt(right);
        int min = Math.min(low, high);
        int max = Math.max(low, high);
        return (cell, outer) -> cell.y() >= min && cell.y() <= max;
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid integer in stage spec: '" + value + "'", e);
        }
    }
}
