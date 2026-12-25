package gregtech.content.book;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.FluidCatalog;
import gregtech.content.data.MaterialDataRules;
import gregtech.content.data.MaterialPrefix;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Pure presentation planning for {@code <gt6ce:AlloyList />}: deterministic material icon priority
 * (including non-solid participants such as Air and Lava) and per-line wrapping flow geometry.
 */
public final class AlloyGuidePlan {

    /**
     * Representative solid-form priority for crucible alloy participants.
     *
     * <p>{@code ingot} covers metals and alloys; {@code dust} precedes {@code gem} so powdery
     * ingredients such as Redstone, Glowstone, and Carbon use their familiar dust icons before
     * falling through to gem/plate/sub-unit forms.</p>
     */
    public static final List<MaterialPrefix> SOLID_ICON_PRIORITY = List.of(
            MaterialPrefix.ingot,
            MaterialPrefix.dust,
            MaterialPrefix.gem,
            MaterialPrefix.plate,
            MaterialPrefix.nugget,
            MaterialPrefix.chunkGt,
            MaterialPrefix.stick);

    public enum FluidKind {
        VANILLA_WATER,
        VANILLA_LAVA,
        REGISTERED_FLUID
    }

    public sealed interface IconChoice permits ItemIcon, FluidIcon, ColorFallback {}

    public record ItemIcon(MaterialPrefix prefix) implements IconChoice {}

    public record FluidIcon(FluidKind kind, String fluidField, boolean gas) implements IconChoice {}

    public record ColorFallback(int rgb) implements IconChoice {}

    public record ItemSize(int width, int height) {}

    public record PlacedItem(int x, int y, int width, int height, int line) {}

    public record FlowLayout(List<PlacedItem> items, int width, int height, int lineCount) {}

    private AlloyGuidePlan() {}

    /**
     * Resolves a non-empty visual representation for {@code rawMaterial}.
     *
     * <p>Resolution order:
     * <ol>
     *   <li>{@link #SOLID_ICON_PRIORITY} ({@code ingot -> dust -> gem -> plate -> nugget -> chunkGt -> stick})</li>
     *   <li>Fluid/gas representation (vanilla Water/Lava or registered {@link FluidCatalog} entry, preferring
     *       ambient gas/liquid over molten)</li>
     *   <li>{@link MaterialPrefix#unit} marker item</li>
     *   <li>{@link ColorFallback} swatch using the material's color</li>
     * </ol>
     */
    public static IconChoice resolveIcon(
            GTMaterial rawMaterial, Predicate<MaterialPrefix> hasItem, Predicate<String> hasFluid) {
        Objects.requireNonNull(rawMaterial, "rawMaterial");
        Objects.requireNonNull(hasItem, "hasItem");
        Objects.requireNonNull(hasFluid, "hasFluid");
        GTMaterial material = rawMaterial.resolve();

        for (MaterialPrefix prefix : SOLID_ICON_PRIORITY) {
            if (hasItem.test(prefix)) {
                return new ItemIcon(prefix);
            }
        }

        FluidIcon fluid = resolveFluid(material, hasFluid);
        if (fluid != null) {
            return fluid;
        }

        if (hasItem.test(MaterialPrefix.unit)) {
            return new ItemIcon(MaterialPrefix.unit);
        }

        return new ColorFallback(material.getColor());
    }

    /** Whether a crucible participant represents the air-blast requirement (e.g., Steel). */
    public static boolean isAirBlastMaterial(GTMaterial material) {
        return material != null && "Air".equals(material.resolve().getName());
    }

