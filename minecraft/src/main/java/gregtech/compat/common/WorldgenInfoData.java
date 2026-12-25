package gregtech.compat.common;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.BlackSandDefinitions;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.SpecialOreDefinitions;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.OreMaterials;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.worldgen.BedrockDepositLayout;
import gregtech.content.worldgen.GTBlackSandFeature;
import gregtech.content.worldgen.GTOreBlockResolver;
import gregtech.content.worldgen.GTOreVeins;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.NetherDepositRules;
import gregtech.content.worldgen.OreGenerationSummary;
import gregtech.content.worldgen.OreSourceCatalog;
import gregtech.content.worldgen.OreSourceCatalog.Kind;
import gregtech.content.worldgen.OreVeinLayout;
import gregtech.content.worldgen.OreVeinSettings;
import gregtech.content.worldgen.SpecialOreDeposits;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialPresentation;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Worldgen catalog shared by the recipe viewers, independent of local geology and bedrock switches. */
public class WorldgenInfoData {
    protected WorldgenInfoData() {}

    public sealed interface VeinInfo permits MixedVein, SpecialSite {
        OreGenerationSummary summary();

        List<ItemStack> hosts();

        List<OrePreview> previews();

        List<Component> captions();

        List<ItemStack> aliases();
    }

    private record MixedVein(
            OreGenerationSummary summary,
            GTOreVeins.OreVein vein,
            String dimension,
            HeightRange heights,
            int totalWeight,
            Optional<HeightRange> reserve)
            implements VeinInfo {
        private List<GTMaterial> materials() {
            return vein.allMaterials();
        }

        @Override
        public List<ItemStack> hosts() {
            return veinHostStones(vein.hostRocks());
        }

        @Override
        public List<OrePreview> previews() {
            boolean overworld = OreVeinDeclaration.OVERWORLD.equals(dimension);
            return materials().stream()
                    .map(material -> {
                        String rockOreId = overworld
                                ? SpecialOreDefinitions.overworldRockOreBlockId(
                                        material.resolve().getName())
                                : null;
                        ItemStack stack = rockOreId != null ? gregtechItemStack(rockOreId) : ItemStack.EMPTY;
                        if (stack.isEmpty()) stack = oreStack(material);
                        return new OrePreview(stack, List.of(), material);
                    })
                    .filter(preview -> !preview.stack().isEmpty())
                    .toList();
        }

        @Override
        public List<ItemStack> aliases() {
            boolean overworld = OreVeinDeclaration.OVERWORLD.equals(dimension);
            var hosts = veinAliasHosts(dimension, vein);
            boolean includeSmall = !vein.isLayer();
            var aliases = new ArrayList<ItemStack>();
            for (GTMaterial material : materials()) {
                String rockOreId = overworld
                        ? SpecialOreDefinitions.overworldRockOreBlockId(
                                material.resolve().getName())
                        : null;
                collectOreAliases(
                        material,
                        rockOreId == null ? "" : "gt6ce:" + rockOreId,
                        hosts,
                        includeSmall,
                        itemAliasSink(aliases),
                        () -> Materials.Iron);
            }
            return aliases;
        }

        @Override
        public List<Component> captions() {
            boolean stratified = OreVeinLayout.usesStratifiedLayout(dimension);
            boolean end = OreVeinDeclaration.END.equals(dimension);
            String shape =
                    OreVeinLayout.Shape.forVein(dimension, vein.name()).name().toLowerCase(Locale.ROOT);
            var name = Component.translatableWithFallback(
                    "gt6ce.jei.vein." + vein.name(),
                    MaterialPresentation.name(vein.top()).getString());
            List<Component> lines = new ArrayList<>(List.of(
                    Component.translatable("gt6ce.jei.info.vein_name", name),
                    Component.translatable("gt6ce.jei.info.dimension", dimension)));
            if (!heights.isEmpty()) {
                lines.add(Component.translatable("gt6ce.jei.info.height", heights.min(), heights.max()));
                if (stratified) {
                    var settings = new OreVeinSettings(true, 3, summary.veinSpacingScalePercent());
                    int spacing = vein.effectiveSpacing(dimension, settings, OreVeinLayout.Scale.MEDIUM);
                    if (spacing <= 0) spacing = vein.effectiveSpacing(dimension, settings, OreVeinLayout.Scale.LARGE);
                    if (spacing <= 0) spacing = vein.effectiveSpacing(dimension, settings, OreVeinLayout.Scale.SMALL);
                    if (spacing > 0) {
                        lines.add(Component.translatable("gt6ce.jei.info.vein_spacing", spacing));
                    }
                } else if (vein.weight() > 0) {
                    double percent = 100.0 * vein.weight() / Math.max(1, totalWeight);
                    String label = end ? "chance" : "bonus_vein_share";
                    lines.add(Component.translatable(
                            "gt6ce.jei.info." + label, String.format(Locale.ROOT, "%.2f", percent)));
                }
            }
            lines.add(Component.translatable(
                    "gt6ce.jei.info.vein_shape", Component.translatable("gt6ce.jei.shape." + shape)));
            if (!vein.hostRocks().isEmpty()) {
                lines.add(Component.translatable("gt6ce.jei.info.vein_host_rocks", formatHostRocks(vein.hostRocks())));
            }
            if (stratified) {
                if (reserve.isPresent()) {
                    lines.add(Component.translatable(
                            "gt6ce.jei.info.vein_reserve_height",
                            reserve.get().min(),
                            reserve.get().max()));
                }
            } else {
                var regional = OreSourceCatalog.current().regionalPlans(dimension).stream()
                        .filter(plan -> plan.includes(vein.name()))
                        .findFirst()
                        .orElse(null);
                if (regional != null) {
                    int cells = regional.cells();
                    String spacing = end ? "island_regional_vein" : "regional_vein";
                    lines.add(Component.translatable("gt6ce.jei.info." + spacing, cells * OreVeinLayout.CELL_SIZE));
                    if (reserve.isPresent()) {
                        lines.add(Component.translatable(
                                "gt6ce.jei.info.vein_reserve_height",
                                reserve.get().min(),
                                reserve.get().max()));
                    }
                }
            }
            return lines;
        }
    }

