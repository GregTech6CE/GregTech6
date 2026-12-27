package gregtech.content.book;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.FluidCatalog;
import gregtech.content.data.MaterialDataRules;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.machine.crucible.CrucibleReactions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Pure presentation planning for {@code <gt6ce:AlloyList />}: substitute-material route merging,
 * minimum crucible temperature visibility, deterministic material icon priority (including non-solid
 * participants such as Air and Lava), and per-line wrapping flow geometry.
 */
public final class AlloyGuidePlan {

    private static final Comparator<GTMaterial> MATERIAL_ORDER =
            Comparator.comparingInt(GTMaterial::getId).thenComparing(GTMaterial::getName);
    private static final Comparator<DisplayRoute> ROUTE_ORDER =
            Comparator.comparingInt(DisplayRoute::requiredTemperature).thenComparingLong(DisplayRoute::yield);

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

    /** One displayed ingredient slot holding one or more interchangeable materials at the same ratio. */
    public record MergedPart(List<GTMaterial> materials, long ratio) {
        public MergedPart {
            Objects.requireNonNull(materials, "materials");
            if (materials.isEmpty()) {
                throw new IllegalArgumentException("materials must not be empty");
            }
            if (ratio <= 0) {
                throw new IllegalArgumentException("ratio must be positive: " + ratio);
            }
            materials = canonicalSortedMaterials(materials);
        }

        public GTMaterial primary() {
            return materials.get(0);
        }

        public boolean hasAlternatives() {
            return materials.size() > 1;
        }
    }

    /** One displayed crucible alloying route after folding equivalent substitute-material routes. */
    public record DisplayRoute(GTMaterial output, long yield, int requiredTemperature, List<MergedPart> parts) {
        public DisplayRoute {
            Objects.requireNonNull(output, "output");
            Objects.requireNonNull(parts, "parts");
            if (yield <= 0) {
                throw new IllegalArgumentException("yield must be positive: " + yield);
            }
            output = output.resolve();
            parts = List.copyOf(parts);
        }
    }

    private AlloyGuidePlan() {}

    /**
     * Merges equivalent substitute-material routes belonging to the same alloy when they share the exact
     * same canonical output, output yield, and {@link CrucibleReactions.Reaction#requiredTemperature()},
     * and either match identically (exact duplicates) or differ in exactly one ingredient slot of equal
     * ratio (ignoring ingredient order).
     *
     * <p>Because merging requires all other ingredient slots to have identical material sets and ratios,
     * expanding the Cartesian product of the returned {@link DisplayRoute}s reproduces the exact
     * deduplicated set of input reactions without losing any route or inventing any phantom combination.</p>
     */
    public static List<DisplayRoute> mergeRoutes(List<CrucibleReactions.Reaction> reactions) {
        Objects.requireNonNull(reactions, "reactions");
        if (reactions.isEmpty()) {
            return List.of();
        }

        List<DisplayRoute> routes = new ArrayList<>(reactions.size());
        for (CrucibleReactions.Reaction reaction : reactions) {
            List<MergedPart> parts = new ArrayList<>(reaction.parts().size());
            for (CrucibleReactions.Part part : reaction.parts()) {
                parts.add(new MergedPart(List.of(part.material().resolve()), part.ratio()));
            }
            routes.add(new DisplayRoute(
                    reaction.output().resolve(), reaction.yield(), reaction.requiredTemperature(), parts));
        }

        boolean mergedAny;
        do {
            mergedAny = false;
            outer:
            for (int i = 0; i < routes.size(); i++) {
                DisplayRoute first = routes.get(i);
                for (int j = i + 1; j < routes.size(); j++) {
                    DisplayRoute combined = tryMergePair(first, routes.get(j));
                    if (combined != null) {
                        routes.set(i, combined);
                        routes.remove(j);
                        mergedAny = true;
                        break outer;
                    }
                }
            }
        } while (mergedAny);

        routes.sort(ROUTE_ORDER);
        return List.copyOf(routes);
    }

    /** Returns whether displayed routes under one alloy require different minimum crucible temperatures. */
    public static boolean hasVaryingRequiredTemperatures(List<DisplayRoute> routes) {
        Objects.requireNonNull(routes, "routes");
        if (routes.size() < 2) {
            return false;
        }
        int first = routes.get(0).requiredTemperature();
        for (int i = 1; i < routes.size(); i++) {
            if (routes.get(i).requiredTemperature() != first) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns whether a route row should show its minimum required crucible temperature explicitly:
     * whenever the route requires more heat than the alloy's own melting point shown in the card header,
     * or when sibling routes under the same alloy require different minimum temperatures.
     */
    public static boolean shouldShowRouteTemperature(GTMaterial alloy, List<DisplayRoute> routes, DisplayRoute route) {
        Objects.requireNonNull(alloy, "alloy");
        Objects.requireNonNull(routes, "routes");
        Objects.requireNonNull(route, "route");
        return route.requiredTemperature() > alloy.resolve().getMeltingPoint()
                || hasVaryingRequiredTemperatures(routes);
    }

    private static DisplayRoute tryMergePair(DisplayRoute a, DisplayRoute b) {
        if (a.output() != b.output()
                || a.yield() != b.yield()
                || a.requiredTemperature() != b.requiredTemperature()
                || a.parts().size() != b.parts().size()) {
            return null;
        }

        List<MergedPart> aParts = a.parts();
        List<MergedPart> bParts = b.parts();
        int size = aParts.size();
        boolean[] matchedB = new boolean[size];
        int unmatchedA = -1;
        int unmatchedCount = 0;

        for (int i = 0; i < size; i++) {
            MergedPart pa = aParts.get(i);
            int match = -1;
            for (int j = 0; j < size; j++) {
                if (!matchedB[j] && pa.equals(bParts.get(j))) {
                    match = j;
                    break;
                }
            }
            if (match >= 0) {
                matchedB[match] = true;
            } else {
                unmatchedCount++;
                if (unmatchedCount > 1) {
                    return null;
                }
                unmatchedA = i;
            }
        }

        if (unmatchedCount == 0) {
            return a;
        }

        int unmatchedB = -1;
        for (int j = 0; j < size; j++) {
            if (!matchedB[j]) {
                unmatchedB = j;
                break;
            }
        }

        MergedPart pa = aParts.get(unmatchedA);
        MergedPart pb = bParts.get(unmatchedB);
        if (pa.ratio() != pb.ratio()) {
            return null;
        }

        List<GTMaterial> union =
                new ArrayList<>(pa.materials().size() + pb.materials().size());
        union.addAll(pa.materials());
        union.addAll(pb.materials());

        List<MergedPart> mergedParts = new ArrayList<>(aParts);
        mergedParts.set(unmatchedA, new MergedPart(union, pa.ratio()));
        return new DisplayRoute(a.output(), a.yield(), a.requiredTemperature(), mergedParts);
    }

    private static List<GTMaterial> canonicalSortedMaterials(List<GTMaterial> raw) {
        Set<GTMaterial> unique = new LinkedHashSet<>(raw.size());
        for (GTMaterial material : raw) {
            unique.add(Objects.requireNonNull(material, "material").resolve());
        }
        List<GTMaterial> sorted = new ArrayList<>(unique);
        sorted.sort(MATERIAL_ORDER);
        return List.copyOf(sorted);
    }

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