    private static FluidIcon resolveFluid(GTMaterial material, Predicate<String> hasFluid) {
        String name = material.getName();
        if ("Water".equals(name)) {
            return new FluidIcon(FluidKind.VANILLA_WATER, "Water", false);
        }
        if ("Lava".equals(name)) {
            return new FluidIcon(FluidKind.VANILLA_LAVA, "Lava", false);
        }

        boolean preferGas = MaterialDataRules.ambientPhase(material) == MaterialDataRules.AmbientPhase.GAS;
        String bestField = null;
        FluidCatalog.FluidEntry bestEntry = null;
        int bestRank = Integer.MAX_VALUE;

        // Check canonical direct keys first so built-in fluids resolve even before generated aliases are bound.
        for (String key : List.of(name, "GenGas_" + name, "GenLiquid_" + name, "GenMolten_" + name)) {
            String canonical = FluidCatalog.canonicalField(key);
            FluidCatalog.FluidEntry entry = FluidCatalog.get(canonical);
            if (entry == null) continue;
            int rank = fluidRank(entry, preferGas);
            if (rank < bestRank && isAvailableFluid(canonical, entry, hasFluid)) {
                bestRank = rank;
                bestField = canonical;
                bestEntry = entry;
            }
        }

        if (bestRank > 0) {
            for (Map.Entry<String, FluidCatalog.FluidEntry> candidate :
                    FluidCatalog.all().entrySet()) {
                FluidCatalog.FluidEntry entry = candidate.getValue();
                if (!matchesMaterial(name, entry)) continue;
                int rank = fluidRank(entry, preferGas);
                if (rank < bestRank && isAvailableFluid(candidate.getKey(), entry, hasFluid)) {
                    bestRank = rank;
                    bestField = candidate.getKey();
                    bestEntry = entry;
                }
            }
        }

        if (bestEntry == null) {
            return null;
        }
        if (bestEntry.isVanillaLava()) {
            return new FluidIcon(FluidKind.VANILLA_LAVA, bestField, false);
        }
        boolean gas = bestEntry.gas() || (bestRank == 0 && preferGas);
        return new FluidIcon(FluidKind.REGISTERED_FLUID, bestField, gas);
    }

    private static boolean matchesMaterial(String materialName, FluidCatalog.FluidEntry entry) {
        String bound = entry.boundMaterialName();
        if (bound != null && bound.equals(materialName)) {
            return true;
        }
        return entry.registryName().equalsIgnoreCase(materialName);
    }

    private static boolean isAvailableFluid(String field, FluidCatalog.FluidEntry entry, Predicate<String> hasFluid) {
        return entry.isVanillaLava() || hasFluid.test(field);
    }

    private static int fluidRank(FluidCatalog.FluidEntry entry, boolean preferGas) {
        boolean molten = entry.textureMode() == FluidCatalog.FluidTextureMode.GENERIC_MOLTEN
                || entry.registryName().startsWith("molten.");
        if (molten) return 2;
        return entry.gas() == preferGas ? 0 : 1;
    }

    /**
     * Computes wrapped horizontal flow positions with per-line vertical centering.
     *
     * <p>Unlike GuideME's {@code Layouts.horizontalLayout}, which aligns all wrapped children against
     * the entire box height, this centers each wrapped line independently so lines never overlap.</p>
     */
    public static FlowLayout placeFlow(List<ItemSize> sizes, int availableWidth, int horizontalGap, int verticalGap) {
        Objects.requireNonNull(sizes, "sizes");
        if (sizes.isEmpty()) {
            return new FlowLayout(List.of(), 0, 0, 0);
        }

        int maxWidth = Math.max(1, availableWidth);
        int hGap = Math.max(0, horizontalGap);
        int vGap = Math.max(0, verticalGap);

        int count = sizes.size();
        int[] xs = new int[count];
        int[] widths = new int[count];
        int[] heights = new int[count];
        int[] ys = new int[count];
        int[] lines = new int[count];

        int lineStart = 0;
        int cursorX = 0;
        int lineY = 0;
        int lineHeight = 0;
        int lineIndex = 0;
        int maxLineWidth = 0;

        for (int i = 0; i < count; i++) {
            ItemSize size = sizes.get(i);
            int w = Math.max(0, size.width());
            int h = Math.max(0, size.height());
            widths[i] = w;
            heights[i] = h;

            if (i > lineStart && cursorX + hGap + w > maxWidth) {
                finalizeLine(lineStart, i, lineY, lineHeight, lineIndex, heights, ys, lines);
                maxLineWidth = Math.max(maxLineWidth, cursorX);
                lineY += lineHeight + vGap;
                lineStart = i;
                cursorX = 0;
                lineHeight = 0;
                lineIndex++;
            }

            int x = i == lineStart ? 0 : cursorX + hGap;
            xs[i] = x;
            cursorX = x + w;
            lineHeight = Math.max(lineHeight, h);
        }

        finalizeLine(lineStart, count, lineY, lineHeight, lineIndex, heights, ys, lines);
        maxLineWidth = Math.max(maxLineWidth, cursorX);
        int totalHeight = lineY + lineHeight;

        List<PlacedItem> placed = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            placed.add(new PlacedItem(xs[i], ys[i], widths[i], heights[i], lines[i]));
        }
        return new FlowLayout(List.copyOf(placed), maxLineWidth, totalHeight, lineIndex + 1);
    }

    private static void finalizeLine(
            int start, int end, int lineY, int lineHeight, int lineIndex, int[] heights, int[] ys, int[] lines) {
        for (int i = start; i < end; i++) {
            ys[i] = lineY + (lineHeight - heights[i]) / 2;
            lines[i] = lineIndex;
        }
    }
}