    public record SmallOreInfo(OreGenerationSummary summary, List<OrePreview> ores, List<Component> captions) {
        public List<ItemStack> aliases() {
            var aliases = new ArrayList<ItemStack>();
            collectSmallOreAliases(ores.stream().map(OrePreview::material).toList(), itemAliasSink(aliases));
            return aliases;
        }
    }

    public static ItemStack oreStack(GTMaterial material) {
        return oreStack(material, false);
    }

    public static ItemStack smallOreStack(GTMaterial material) {
        return oreStack(material, true);
    }

    private static ItemStack oreStack(GTMaterial material, boolean small) {
        var placement = GTOreBlockResolver.resolve(OreHostStone.STONE, material.resolve(), small);
        return placement == null
                ? ItemStack.EMPTY
                : new ItemStack(placement.state().getBlock());
    }

    public static List<VeinInfo> buildVeins(OreGenerationSummary summary) {
        List<VeinInfo> out = new ArrayList<>();
        for (String dimension : OreSourceCatalog.current().veinDimensions()) {
            var generation = summary.dimensions().get(dimension);
            if (generation == null || !generation.veins()) continue;
            var veins = OreSourceCatalog.current().veins(dimension);
            int totalWeight = GTOreVeins.selectionWeight(dimension, veins);
            for (GTOreVeins.OreVein v : veins) {
                var heights = v.heights(dimension).intersect(generation.heights());
                var reserve = GTOreVeins.reserveHeights(dimension, v, generation.heights());
                if (!heights.isEmpty() || reserve.isPresent())
                    out.add(new MixedVein(summary, v, dimension, heights, totalWeight, reserve));
            }
        }
        appendSpecialSites(out, summary);
        return out;
    }

    public record OrePreview(ItemStack stack, List<Component> captions, GTMaterial material) {
        public List<Component> tooltip(OreGenerationSummary summary) {
            var lines = new ArrayList<>(captions);
            lines.addAll(oreSourceCaptions(material, summary));
            return lines;
        }
    }

