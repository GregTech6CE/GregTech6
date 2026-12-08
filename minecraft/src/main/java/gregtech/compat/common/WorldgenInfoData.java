package gregtech.compat.common;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.BlackSandDefinitions;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.RockOreBlock;
import gregtech.content.block.stone.StoneType;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.OreMaterials;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.worldgen.BedrockDepositLayout;
import gregtech.content.worldgen.BoundaryGemOres;
import gregtech.content.worldgen.GTBlackSandFeature;
import gregtech.content.worldgen.GTOreBlockResolver;
import gregtech.content.worldgen.GTOreVeins;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTStoneLayersGen;
import gregtech.content.worldgen.NetherDepositRules;
import gregtech.content.worldgen.OreGenerationSummary;
import gregtech.content.worldgen.OreSourceCatalog;
import gregtech.content.worldgen.OreSourceCatalog.Kind;
import gregtech.content.worldgen.OreVeinLayout;
import gregtech.content.worldgen.SpecialOreDeposits;
import gregtech.content.worldgen.StoneLayerField;
import gregtech.content.worldgen.WorldgenHeights;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialPresentation;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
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
            return List.of(vein.top(), vein.bottom(), vein.between(), vein.spread()).stream()
                    .map(GTMaterial::resolve)
                    .distinct()
                    .toList();
        }

        @Override
        public List<ItemStack> hosts() {
            return veinHostStones(vein.hostRocks());
        }

        @Override
        public List<OrePreview> previews() {
            return materials().stream()
                    .map(material -> new OrePreview(oreStack(material), List.of(), material))
                    .filter(preview -> !preview.stack().isEmpty())
                    .toList();
        }

        @Override
        public List<ItemStack> aliases() {
            var aliases = new ArrayList<ItemStack>();
            for (GTMaterial material : materials()) addOreAliases(aliases, new OreIdentity(material, ""));
            return aliases;
        }

        @Override
        public List<Component> captions() {
            double percent = 100.0 * vein.weight() / Math.max(1, totalWeight);
            boolean end = OreVeinDeclaration.END.equals(dimension);
            String label = end ? "chance" : "bonus_vein_share";
            String shape = OreVeinLayout.Shape.forVein(vein.name()).name().toLowerCase(Locale.ROOT);
            var name = Component.translatableWithFallback(
                    "gt6ce.jei.vein." + vein.name(),
                    MaterialPresentation.name(vein.top()).getString());
            List<Component> lines = new ArrayList<>(List.of(
                    Component.translatable("gt6ce.jei.info.vein_name", name),
                    Component.translatable("gt6ce.jei.info.dimension", dimension)));
            if (!heights.isEmpty()) {
                lines.add(Component.translatable("gt6ce.jei.info.height", heights.min(), heights.max()));
                if (vein.weight() > 0)
                    lines.add(Component.translatable(
                            "gt6ce.jei.info." + label, String.format(Locale.ROOT, "%.2f", percent)));
            }
            lines.add(Component.translatable(
                    "gt6ce.jei.info.vein_shape", Component.translatable("gt6ce.jei.shape." + shape)));
            if (!vein.hostRocks().isEmpty()) {
                lines.add(Component.translatable("gt6ce.jei.info.vein_host_rocks", formatHostRocks(vein.hostRocks())));
            }
            var regional = OreSourceCatalog.current().regionalPlans(dimension).stream()
                    .filter(plan -> plan.includes(vein.name()))
                    .findFirst()
                    .orElse(null);
            if (regional != null) {
                int cells = regional.cells();
                String spacing =
                        end ? "island_regional_vein" : vein.subregional() ? "subregional_vein" : "regional_vein";
                lines.add(Component.translatable("gt6ce.jei.info." + spacing, cells * OreVeinLayout.CELL_SIZE));
                if (reserve.isPresent()) {
                    lines.add(Component.translatable(
                            "gt6ce.jei.info.vein_reserve_height",
                            reserve.get().min(),
                            reserve.get().max()));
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

    public record LayerInfo(
            OreGenerationSummary summary, Component host, List<ItemStack> hosts, List<StratumOre> ores) {}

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
                var reserve = GTOreVeins.reserveHeights(dimension, v.name(), generation.heights());
                if (!heights.isEmpty() || reserve.isPresent())
                    out.add(new MixedVein(summary, v, dimension, heights, totalWeight, reserve));
            }
        }
        appendSpecialSites(out, summary);
        return out;
    }

    public record StratumOre(GTMaterial material, int minY, int maxY, int chanceDiv, String blockId) {}

    public record OrePreview(ItemStack stack, List<Component> captions, GTMaterial material) {
        public List<Component> tooltip(OreGenerationSummary summary) {
            var lines = new ArrayList<>(captions);
            lines.addAll(oreSourceCaptions(material, summary));
            return lines;
        }
    }

    private record OreIdentity(GTMaterial material, String blockId) {}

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

    private static ItemStack layerStone(GTStoneLayersGen.LayerDef layer) {
        if (layer.stoneType() != null) {
            var type = StoneType.valueOf(layer.stoneType());
            return new ItemStack(
                    GTBlocks.getStoneState(type, StoneVariant.STONE).getBlock());
        }
        if (layer.blockId() != null) {
            Item item = Mc.item(layerBlockId(layer));
            if (item != Items.AIR) return new ItemStack(item);
        }
        return new ItemStack(Items.STONE);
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

    private static List<ItemStack> contactStones(String above, String below) {
        var stones = new LinkedHashMap<Item, ItemStack>();
        for (String material : List.of(above, below)) {
            for (var layer : StoneLayerField.layers()) {
                if (!layer.material().equals(material)) continue;
                ItemStack stone = layerStone(layer);
                stones.putIfAbsent(stone.getItem(), stone);
            }
        }
        return List.copyOf(stones.values());
    }

    private static Component materialName(String name) {
        GTMaterial material = GTMaterialRegistry.get(name).resolve();
        return material.isValid() ? MaterialPresentation.name(material) : Component.literal(name);
    }

    private static List<StratumOre> stratumOres(
            GTStoneLayersGen.LayerDef layer,
            ItemStack stone,
            boolean includeSeam,
            OreGenerationSummary summary,
            HeightRange terrain) {
        if (includeSeam && stone.getItem() instanceof BlockItem item && item.getBlock() instanceof RockOreBlock seam) {
            int minY = layer.noDeep() ? StoneLayerField.SHALLOW_LAYER_MIN_Y : -64;
            var heights = new HeightRange(minY, 319).intersect(terrain);
            if (heights.isEmpty()) return List.of();
            return List.of(new StratumOre(
                    seam.material().resolve(),
                    heights.min(),
                    heights.max(),
                    0,
                    layerBlockId(layer).toString()));
        }
        return stratumOres(layer.ores(), layer.noDeep(), summary, terrain);
    }

    private static List<StratumOre> stratumOres(
            List<GTStoneLayersGen.OreDef> definitions,
            boolean noDeep,
            OreGenerationSummary summary,
            HeightRange terrain) {
        var ores = new ArrayList<StratumOre>();
        for (var def : definitions) {
            if (!def.providesOre() || summary.disabledStratumBlocks().contains(def.blockId())) continue;
            GTMaterial material = GTMaterialRegistry.get(def.material()).resolve();
            if (!material.isValid()) continue;
            int min = WorldgenHeights.stratumOreMinY(def);
            if (noDeep) min = Math.max(min, StoneLayerField.SHALLOW_LAYER_MIN_Y);
            var heights = new HeightRange(min, WorldgenHeights.stratumOreMaxY(def)).intersect(terrain);
            if (!heights.isEmpty())
                ores.add(new StratumOre(material, heights.min(), heights.max(), def.chanceDiv(), def.blockId()));
        }
        return List.copyOf(ores);
    }

    /** Search aliases, not additional guaranteed products. Small ores use the actual crushing target. */
    public static List<ItemStack> oreAliases(GTMaterial material, boolean small) {
        var prefix = small ? MaterialPrefix.crushed : MaterialPrefix.oreRaw;
        GTMaterial target = small ? material.getTargetCrushingMaterial().resolve() : material.resolve();
        ItemStack stack = GTItems.getStack(prefix, target);
        return stack.isEmpty() ? List.of() : List.of(stack);
    }

    public static List<OrePreview> layerPreviews(LayerInfo layer) {
        return stratumPreviews(layer.ores(), layer.hosts());
    }

    private static List<OrePreview> stratumPreviews(List<StratumOre> ores, List<ItemStack> hosts) {
        var grouped = new LinkedHashMap<OreIdentity, List<Component>>();
        for (var ore : ores) {
            List<Component> captions =
                    grouped.computeIfAbsent(new OreIdentity(ore.material(), ore.blockId()), key -> new ArrayList<>());
            captions.add(Component.translatable("gt6ce.jei.info.height", ore.minY(), ore.maxY()));
            if (ore.chanceDiv() == 0) captions.add(Component.translatable("gt6ce.jei.info.seam_ore"));
            else
                captions.add(Component.translatable(
                        "gt6ce.jei.info.stratum_roll",
                        ore.chanceDiv(),
                        String.format(Locale.ROOT, "%.2f", 100d / ore.chanceDiv())));
        }
        var result = new ArrayList<OrePreview>();
        grouped.forEach((ore, captions) -> {
            ItemStack stack = ore.blockId().isEmpty()
                    ? withHost(oreStack(ore.material()), hosts)
                    : new ItemStack(Mc.block(ResourceLocation.parse(ore.blockId())));
            if (!stack.isEmpty()) result.add(new OrePreview(stack, List.copyOf(captions), ore.material()));
        });
        return result;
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

    private static ItemStack withHost(ItemStack stack, List<ItemStack> hosts) {
        if (!(stack.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof OreBlock ore)) return stack;
        // A contact can generate against either face; keep the generic ore when the host is ambiguous.
        if (hosts.size() != 1 || !(hosts.get(0).getItem() instanceof BlockItem stone)) return stack;
        OreHostStone background = GTOreBlockResolver.stoneOf(stone.getBlock().defaultBlockState());
        return background == null ? stack : OreBlock.withStone(stack, ore.stateFor(background));
    }

    /** Catalog-visible {@link OreBlock} host variants ({@code STONE} plus the four loose sediments). */
    static List<ItemStack> catalogOreAliases(GTMaterial material) {
        return catalogOreAliases(material, OreHostStone.CATALOG_HOSTS);
    }

    private static List<ItemStack> catalogOreAliases(GTMaterial material, List<OreHostStone> hosts) {
        ItemStack stack = oreStack(material);
        if (!(stack.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof OreBlock ore)) {
            return List.of();
        }
        var aliases = new ArrayList<ItemStack>(hosts.size());
        for (OreHostStone host : hosts) {
            aliases.add(OreBlock.withStone(stack.copy(), ore.stateFor(host)));
        }
        return aliases;
    }

    /** Pure alias collection seam shared by stratum, mixed-vein, special-site, and bedrock pages. */
    interface AliasSink {
        void addCatalogOre(GTMaterial material, OreHostStone host);

        default void addCatalogOres(GTMaterial material, List<OreHostStone> hosts) {
            for (OreHostStone host : hosts) addCatalogOre(material, host);
        }

        void addRaw(GTMaterial material);

        void addCrushed(GTMaterial material);

        void addSmallOre(GTMaterial material);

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
            public void addExplicitBlock(String blockId) {
                Item item = Mc.item(ResourceLocation.parse(blockId));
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

    private static void bridgeIronAliases(GTMaterial material, AliasSink sink, Supplier<GTMaterial> ironBridge) {
        if ("Hematite".equals(material.getName())) {
            GTMaterial iron = ironBridge.get().resolve();
            sink.addRaw(iron);
            sink.addCatalogOres(iron, OreHostStone.CATALOG_HOSTS);
            addVanillaAliases(iron, sink);
        }
    }

    static void collectOreAliases(GTMaterial material, String blockId, AliasSink sink) {
        collectOreAliases(material, blockId, sink, () -> Materials.Iron);
    }

    static void collectOreAliases(
            GTMaterial material, String blockId, AliasSink sink, Supplier<GTMaterial> ironBridge) {
        GTMaterial resolved = material.resolve();
        sink.addRaw(resolved);
        sink.addCatalogOres(resolved, OreHostStone.CATALOG_HOSTS);
        if (blockId.isEmpty()) {
            sink.addSmallOre(resolved);
        }
        sink.addCrushed(resolved);
        var vanilla = vanillaMaterialAliases(resolved);
        if (blockId.startsWith("minecraft:") && !vanilla.contains(blockId)) {
            sink.addExplicitBlock(blockId);
        }
        for (String id : vanilla) {
            sink.addExplicitBlock(id);
        }
        bridgeIronAliases(resolved, sink, ironBridge);
    }

    static void collectSpecialSiteAliases(Iterable<GTMaterial> materials, AliasSink sink) {
        collectGroupAliases(materials, sink, () -> Materials.Iron);
    }

    static void collectSpecialSiteAliases(
            Iterable<GTMaterial> materials, AliasSink sink, Supplier<GTMaterial> ironBridge) {
        collectGroupAliases(materials, sink, ironBridge);
    }

    static void collectSmallOreAliases(Iterable<GTMaterial> materials, AliasSink sink) {
        collectGroupAliases(materials, sink, () -> Materials.Iron);
    }

    static void collectSmallOreAliases(
            Iterable<GTMaterial> materials, AliasSink sink, Supplier<GTMaterial> ironBridge) {
        collectGroupAliases(materials, sink, ironBridge);
    }

    private static void collectGroupAliases(
            Iterable<GTMaterial> materials, AliasSink sink, Supplier<GTMaterial> ironBridge) {
        var seen = new LinkedHashSet<GTMaterial>();
        for (GTMaterial material : materials) {
            GTMaterial resolved = material.resolve();
            if (seen.add(resolved)) {
                sink.addCatalogOres(resolved, OreHostStone.CATALOG_HOSTS);
                sink.addRaw(resolved);
                sink.addCrushed(resolved);
                addVanillaAliases(resolved, sink);
                bridgeIronAliases(resolved, sink, ironBridge);
            }
        }
    }

    static void collectBedrockAliases(GTMaterial material, AliasSink sink) {
        collectBedrockAliases(material, sink, () -> Materials.Iron);
    }

    static void collectBedrockAliases(GTMaterial material, AliasSink sink, Supplier<GTMaterial> ironBridge) {
        GTMaterial resolved = material.resolve();
        sink.addRaw(resolved);
        sink.addCatalogOres(resolved, OreHostStone.CATALOG_HOSTS);
        addVanillaAliases(resolved, sink);
        bridgeIronAliases(resolved, sink, ironBridge);
    }

    private static void addOreAliases(List<ItemStack> aliases, OreIdentity ore) {
        collectOreAliases(ore.material(), ore.blockId(), itemAliasSink(aliases));
    }

    public static List<ItemStack> layerAliases(LayerInfo layer) {
        return stratumAliases(List.of(), layer.ores());
    }

    private static List<ItemStack> stratumAliases(List<ItemStack> hosts, List<StratumOre> ores) {
        var aliases = new ArrayList<>(hosts);
        for (var ore : new LinkedHashSet<>(ores.stream()
                .map(entry -> new OreIdentity(entry.material(), entry.blockId()))
                .toList())) addOreAliases(aliases, ore);
        return aliases;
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
                int min = GTOreVeins.SmallOre.attempts(ore.amount(), bound -> 0);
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
        summary.dimensions().forEach((dimension, generation) -> {
            if (!generation.strata()) return;
            var pool = BoundaryGemOres.MATERIALS;
            var gems = pool.stream()
                    .map(gem -> new OrePreview(smallOreStack(gem), List.of(siteMaterialRoll(pool, gem)), gem))
                    .filter(gem -> !gem.stack().isEmpty())
                    .toList();
            if (!gems.isEmpty()) {
                out.add(new SmallOreInfo(
                        summary,
                        gems,
                        List.of(
                                sourceName(Kind.BOUNDARY_GEM),
                                Component.translatable("gt6ce.jei.info.dimension", dimension),
                                Component.translatable("gt6ce.jei.info.boundary_gem", summary.boundaryGemDivisor()))));
            }
        });
        return out;
    }

    /** JEI registers its canvas once, before a server can send different geology settings. */
    protected static int maximumVeinHeight() {
        // The dungeon mine has up to four rows of slots followed by four lines of text.
        int height = 4 + 4 * 18 + 4 * 10;
        var catalog = OreSourceCatalog.current();
        for (String dimension : catalog.veinDimensions()) {
            for (var vein : catalog.veins(dimension)) {
                int slots = 4 + vein.hostRocks().size();
                int rows = Math.max(1, (slots + 7) / 8);
                height = Math.max(height, 4 + rows * 18 + 8 * 10);
            }
        }
        return height;
    }

    /** JEI registers its canvas once, before a server can send different geology settings. */
    protected static int maximumLayerSlots() {
        var slots = new LinkedHashMap<Item, Set<OreIdentity>>();
        for (var layer : StoneLayerField.layers()) {
            ItemStack stone = layerStone(layer);
            var ores = slots.computeIfAbsent(stone.getItem(), item -> new LinkedHashSet<>());
            if (stone.getItem() instanceof BlockItem item && item.getBlock() instanceof RockOreBlock seam) {
                ores.add(new OreIdentity(
                        seam.material().resolve(), layerBlockId(layer).toString()));
            }
            for (var ore : layer.ores()) {
                ores.add(new OreIdentity(GTMaterialRegistry.get(ore.material()).resolve(), ore.blockId()));
            }
        }
        int max = slots.values().stream().mapToInt(Set::size).max().orElse(0);
        for (var contactOres : mergedContacts().values()) {
            var ores = new LinkedHashSet<OreIdentity>();
            for (var ore : contactOres) {
                if (ore.providesOre())
                    ores.add(new OreIdentity(
                            GTMaterialRegistry.get(ore.material()).resolve(), ore.blockId()));
            }
            max = Math.max(max, ores.size());
        }
        return max;
    }

    private record Contact(String first, String second, boolean bothSides) {}

    private static LinkedHashMap<Contact, List<GTStoneLayersGen.OreDef>> mergedContacts() {
        var contacts = new LinkedHashMap<Contact, List<GTStoneLayersGen.OreDef>>();
        for (GTStoneLayersGen.ContactDef contact : GTStoneLayersGen.CONTACTS) {
            String first = contact.materialA();
            String second = contact.materialB();
            if (contact.bothSides() && first.compareTo(second) > 0) {
                first = contact.materialB();
                second = contact.materialA();
            }
            contacts.computeIfAbsent(new Contact(first, second, contact.bothSides()), key -> new ArrayList<>())
                    .addAll(contact.ores());
        }
        return contacts;
    }

    public static List<LayerInfo> buildLayers(OreGenerationSummary summary) {
        HeightRange terrain = overworldStrata(summary);
        if (terrain == null) return List.of();
        var layers = new LinkedHashMap<Item, LinkedHashSet<StratumOre>>();
        for (GTStoneLayersGen.LayerDef def : StoneLayerField.layers()) {
            ItemStack stone = layerStone(def);
            layers.computeIfAbsent(stone.getItem(), key -> new LinkedHashSet<>())
                    .addAll(stratumOres(def, stone, true, summary, terrain));
        }
        List<LayerInfo> out = new ArrayList<>();
        layers.forEach((item, ores) -> {
            var stone = new ItemStack(item);
            out.add(new LayerInfo(summary, stone.getHoverName(), List.of(stone), List.copyOf(ores)));
        });
        mergedContacts().forEach((contact, defs) -> {
            var ores = new LinkedHashSet<>(stratumOres(defs, false, summary, terrain));
            if (ores.isEmpty()) return;
            String contactKey = contact.bothSides() ? "gt6ce.jei.info.contact_both" : "gt6ce.jei.info.contact_ordered";
            Component host =
                    Component.translatable(contactKey, materialName(contact.first()), materialName(contact.second()));
            out.add(new LayerInfo(summary, host, contactStones(contact.first(), contact.second()), List.copyOf(ores)));
        });
        return List.copyOf(out);
    }

    private static HeightRange overworldStrata(OreGenerationSummary summary) {
        var overworld = summary.dimensions().get(OreVeinDeclaration.OVERWORLD);
        return overworld != null && overworld.strata() ? overworld.heights() : null;
    }

    private static ResourceLocation layerBlockId(GTStoneLayersGen.LayerDef def) {
        String id = def.blockId();
        return id.contains(":") ? ResourceLocation.parse(id) : Mc.gregtechId(id);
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