    private record SpecialSite(
            OreGenerationSummary summary, List<ItemStack> hosts, List<OrePreview> previews, List<Component> captions)
            implements VeinInfo {
        @Override
        public List<ItemStack> aliases() {
            var aliases = new ArrayList<ItemStack>();
            for (ItemStack host : hosts) {
                if (host.is(Items.BEDROCK)) aliases.add(host);
            }
            collectSpecialSiteAliases(
                    previews.stream().map(OrePreview::material).toList(), itemAliasSink(aliases));
            return aliases;
        }
    }

    private static void appendSpecialSites(List<VeinInfo> rows, OreGenerationSummary summary) {
        var active = summary.specialDeposits();
        var coltan = active.get(Kind.COLTAN_FIELD);
        var centre = active.get(Kind.COLTAN_BEDROCK);
        if (coltan != null || centre != null) rows.add(coltanSite(summary, coltan, centre));
        var floor = active.get(Kind.DUNGEON_BEDROCK);
        if (floor != null) {
            var rolls = SpecialOreDeposits.DUNGEON_ROLLS;
            var ores = new ArrayList<OrePreview>();
            for (GTMaterial material : new LinkedHashSet<>(rolls)) {
                var detail = List.of(siteMaterialRoll(rolls, material));
                ores.add(new OrePreview(bedrockOreStack(material), detail, material));
                var raw = GTBlocks.getObject(BlockMaterialPrefix.blockRaw, material);
                if (raw != null && raw.isPresent())
                    ores.add(new OrePreview(new ItemStack(raw.get()), detail, material));
            }
            int rawY = floor.min() + SpecialOreDeposits.DUNGEON_RAW_ORE_OFFSET;
            rows.add(specialSite(
                    summary,
                    Kind.DUNGEON_BEDROCK,
                    OreVeinDeclaration.OVERWORLD,
                    List.of(new ItemStack(Items.BEDROCK)),
                    ores,
                    List.of(
                            Component.translatable("gt6ce.jei.info.bedrock_height", floor.min()),
                            Component.translatable("gt6ce.jei.info.dungeon_raw_ore_height", rawY, rawY + 2))));
        }
        var blackSand = active.get(Kind.BLACK_SAND);
        if (blackSand != null) {
            var ores = new ArrayList<OrePreview>();
            for (String id : BlackSandDefinitions.IDS) {
                GTMaterial material = GTMaterialRegistry.get(
                                BlackSandDefinitions.SPECS.get(id).material())
                        .resolve();
                ores.add(new OrePreview(gregtechItemStack(id), List.of(), material));
            }
            rows.add(specialSite(
                    summary,
                    Kind.BLACK_SAND,
                    OreVeinDeclaration.OVERWORLD,
                    List.of(new ItemStack(Items.SAND), new ItemStack(Items.GRAVEL)),
                    ores,
                    List.of(
                            Component.translatable("gt6ce.jei.info.height", blackSand.min(), blackSand.max()),
                            Component.translatable("gt6ce.jei.info.black_sand_river", GTBlackSandFeature.DIVIDER))));
        }
        var netherQuartz = active.get(Kind.NETHER_QUARTZ);
        if (netherQuartz != null) {
            rows.add(specialSite(
                    summary,
                    Kind.NETHER_QUARTZ,
                    OreVeinDeclaration.NETHER,
                    List.of(new ItemStack(Items.NETHERRACK)),
                    List.of(new OrePreview(
                            gregtechItemStack("block_ore_netherquartz"), List.of(), Materials.NetherQuartz)),
                    List.of(
                            Component.translatable("gt6ce.jei.info.height", netherQuartz.min(), netherQuartz.max()),
                            Component.translatable("gt6ce.jei.info.nether_quartz_seams"))));
        }
        var netherCrystals = active.get(Kind.NETHER_CRYSTALS);
        if (netherCrystals != null) {
            var ores = new ArrayList<OrePreview>();
            for (String id : NetherDepositRules.CRYSTALS) {
                GTMaterial material = OreSourceCatalog.netherCrystalMaterial(id).resolve();
                ores.add(new OrePreview(gregtechItemStack(id), List.of(), material));
            }
            rows.add(specialSite(
                    summary,
                    Kind.NETHER_CRYSTALS,
                    OreVeinDeclaration.NETHER,
                    List.of(new ItemStack(Items.NETHERRACK)),
                    ores,
                    List.of(
                            Component.translatable("gt6ce.jei.info.height", netherCrystals.min(), netherCrystals.max()),
                            Component.translatable("gt6ce.jei.info.nether_crystal_ceiling"))));
        }
    }

    private static ItemStack gregtechItemStack(String id) {
        Item item = Mc.item(Mc.gregtechId(id));
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static VeinInfo coltanSite(OreGenerationSummary summary, HeightRange field, HeightRange centre) {
        var ores = new ArrayList<OrePreview>();
        List<Component> captions = new ArrayList<>();
        if (field != null) {
            var rolls = SpecialOreDeposits.COLTAN_ROLLS;
            for (GTMaterial material : new LinkedHashSet<>(rolls)) {
                var detail = List.of(siteMaterialRoll(rolls, material));
                ores.add(new OrePreview(smallOreStack(material), detail, material));
                ores.add(new OrePreview(oreStack(material), detail, material));
            }
            captions.add(Component.translatable("gt6ce.jei.info.height", field.min(), field.max()));
            captions.add(
                    Component.translatable("gt6ce.jei.info.coltan_small_radius", SpecialOreDeposits.COLTAN_RADIUS));
            captions.add(Component.translatable(
                    "gt6ce.jei.info.coltan_full_radius", SpecialOreDeposits.COLTAN_FULL_ORE_RADIUS));
        }
        if (centre != null) {
            var material = OreMaterials.Coltan;
            ores.add(new OrePreview(bedrockOreStack(material), List.of(), material));
            captions.add(Component.translatable("gt6ce.jei.info.coltan_centre", centre.min()));
        }
        return specialSite(
                summary,
                field == null ? Kind.COLTAN_BEDROCK : Kind.COLTAN_FIELD,
                OreVeinDeclaration.OVERWORLD,
                List.of(),
                ores,
                captions);
    }

    private static Component siteMaterialRoll(List<GTMaterial> rolls, GTMaterial material) {
        return Component.translatable(
                "gt6ce.jei.info.site_material_roll", Collections.frequency(rolls, material), rolls.size());
    }

    private static VeinInfo specialSite(
            OreGenerationSummary summary,
            Kind kind,
            String dimension,
            List<ItemStack> hosts,
            List<OrePreview> ores,
            List<Component> details) {
        List<Component> captions = new ArrayList<>();
        captions.add(sourceName(kind));
        captions.add(Component.translatable("gt6ce.jei.info.dimension", dimension));
        captions.addAll(details);
        return new SpecialSite(
                summary,
                hosts,
                ores.stream().filter(ore -> !ore.stack().isEmpty()).toList(),
                List.copyOf(captions));
    }

    private static List<ItemStack> veinHostStones(List<String> hostRocks) {
        if (hostRocks.isEmpty()) return List.of();
        var stones = new LinkedHashMap<Item, ItemStack>();
        for (String rock : hostRocks) {
            var resolved = GTOreBlockResolver.resolveIntrusionStone(rock);
            if (resolved == null) continue;
            var stack = new ItemStack(resolved.state().getBlock());
            if (!stack.isEmpty()) stones.putIfAbsent(stack.getItem(), stack);
        }
        return List.copyOf(stones.values());
    }

    private static Component formatHostRocks(List<String> hostRocks) {
        var joined = Component.empty();
        for (int i = 0; i < hostRocks.size(); i++) {
            if (i > 0) joined.append(" / ");
            joined.append(materialName(hostRocks.get(i)));
        }
        return joined;
    }

    private static Component materialName(String name) {
        GTMaterial material = GTMaterialRegistry.get(name).resolve();
        return material.isValid() ? MaterialPresentation.name(material) : Component.literal(name);
    }

    /** Search aliases, not additional guaranteed products. Small ores use the actual crushing target. */
    public static List<ItemStack> oreAliases(GTMaterial material, boolean small) {
        var prefix = small ? MaterialPrefix.crushed : MaterialPrefix.oreRaw;
        GTMaterial target = small ? material.getTargetCrushingMaterial().resolve() : material.resolve();
        ItemStack stack = GTItems.getStack(prefix, target);
        return stack.isEmpty() ? List.of() : List.of(stack);
    }

    public static List<Component> oreSourceCaptions(GTMaterial material, OreGenerationSummary summary) {
        var sources = OreSourceCatalog.current().sources(material);
        if (sources.isEmpty()) return List.of();
        var available = new LinkedHashMap<String, EnumSet<OreSourceCatalog.Kind>>();
        for (var source : sources) {
            if (summary.includes(source)) {
                available
                        .computeIfAbsent(source.dimension(), key -> EnumSet.noneOf(OreSourceCatalog.Kind.class))
                        .add(source.kind());
            }
        }
        if (available.isEmpty()) return List.of();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gt6ce.jei.info.ore_sources").withStyle(ChatFormatting.GRAY));
        available.forEach((dimension, kinds) -> {
            var line =
                    Component.translatableWithFallback("gt6ce.jei.dimension." + dimension.replace(':', '.'), dimension);
            for (var kind : kinds) {
                line.append(" · ").append(sourceName(kind));
            }
            lines.add(line);
        });
        return lines;
    }

    private static Component sourceName(Kind kind) {
        return Component.translatable("gt6ce.jei.source." + kind.name().toLowerCase(Locale.ROOT));
    }

    /** Catalog-visible {@link OreBlock} host variants ({@code STONE} plus the four loose sediments). */
    static List<ItemStack> catalogOreAliases(GTMaterial material) {
        return catalogOreAliases(material, OreHostStone.CATALOG_HOSTS);
    }

    private static List<ItemStack> catalogOreAliases(GTMaterial material, List<OreHostStone> hosts) {
        return oreHostAliases(oreStack(material), hosts);
    }

    private static List<ItemStack> smallOreAliases(GTMaterial material, List<OreHostStone> hosts) {
        return oreHostAliases(smallOreStack(material), hosts);
    }

    private static List<ItemStack> oreHostAliases(ItemStack stack, List<OreHostStone> hosts) {
        if (!(stack.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof OreBlock ore)) {
            return List.of();
        }
        var aliases = new ArrayList<ItemStack>(hosts.size());
        for (OreHostStone host : hosts) {
            aliases.add(OreBlock.withStone(stack.copy(), ore.stateFor(host)));
        }
        return aliases;
    }

    /** Pure alias collection seam shared by mixed-vein, special-site, small-ore, and bedrock pages. */
    interface AliasSink {
        void addCatalogOre(GTMaterial material, OreHostStone host);

        default void addCatalogOres(GTMaterial material, List<OreHostStone> hosts) {
            for (OreHostStone host : hosts) addCatalogOre(material, host);
        }

        void addRaw(GTMaterial material);

        void addCrushed(GTMaterial material);

        void addSmallOre(GTMaterial material);

        default void addSmallOres(GTMaterial material, List<OreHostStone> hosts) {
            addSmallOre(material);
        }

        void addExplicitBlock(String blockId);
    }

    private static AliasSink itemAliasSink(List<ItemStack> aliases) {
        return new AliasSink() {
            @Override
            public void addCatalogOre(GTMaterial material, OreHostStone host) {
                aliases.addAll(catalogOreAliases(material, List.of(host)));
            }

            @Override
            public void addCatalogOres(GTMaterial material, List<OreHostStone> hosts) {
                aliases.addAll(catalogOreAliases(material, hosts));
            }

            @Override
            public void addRaw(GTMaterial material) {
                aliases.addAll(oreAliases(material, false));
            }

            @Override
            public void addCrushed(GTMaterial material) {
                aliases.addAll(oreAliases(material, true));
            }

            @Override
            public void addSmallOre(GTMaterial material) {
                aliases.add(smallOreStack(material));
            }

            @Override
            public void addSmallOres(GTMaterial material, List<OreHostStone> hosts) {
                aliases.addAll(smallOreAliases(material, hosts));
            }

            @Override
            public void addExplicitBlock(String blockId) {
                ResourceLocation id = blockId.contains(":") ? Mc.parseId(blockId) : Mc.gregtechId(blockId);
                Item item = Mc.item(id);
                if (item != null && item != Items.AIR) aliases.add(new ItemStack(item));
            }
        };
    }

    static List<String> vanillaMaterialAliases(GTMaterial material) {
        String name = material.resolve().getName();
        if (name == null) return List.of();
        return switch (name) {
            case "Coal" -> List.of("minecraft:coal_ore", "minecraft:deepslate_coal_ore", "minecraft:coal");
            case "Iron" -> List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron");
            case "Copper" -> List.of("minecraft:copper_ore", "minecraft:deepslate_copper_ore", "minecraft:raw_copper");
            case "Gold" ->
                List.of(
                        "minecraft:gold_ore",
                        "minecraft:deepslate_gold_ore",
                        "minecraft:nether_gold_ore",
                        "minecraft:raw_gold");
            case "Redstone" ->
                List.of("minecraft:redstone_ore", "minecraft:deepslate_redstone_ore", "minecraft:redstone");
            case "Lapis" -> List.of("minecraft:lapis_ore", "minecraft:deepslate_lapis_ore", "minecraft:lapis_lazuli");
            case "Diamond" -> List.of("minecraft:diamond_ore", "minecraft:deepslate_diamond_ore", "minecraft:diamond");
            case "Emerald" -> List.of("minecraft:emerald_ore", "minecraft:deepslate_emerald_ore", "minecraft:emerald");
            case "NetherQuartz" -> List.of("minecraft:nether_quartz_ore", "minecraft:quartz");
            case "AncientDebris" -> List.of("minecraft:ancient_debris");
            case "Glowstone" -> List.of("minecraft:glowstone");
            default -> List.of();
        };
    }

    private static void addVanillaAliases(GTMaterial material, AliasSink sink) {
        for (String id : vanillaMaterialAliases(material)) {
            sink.addExplicitBlock(id);
        }
    }

    private static void bridgeIronAliases(
            GTMaterial material, List<OreHostStone> hosts, AliasSink sink, Supplier<GTMaterial> ironBridge) {
        if ("Hematite".equals(material.getName())) {
            GTMaterial iron = ironBridge.get().resolve();
            sink.addRaw(iron);
            sink.addCatalogOres(iron, hosts);
            addVanillaAliases(iron, sink);
        }
    }

    /** Host rocks in which a vein or whole-rock layer can actually generate ore (excluding sediments for rock-bound deposits). */
    static List<OreHostStone> veinAliasHosts(String dimension, GTOreVeins.OreVein vein) {
        if (vein.isLayer()) {
            return baseDimensionHosts(dimension);
        }
        if (!vein.hostRocks().isEmpty()) {
            var hosts = new LinkedHashSet<OreHostStone>();
            for (String hostRock : vein.hostRocks()) {
                var resolved = OreHostStone.byMaterialName(hostRock);
                if (resolved != null) hosts.add(resolved);
            }
            hosts.addAll(baseDimensionHosts(dimension));
            return List.copyOf(hosts);
        }
        if (OreVeinDeclaration.NETHER.equals(dimension)) return List.of(OreHostStone.NETHERRACK);
        if (OreVeinDeclaration.END.equals(dimension)) return List.of(OreHostStone.END_STONE);
        if (OreVeinDeclaration.OVERWORLD.equals(dimension)) {
            return OreHostStone.NON_BEDROCK_HOSTS.stream()
                    .filter(host -> host != OreHostStone.NETHERRACK && host != OreHostStone.END_STONE)
                    .toList();
        }
        return OreHostStone.NON_BEDROCK_HOSTS;
    }

    private static List<OreHostStone> baseDimensionHosts(String dimension) {
        if (OreVeinDeclaration.NETHER.equals(dimension)) return List.of(OreHostStone.NETHERRACK);
        if (OreVeinDeclaration.END.equals(dimension)) return List.of(OreHostStone.END_STONE);
        return List.of(OreHostStone.STONE, OreHostStone.DEEPSLATE);
    }

    static void collectOreAliases(GTMaterial material, String blockId, AliasSink sink) {
        collectOreAliases(material, blockId, OreHostStone.NON_BEDROCK_HOSTS, true, sink, () -> Materials.Iron);
    }

    static void collectOreAliases(
            GTMaterial material, String blockId, AliasSink sink, Supplier<GTMaterial> ironBridge) {
        collectOreAliases(material, blockId, OreHostStone.NON_BEDROCK_HOSTS, true, sink, ironBridge);
    }

    static void collectOreAliases(
            GTMaterial material,
            String blockId,
            List<OreHostStone> hosts,
            boolean includeSmall,
            AliasSink sink,
            Supplier<GTMaterial> ironBridge) {
        GTMaterial resolved = material.resolve();
        sink.addRaw(resolved);
        sink.addCatalogOres(resolved, hosts);
        if (includeSmall && (blockId.isEmpty() || !blockId.startsWith("minecraft:"))) {
            sink.addSmallOres(resolved, hosts);
        }
        sink.addCrushed(resolved);
        var vanilla = vanillaMaterialAliases(resolved);
        if (!blockId.isEmpty() && !vanilla.contains(blockId)) {
            sink.addExplicitBlock(blockId);
        }
        for (String id : vanilla) {
            sink.addExplicitBlock(id);
        }
        bridgeIronAliases(resolved, hosts, sink, ironBridge);
    }

    static void collectSpecialSiteAliases(Iterable<GTMaterial> materials, AliasSink sink) {
        collectGroupAliases(materials, sink, false, () -> Materials.Iron);
    }

    static void collectSpecialSiteAliases(
            Iterable<GTMaterial> materials, AliasSink sink, Supplier<GTMaterial> ironBridge) {
        collectGroupAliases(materials, sink, false, ironBridge);
    }

    static void collectSmallOreAliases(Iterable<GTMaterial> materials, AliasSink sink) {
        collectGroupAliases(materials, sink, true, () -> Materials.Iron);
    }

    static void collectSmallOreAliases(
            Iterable<GTMaterial> materials, AliasSink sink, Supplier<GTMaterial> ironBridge) {
        collectGroupAliases(materials, sink, true, ironBridge);
    }

    private static void collectGroupAliases(
            Iterable<GTMaterial> materials,
            AliasSink sink,
            boolean includeSmallHosts,
            Supplier<GTMaterial> ironBridge) {
        var seen = new LinkedHashSet<GTMaterial>();
        for (GTMaterial material : materials) {
            GTMaterial resolved = material.resolve();
            if (seen.add(resolved)) {
                sink.addCatalogOres(resolved, OreHostStone.NON_BEDROCK_HOSTS);
                if (includeSmallHosts) {
                    sink.addSmallOres(resolved, OreHostStone.NON_BEDROCK_HOSTS);
                }
                sink.addRaw(resolved);
                sink.addCrushed(resolved);
                addVanillaAliases(resolved, sink);
                bridgeIronAliases(resolved, OreHostStone.NON_BEDROCK_HOSTS, sink, ironBridge);
            }
        }
    }

    static void collectBedrockAliases(GTMaterial material, AliasSink sink) {
        collectBedrockAliases(material, sink, () -> Materials.Iron);
    }

    static void collectBedrockAliases(GTMaterial material, AliasSink sink, Supplier<GTMaterial> ironBridge) {
        GTMaterial resolved = material.resolve();
        sink.addRaw(resolved);
        sink.addCatalogOres(resolved, OreHostStone.NON_BEDROCK_HOSTS);
        addVanillaAliases(resolved, sink);
        bridgeIronAliases(resolved, OreHostStone.NON_BEDROCK_HOSTS, sink, ironBridge);
    }

    public static List<SmallOreInfo> buildSmallOres(OreGenerationSummary summary) {
        List<SmallOreInfo> out = new ArrayList<>();
        var catalog = OreSourceCatalog.current();
        for (String dimension : catalog.smallOreDimensions()) {
            var generation = summary.dimensions().get(dimension);
            if (generation == null || !generation.smallOres()) continue;
            var terrain = generation.heights();
            for (var ore : catalog.smallOres(dimension)) {
                var heights = ore.heights(dimension, terrain.min(), terrain.max());
                if (heights.isEmpty()) continue;
                var stack = smallOreStack(ore.material());
                if (stack.isEmpty()) continue;
                int min = ore.chunkChanceDivisor() > 1 ? 0 : GTOreVeins.SmallOre.attempts(ore.amount(), bound -> 0);
                int max = GTOreVeins.SmallOre.attempts(ore.amount(), bound -> bound - 1);
                String attempts = min == max ? Integer.toString(min) : min + "–" + max;
                String curve = ore.distribution() == GTOreVeins.Distribution.TRIANGLE ? "triangular" : "uniform";
                out.add(new SmallOreInfo(
                        summary,
                        List.of(new OrePreview(stack, List.of(), ore.material())),
                        List.of(
                                Component.translatable("gt6ce.jei.info.dimension", dimension),
                                Component.translatable("gt6ce.jei.info.height", heights.min(), heights.max()),
                                Component.translatable("gt6ce.jei.info." + curve),
                                Component.translatable("gt6ce.jei.info.small_ore_attempts", attempts))));
            }
        }
        return out;
    }

    /** JEI registers its canvas once, before a server can send different geology settings. */
    protected static int maximumVeinHeight() {
        // The dungeon mine has up to four rows of slots followed by four lines of text.
        int height = 4 + 4 * 18 + 4 * 10;
        var catalog = OreSourceCatalog.current();
        for (String dimension : catalog.veinDimensions()) {
            for (var vein : catalog.veins(dimension)) {
                int slots = vein.allMaterials().size() + vein.hostRocks().size();
                int rows = Math.max(1, (slots + 7) / 8);
                height = Math.max(height, 4 + rows * 18 + 8 * 10);
            }
        }
        return height;
    }

    public record BedrockInfo(
            OreGenerationSummary summary,
            String name,
            String dimension,
            GTMaterial material,
            int floor,
            int chance,
            int density,
            ItemStack flower) {}

    public static List<BedrockInfo> buildBedrockOres(OreGenerationSummary summary) {
        var catalog = OreSourceCatalog.current();
        List<BedrockInfo> out = new ArrayList<>();
        summary.bedrock().forEach((dimension, table) -> {
            for (var ore : catalog.bedrockOres(dimension, OreSourceCatalog.Geology.DISABLED)) {
                Integer chance = table.divisors().get(ore.name());
                if (chance == null) continue;
                ResourceLocation flowerId = ore.flowerId() == null
                        ? null
                        : ResourceLocation.tryParse(
                                ore.flowerId().contains(":") ? ore.flowerId() : "gt6ce:" + ore.flowerId());
                Item flower = flowerId == null ? Items.AIR : Mc.item(flowerId);
                out.add(new BedrockInfo(
                        summary,
                        ore.name(),
                        dimension,
                        ore.material(),
                        table.floor(),
                        chance,
                        summary.bedrockDensity(),
                        flower == null || flower == Items.AIR ? ItemStack.EMPTY : new ItemStack(flower)));
            }
        });
        return out;
    }

    public static ItemStack bedrockOreStack(GTMaterial material) {
        var stack = oreStack(material);
        if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof OreBlock ore)
            return OreBlock.withStone(stack, ore.stateFor(OreHostStone.BEDROCK));
        return stack;
    }

    public static List<ItemStack> bedrockAliases(BedrockInfo info) {
        var aliases = new ArrayList<ItemStack>();
        collectBedrockAliases(info.material(), itemAliasSink(aliases));
        return aliases;
    }

    public static List<Component> bedrockCaptions(BedrockInfo ore) {
        String indicator = !ore.flower().isEmpty()
                ? "bedrock_flower"
                : OreVeinDeclaration.NETHER.equals(ore.dimension()) ? "bedrock_nether_rock" : "bedrock_rock";
        return List.of(
                Component.translatable("gt6ce.jei.info.dimension", ore.dimension()),
                Component.translatable("gt6ce.jei.info.bedrock_height", ore.floor()),
                Component.translatable(
                        "gt6ce.jei.info.bedrock_chance",
                        String.format(
                                Locale.ROOT, "%.4f", BedrockDepositLayout.chancePercent(ore.chance(), ore.density()))),
                Component.translatable("gt6ce.jei.info." + indicator));
    }
}
