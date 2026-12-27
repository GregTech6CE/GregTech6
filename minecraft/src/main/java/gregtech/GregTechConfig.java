package gregtech;

import gregtech.bridge.platform.ConfigSpecBridge;
import gregtech.content.worldgen.GTBedrockOres;
import gregtech.content.worldgen.OreVeinSettings;
import gregtech.content.worldgen.SurfaceIndicatorSettings;
import gregtech.content.worldgen.WorldgenDatapackConfig;
import gregtech.content.worldgen.dungeon.DungeonLayoutRules;
import gregtech.engine.energy.MachineEnvironmentalRules;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Loader configuration for the selected original GT6 policies. */
public final class GregTechConfig {
    public static final String COMMON_FILE = "GT6CE/common.toml";
    public static final String CLIENT_FILE = "GT6CE/client.toml";

    /** Keep existing settings when upgrading from the old root-level config files. */
    public static void prepareDirectory(java.nio.file.Path configRoot) {
        try {
            java.nio.file.Files.createDirectories(configRoot.resolve("GT6CE"));
            migrateFile(configRoot, "gt6ce-common.toml", COMMON_FILE);
            migrateFile(configRoot, "gt6ce-client.toml", CLIENT_FILE);
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException("Cannot prepare GT6CE configuration directory", failure);
        }
    }

    private static void migrateFile(java.nio.file.Path root, String oldName, String newName)
            throws java.io.IOException {
        var source = root.resolve(oldName);
        var target = root.resolve(newName);
        if (java.nio.file.Files.isRegularFile(source) && !java.nio.file.Files.exists(target)) {
            java.nio.file.Files.copy(source, target);
        }
    }

    private static final ConfigSpecBridge.Builder COMMON = ConfigSpecBridge.createBuilder();
    private static final ConfigSpecBridge.Builder CLIENT = ConfigSpecBridge.createBuilder();

    private static BooleanSupplier option(
            ConfigSpecBridge.Builder builder, String key, boolean defaultValue, String description) {
        if (builder == CLIENT) builder.translation("gt6ce.configuration." + key);
        return builder.defineBoolean(key, defaultValue, description);
    }

    /** How fluid moves between the pipes of one component. */
    public enum FluidDistribution {
        /** Original per-tick local diffusion; unchanged behaviour. */
        LOCAL,
        /** Level each component's per-channel fill over a spanning tree. */
        BALANCED,
        /** Treat each component's per-channel tanks as one virtual pool for endpoint fill/drain. */
        SHARED,
        /** Route stored fluid to consumers on demand, respecting each pipe channel's bandwidth. */
        NETWORK
    }

    public enum Worldgen {
        NEXUS("nexus", false, "Generate the Nexus."),
        GEOLOGY(
                "geology",
                true,
                "Generate large ore veins, pure local rock pockets and small ores. Bedrock ores are separate."),
        BEDROCK_ORES(
                "bedrock_ores",
                true,
                "Generate bedrock ores and indicators, including veins placed by dungeons and coltan fields."),
        DEPOSITS("deposits", true, "Generate deposits and pits, including clay, peat and magnetite sand."),
        FLUID_SPRINGS("fluid_springs", true, "Generate natural fluid springs."),
        VEGETATION(
                "vegetation",
                true,
                "Generate natural trees, bushes, surface plants and twigs. Does not affect planted saplings."),
        HIVES("hives", true, "Generate natural bee hives."),
        DUNGEONS("dungeons", true, "Generate GT large dungeons and new dungeon locate targets.");

        private final String key;
        private final boolean defaultValue;
        private final String description;

        Worldgen(String key, boolean defaultValue, String description) {
            this.key = key;
            this.defaultValue = defaultValue;
            this.description = description;
        }

        public boolean enabled() {
            return WORLDGEN.get(this).getAsBoolean();
        }
    }

    private static final Map<Worldgen, BooleanSupplier> WORLDGEN = worldgenSettings();
    // Retain the existing keys so upgrading does not reset a user's overload policy.
    private static final BooleanSupplier OVERLOAD_EXPLOSIONS = option(
            COMMON,
            "machines.explode_by_overload",
            false,
            "Explode and destroy machines on energy overload. Does not control boiler overpressure or other failures.");
    private static final BooleanSupplier OVERLOAD_BREAKING = option(
            COMMON,
            "machines.break_by_overload",
            false,
            "Destroy overloaded machines without an area explosion. Overload explosions always imply destruction.");
    private static final BooleanSupplier EASY_U235_EXTRACTION = option(
            COMMON.gameRestart(),
            "general.EasyU235Extraction",
            false,
            "Original GT6: enable only the two refined Uranium-238 centrifuge recipes. Disabled by default. Requires a full game/server process restart; /reload or reopening a world in the same process does not apply changes.");
    private static final BooleanSupplier CHEMICAL_FORMULAS =
            option(CLIENT, "tooltips.chemical_formulas", true, "Show chemical formulas in item and fluid tooltips.");
    private static final BooleanSupplier MATERIAL_DETAILS = option(
            CLIENT,
            "tooltips.material_details",
            true,
            "Show material amounts and properties with F3+H. Disabling also hides the corresponding hint.");
    private static final BooleanSupplier FLUID_MILLIBUCKETS = option(
            CLIENT,
            "display.fluid_in_mB",
            true,
            "True: display fluids in mB/B/kB/MB/GB/TB/PB/EB. False: use L/KL/ML/GL/TL/PL/EL. Display only; stored amounts do not change.");
    private static final BooleanSupplier STORAGE_LEADING_ZEROES = option(
            CLIENT,
            "display.mass_storage_leading_zeroes",
            false,
            "Pad mass storage counts to six digits with leading zeroes. Disabled: show only the actual count, as in original GT6.");
    private static final BooleanSupplier EMI_FOCUS_LOOKUP = option(
            CLIENT,
            "compat.emi_focus_lookup",
            true,
            "Enable dynamic focus-based EMI recipe lookups (R/U) for GregTech recipes. Disable to fall back to static summary displays when troubleshooting modpack compatibility.");
    private static final BooleanSupplier FLUID_IDLE_SCHEDULING = option(
            COMMON,
            "performance.fluid_idle_scheduling",
            true,
            "Skip the server tick for fluid pipes that are completely idle: no stored fluid, no backflow mask, no covers and no residual heat. Distribution math and timing are unchanged; disable to tick every loaded pipe for comparison and diagnosis.");
    private static final Supplier<FluidDistribution> FLUID_DISTRIBUTION = COMMON.defineEnum(
            "fluid.distribution",
            FluidDistribution.NETWORK,
            "How fluid moves between the pipes of one component.",
            "NETWORK (default): route fluid on demand across multiple pipes in one tick to connected machines and cauldrons. Consumers share the available flow fairly, limited by each pipe channel's rated bandwidth. Fluid stays stored in individual pipes.",
            "LOCAL: original GT6 per-tick six-neighbour diffusion. Each pipe moves fluid one hop toward its local target level and pressure share.",
            "BALANCED: every 10 ticks, level the component per fluid over a spanning tree. Filters, shutters and either blocked pump direction cut the component; pressure valve, drain and air vent hosts are excluded. Machine and cauldron pushes stay per tick, and pressureShare is not used.",
            "SHARED: endpoint fill/drain acts on the whole component while each pipe tank remains the only storage. Local diffusion stays for machine pushes. Pressure valve hosts are excluded.",
            "Changing this mode affects runtime distribution only; stored fluids are not migrated.");

    /** Set only by runtime tests that need a mode different from the loaded config file. */
    private static FluidDistribution fluidDistributionOverride;

    private static Boolean tanksRequireFluidToolsOverride;
    private static volatile Boolean toolMergingOverride;
    private static volatile MachineEnvironmentalRules.RuleState environmentalRulesOverride;
    private static volatile Boolean overloadBreakingOverride;
    private static volatile Boolean overloadExplosionsOverride;
    private static volatile Boolean emiFocusLookupOverride;

    public enum Rule {
        STREETS("worldgen.center.streets", false),
        CENTER_BIOMES("worldgen.center.biomes", false),
        BEACON("worldgen.center.beacon", false),
        TESTING("worldgen.center.testing", false),
        STICKS("worldgen.surface.sticks.Enabled", true),
        LOG_DRY("worldgen.surface.log_dry.Enabled", true),
        LOG_ROTTEN("worldgen.surface.log_rotten.Enabled", true),
        LOG_MOSSY("worldgen.surface.log_mossy.Enabled", true),
        LOG_FROZEN("worldgen.surface.log_frozen.Enabled", true),
        BUSHES("worldgen.surface.bushes.Enabled", true),
        TREES("worldgen.surface.trees.Enabled", true),
        GLOWTUS("worldgen.surface.glowtus.Enabled", true),
        WORKSHOP("worldgen.dungeon.Room.Workshop", true),
        MINING_BEDROCK("worldgen.dungeon.Room.Mining_Bedrock", true),
        LIBRARY("worldgen.dungeon.Room.Library_Normal", true),
        FARM_MOBS("worldgen.dungeon.Room.Farming_Mobs", true),
        FARM_CROP("worldgen.dungeon.Room.Farming_Crop", true),
        FARM_FISH("worldgen.dungeon.Room.Farming_Fish", true),
        PORTAL_NETHER("worldgen.dungeon.PortalNether", true),
        PORTAL_END("worldgen.dungeon.PortalEnd", false),
        ZPMS("worldgen.dungeon.ZPMs", true),
        FIRE_EXPLOSIONS("machines.explode_by_fire", false),
        FIRE_BREAKING("machines.break_by_fire", false),
        RAIN_EXPLOSIONS("machines.explode_by_rain", false),
        RAIN_BREAKING("machines.break_by_rain", false),
        WATER_EXPLOSIONS("machines.explode_by_water", false),
        WATER_BREAKING("machines.break_by_water", false),
        THUNDER_EXPLOSIONS("machines.explode_by_thunder", false),
        THUNDER_BREAKING("machines.break_by_thunder", false),
        CONSTANT_ENERGY("general.UninterruptedEnergyRequirement", true),
        OBSTRUCTION_CHECKS("general.ObstructionChecks", true),
        EU_AS_RF("general.Emit_EU_as_RF_from_Blocks", false),
        TANKS_REQUIRE_FLUID_TOOLS("general.TanksRequireFluidTools", true),
        AFK_HUNGER("general.AFK_Hunger", true),
        TOOL_BREAK_FATIGUE("general.ToolBreakFatique", true),
        SMALLER_VANILLA_TOOL_DURABILITY("general.SmallerVanillaToolDurability", true),
        RANDOMIZE_VANILLA_FLINT_AND_STEEL("general.RandomizeVanillaFlintAndSteel", true),
        ALWAYS_DRINK("general.drinks_always_drinkable", false),
        DISABLE_VANILLA_ORES("general.DisableVanillaOres", true),
        DISABLE_VANILLA_DECORATIVE_STONE("worldgen.DisableVanillaDecorativeStone", false),
        VEINS_ENABLED("worldgen.veins.Enabled", true),
        VEIN_HOST_MATCHING("worldgen.veins.HostMatchingEnabled", true),
        ROCK_POCKETS_ENABLED("worldgen.rock_pockets.Enabled", true),
        INDICATORS_ENABLED("worldgen.indicators.Enabled", true),
        TOOL_MERGING("recipes.allow_tool_merging", false),
        GENERATE_NETHER_GOLD_ORE("worldgen.GenerateNetherGoldOre", true),
        GENERATE_ANCIENT_DEBRIS("worldgen.GenerateAncientDebris", false),
        INCREASE_DUNGEON_LOOT("general.IncreaseDungeonLoot", true),
        REPLACE_VANILLA_RECIPES("recipes.recipereplacements.minecraft", true),
        VANILLA_STORAGE_BLOCK_RECIPES("recipes.enable_vanilla_storage_block_crafting", false),
        DISABLE_CHARCOAL("recipes.disabledrecipes.wood2charcoalsmelting", true),
        DISABLE_COAL_TORCHES("recipes.disabledrecipes.torchesFromCoal", false),
        DISABLE_ENCHANTMENT_TABLE("recipes.disabledrecipes.enchantmenttable", false),
        DISABLE_ENDER_CHEST("recipes.disabledrecipes.enderchest", false),
        INTERNAL_NAMES("visibility.InternalNames", false, true),
        HIDDEN_ITEMS("visibility.HiddenGTItems", false, true),
        HIDDEN_MATERIALS("visibility.HiddenGTMaterials", false, true),
        HIDDEN_PREFIXES("visibility.HiddenGTPrefixes", false, true),
        ORE_BLOCKS("visibility.OreBlocks", false, true),
        BUMBLEBEES("visibility.Bumblebees", false, true),
        FLUID_DISPLAY("visibility.HiddenGTFluidDisplay", false, true),
        TOOL_SOUNDS("general.sound_tools", true, true),
        GT_ALPHA("general.useGTAlphaBlending", true, true),
        MC_ALPHA("general.useMCAlphaBlending", true, true),
        COVER_SNEAK("covers.require_sneaking", true);

        private final String key;
        private final boolean initial, client;

        Rule(String key, boolean initial) {
            this(key, initial, false);
        }

        Rule(String key, boolean initial, boolean client) {
            this.key = key;
            this.initial = initial;
            this.client = client;
        }

        public boolean enabled() {
            if (this == TANKS_REQUIRE_FLUID_TOOLS && tanksRequireFluidToolsOverride != null)
                return tanksRequireFluidToolsOverride;
            if (this == TOOL_MERGING && toolMergingOverride != null) return toolMergingOverride;
            if (isEnvironmentalRule(this))
                return MachineEnvironmentalRules.effectiveRule(
                        RULES.get(this).getAsBoolean(), environmentalRuleOverride(this));
            return RULES.get(this).getAsBoolean();
        }
    }

    public enum Number {
        CENTER_HEIGHT("worldgen.center.Height", 66, -64, 300),
        STICK_AMOUNT("worldgen.surface.sticks.Amount", 2, 0, 64),
        STICK_PROBABILITY("worldgen.surface.sticks.Probability", 2, 1, 1000000),
        BUSH_AMOUNT("worldgen.surface.bushes.Amount", 1, 0, 64),
        BUSH_PROBABILITY("worldgen.surface.bushes.Probability", 4, 1, 1000000),
        LOG_AMOUNT("worldgen.surface.logs.Amount", 1, 0, 16),
        LOG_PROBABILITY("worldgen.surface.logs.Probability", 8, 1, 1000000),
        TREE_AMOUNT("worldgen.surface.trees.Amount", 1, 0, 64),
        TREE_PROBABILITY("worldgen.surface.trees.ProbabilityMultiplier", 1, 1, 1000),
        GLOWTUS_AMOUNT("worldgen.surface.glowtus.Amount", 16, 0, 64),
        GLOWTUS_PROBABILITY("worldgen.surface.glowtus.Probability", 2, 1, 1000000),
        SPRING_PROBABILITY("worldgen.fluid_springs_probability", 100, 1, 1000000),
        BEDROCK_DENSITY("worldgen.bedrock.DensityPercent", GTBedrockOres.DEFAULT_DENSITY_PERCENT, 0, 400),
        OCEAN_HEIGHT("worldgen.water.ocean.Height", 63, -64, 319),
        RIVER_HEIGHT("worldgen.water.river.Height", 63, -64, 319),
        DUNGEON_PROBABILITY("worldgen.dungeon.Probability", DungeonLayoutRules.PROBABILITY, 1, 1000000),
        DUNGEON_MIN_SIZE("worldgen.dungeon.MinSize", DungeonLayoutRules.MIN_SIZE, 3, 16),
        DUNGEON_MAX_SIZE("worldgen.dungeon.MaxSize", DungeonLayoutRules.MAX_SIZE, 3, 16),
        DUNGEON_MIN_Y("worldgen.dungeon.MinY", DungeonLayoutRules.MIN_Y, -59, 280),
        DUNGEON_MAX_Y("worldgen.dungeon.MaxY", DungeonLayoutRules.MAX_Y, -59, 280),
        DUNGEON_ROOM_CHANCE("worldgen.dungeon.RoomChance", DungeonLayoutRules.ROOM_CHANCE, 1, 1000);

        private final String key;
        private final int initial, min, max;

        Number(String key, int initial, int min, int max) {
            this.key = key;
            this.initial = initial;
            this.min = min;
            this.max = max;
        }

        public int value() {
            return NUMBERS.get(this).getAsInt();
        }
    }

    private static final Map<Rule, BooleanSupplier> RULES = ruleSettings();
    private static final Map<Number, IntSupplier> NUMBERS = numberSettings();

    private static Map<Rule, BooleanSupplier> ruleSettings() {
        var settings = new EnumMap<Rule, BooleanSupplier>(Rule.class);
        for (Rule rule : Rule.values()) {
            var builder = rule.client ? CLIENT : COMMON;
            if (rule.client || rule.key.startsWith("worldgen.") || rule.key.startsWith("recipes."))
                builder.worldRestart();
            String description = switch (rule) {
                case SMALLER_VANILLA_TOOL_DURABILITY ->
                    "Original GT6: wood/stone/gold/iron/diamond swords, pickaxes, shovels, axes and hoes use 8/16/32/128/512 durability. Netherite and custom stack durability are unchanged. Does not rewrite existing damage.";
                case RANDOMIZE_VANILLA_FLINT_AND_STEEL ->
                    "Use original GT6's 30 percent success chance for vanilla flint and steel on blocks. Failed attempts cost one durability. Creative players are exempt. Disable to restore vanilla ignition behavior.";
                case DISABLE_VANILLA_ORES ->
                    "Disable vanilla ore generation. Nether gold ore and ancient debris have independent settings.";
                case DISABLE_VANILLA_DECORATIVE_STONE ->
                    "Disable vanilla granite, diorite and andesite ore features in newly generated chunks.";
                case VEINS_ENABLED ->
                    "Generate whole-rock ore layers and large ore veins. Per-dimension layer and vein definitions live in datapack data/gt6ce/gt6ce_worldgen/{ore_layers,ore_veins}.json (or data/<ns>/gt6ce_worldgen/overrides/*.json).";
                case VEIN_HOST_MATCHING ->
                    "Surround host-specific Overworld ore veins with elongated wall-rock host strata. Disable to embed all veins directly in surrounding stone.";
                case ROCK_POCKETS_ENABLED ->
                    "Generate pure (ore-free) GT rock strata across the Overworld. Strata specs and shallow/deep density live in datapack data/gt6ce/gt6ce_worldgen/rock_strata.json (or data/<ns>/gt6ce_worldgen/overrides/*.json).";
                case INDICATORS_ENABLED ->
                    "Master switch for all ground indicators and scattered rocks. Per-pipeline settings live in datapack data/gt6ce/gt6ce_worldgen/indicators.json (or data/<ns>/gt6ce_worldgen/overrides/*.json).";
                case TOOL_MERGING ->
                    "Allow two identical GT tools with matching head and handle materials to be crafted together to repair durability, with the vanilla 5 percent bonus.";
                case GENERATE_NETHER_GOLD_ORE ->
                    "Generate vanilla Nether gold ore, independently of DisableVanillaOres.";
                case GENERATE_ANCIENT_DEBRIS -> "Generate vanilla ancient debris, independently of DisableVanillaOres.";
                case VANILLA_STORAGE_BLOCK_RECIPES ->
                    "Enable vanilla crafting recipes for compressing materials into storage blocks.";
                case COVER_SNEAK ->
                    "Require sneaking to place or preview covers. Disable to attach and preview covers with a plain right-click, as in original GT6.";
                case TANKS_REQUIRE_FLUID_TOOLS ->
                    "Require taps, funnels or other fluid-transfer tools to fill or empty GT tanks by hand. Disable to allow direct right-click transfer with buckets and other fluid containers. Does not affect pipes or automation.";
                case FIRE_EXPLOSIONS ->
                    "Original GT6 environmental fire hazard, disabled by default; enable to restore fire explosions for working machines weak to fire (EU, CU). explode_by_fire = true always destroys the machine even when break_by_fire is false: exploding energy types use a 4.0F area explosion, others only remove the block with the sound.";
                case FIRE_BREAKING ->
                    "Original GT6 environmental fire hazard, disabled by default; enable to restore fire breaking for working machines weak to fire (EU, CU). With explode_by_fire = false, break_by_fire = true only removes the machine block and plays the explosion sound (0.1F) without damaging terrain; explode_by_fire = true always destroys the machine.";
                case RAIN_EXPLOSIONS ->
                    "Original GT6 environmental rain hazard, disabled by default; enable to restore rain explosions for working machines weak to water (EU, HU, CU). explode_by_rain = true always destroys the machine even when break_by_rain is false: exploding energy types use a 4.0F area explosion, others only remove the block with the sound.";
                case RAIN_BREAKING ->
                    "Original GT6 environmental rain hazard, disabled by default; enable to restore rain breaking for working machines weak to water (EU, HU, CU). With explode_by_rain = false, break_by_rain = true only removes the machine block and plays the explosion sound (0.1F) without damaging terrain; explode_by_rain = true always destroys the machine.";
                case WATER_EXPLOSIONS ->
                    "Original GT6 environmental water hazard, disabled by default; enable to restore adjacent-fluid explosions for working machines weak to water (EU, HU, CU). explode_by_water = true always destroys the machine even when break_by_water is false: exploding energy types use a 4.0F area explosion, others only remove the block with the sound.";
                case WATER_BREAKING ->
                    "Original GT6 environmental water hazard, disabled by default; enable to restore adjacent-fluid breaking for working machines weak to water (EU, HU, CU). With explode_by_water = false, break_by_water = true only removes the machine block and plays the explosion sound (0.1F) without damaging terrain; explode_by_water = true always destroys the machine.";
                case THUNDER_EXPLOSIONS ->
                    "Original GT6 environmental thunder hazard, disabled by default; enable to restore thunder explosions for working machines weak to thunder (EU). explode_by_thunder = true always destroys the machine even when break_by_thunder is false: exploding energy types use a 4.0F area explosion, others only remove the block with the sound.";
                case THUNDER_BREAKING ->
                    "Original GT6 environmental thunder hazard, disabled by default; enable to restore thunder breaking for working machines weak to thunder (EU). With explode_by_thunder = false, break_by_thunder = true only removes the machine block and plays the explosion sound (0.1F) without damaging terrain; explode_by_thunder = true always destroys the machine.";
                default -> rule.key.substring(rule.key.lastIndexOf('.') + 1);
            };
            settings.put(rule, option(builder, rule.key, rule.initial, description));
        }
        return settings;
    }

    private static Map<Number, IntSupplier> numberSettings() {
        var settings = new EnumMap<Number, IntSupplier>(Number.class);
        for (Number number : Number.values()) {
            String note = number == Number.BEDROCK_DENSITY
                    ? "Percent of the usual per-mineral bedrock ore chance. Set to 0 to disable random deposits."
                    : number.name().contains("PROBABILITY")
                            ? "One attempt in N. Spring/log/tree values scale the original relative probabilities."
                            : number == Number.DUNGEON_MIN_Y || number == Number.DUNGEON_MAX_Y
                                    ? "GT6 Y coordinate; remapped to modern world depth."
                                    : "Restart required; affects newly generated chunks.";
            settings.put(
                    number,
                    COMMON.worldRestart()
                            .defineIntInRange(
                                    number.key,
                                    number.initial,
                                    number.min,
                                    number.max,
                                    number.key.substring(number.key.lastIndexOf('.') + 1),
                                    note));
        }
        return settings;
    }

    private static final Supplier<List<? extends String>> DISABLED_LOOT =
            strings("worldgen.loot.disabled", "Disabled loot: category|item spec, or category|*.");
    private static final Supplier<List<? extends String>> DISABLED_VEIN_DIMENSIONS = strings(
            "worldgen.veins.DisabledDimensions",
            "Dimension IDs where large ore veins are disabled, for example minecraft:overworld. Use * to disable all dimensions.");
    private static final Supplier<List<? extends String>> DISABLED_BEDROCK_DIMENSIONS = strings(
            "worldgen.bedrock.DisabledDimensions",
            "Dimension IDs where natural bedrock ores are disabled, for example minecraft:the_nether. Use * to disable all dimensions.");
    private static final Supplier<List<? extends String>> DISABLED_BEDROCK_ORES = strings(
            "worldgen.bedrock.DisabledOres",
            "Disabled natural bedrock ore names or material names. Use * to disable all natural deposits.");
    private static final Supplier<List<? extends String>> DISABLED_BEDROCK_DEPTHS =
            strings("worldgen.bedrock.DisabledDepths", "Disabled natural bedrock ore groups: shallow, deep, neutral.");
    private static final Supplier<List<? extends String>> BEDROCK_CHANCE_OVERRIDES = strings(
            "worldgen.bedrock.ChanceOverrides",
            "Override the final chance divisor before applying DensityPercent. Use material=divisor or deposit_name=divisor, for example gold=32000 or gold_b=16000.");
    private static final Supplier<List<? extends String>> DISABLED_RECIPES =
            strings("recipes.disabled", "Disabled recipes: namespace:path.");
    private static final Supplier<List<? extends String>> DISABLED_TOOLS =
            strings("recipes.toolrecipes.disabled_materials", "Disabled tool recipe materials.");
    private static final Supplier<List<? extends String>> DISABLED_HEADS =
            strings("recipes.toolheadrecipe.disabled_materials", "Disabled tool head recipe materials.");

    private static Supplier<List<? extends String>> strings(String key, String comment) {
        return COMMON.worldRestart().defineStringList(key, comment, "Restart required.");
    }

    public static boolean fallenLogEnabled(String id) {
        if (id.contains("dry")) return Rule.LOG_DRY.enabled();
        if (id.contains("rotten")) return Rule.LOG_ROTTEN.enabled();
        if (id.contains("mossy")) return Rule.LOG_MOSSY.enabled();
        if (id.contains("frozen")) return Rule.LOG_FROZEN.enabled();
        return true;
    }

    public static boolean lootEnabled(String category, String spec) {
        var disabled = DISABLED_LOOT.get();
        return !disabled.contains(category + "|*") && !disabled.contains(category + "|" + spec);
    }

    public static List<? extends String> disabledVeinDimensions() {
        return DISABLED_VEIN_DIMENSIONS.get();
    }

    public static List<? extends String> disabledBedrockDimensions() {
        return DISABLED_BEDROCK_DIMENSIONS.get();
    }

    public static List<? extends String> disabledBedrockOres() {
        return DISABLED_BEDROCK_ORES.get();
    }

    public static boolean veinsEnabledIn(String dimension) {
        return veinsEnabledIn(
                Worldgen.GEOLOGY.enabled(), Rule.VEINS_ENABLED.enabled(), DISABLED_VEIN_DIMENSIONS.get(), dimension);
    }

    public static boolean veinsEnabledIn(
            boolean geologyEnabled, boolean veinsEnabled, List<? extends String> disabledDimensions, String dimension) {
        return geologyEnabled && veinsEnabled && !containsDimension(disabledDimensions, dimension);
    }

    public static boolean bedrockOresEnabledIn(String dimension) {
        return Worldgen.BEDROCK_ORES.enabled() && !containsDimension(DISABLED_BEDROCK_DIMENSIONS.get(), dimension);
    }

    public static boolean containsDimension(List<? extends String> disabledDimensions, String dimension) {
        if (dimension == null || disabledDimensions.isEmpty()) return false;
        String target = dimension.strip().toLowerCase(java.util.Locale.ROOT);
        for (String entry : disabledDimensions) {
            if (entry == null) continue;
            String normalized = entry.strip().toLowerCase(java.util.Locale.ROOT);
            if (normalized.equals("*") || normalized.equals(target)) return true;
        }
        return false;
    }

    public static List<? extends String> disabledBedrockDepths() {
        return DISABLED_BEDROCK_DEPTHS.get();
    }

    public static List<? extends String> bedrockChanceOverrides() {
        return BEDROCK_CHANCE_OVERRIDES.get();
    }

    public static SurfaceIndicatorSettings surfaceIndicators() {
        return WorldgenDatapackConfig.current().indicatorSettings(Rule.INDICATORS_ENABLED.enabled());
    }

    public static OreVeinSettings oreVeins() {
        return WorldgenDatapackConfig.current().oreVeinSettings(Rule.VEIN_HOST_MATCHING.enabled());
    }

    public static Set<String> disabledRecipes() {
        var disabled = DISABLED_RECIPES.get();
        return disabled.isEmpty() ? Set.of() : Set.copyOf(disabled);
    }

    public static boolean recipeEnabled(String id) {
        var disabled = DISABLED_RECIPES.get();
        return disabled.isEmpty() || !disabled.contains(id);
    }

    public static boolean toolRecipeEnabled(String material, boolean head) {
        return (head ? DISABLED_HEADS : DISABLED_TOOLS)
                .get().stream().noneMatch(name -> name.trim().equalsIgnoreCase(material));
    }

    public static final ConfigSpecBridge.BuiltSpec SPEC = COMMON.build();
    public static final ConfigSpecBridge.BuiltSpec CLIENT_SPEC = CLIENT.build();

    private static Map<Worldgen, BooleanSupplier> worldgenSettings() {
        var settings = new EnumMap<Worldgen, BooleanSupplier>(Worldgen.class);
        COMMON.comment(
                        "World generation: restart after changes. Affects new chunks only; existing blocks and structures remain.")
                .push("worldgen");
        for (Worldgen feature : Worldgen.values()) {
            COMMON.worldRestart();
            settings.put(feature, option(COMMON, feature.key, feature.defaultValue, feature.description));
        }
        COMMON.pop();
        return settings;
    }

    public static boolean fluidIdleScheduling() {
        return FLUID_IDLE_SCHEDULING.getAsBoolean();
    }

    public static FluidDistribution fluidDistribution() {
        FluidDistribution override = fluidDistributionOverride;
        return override != null ? override : FLUID_DISTRIBUTION.get();
    }

    /** Runtime tests only: pin the mode without rewriting the config file; {@code null} clears it. */
    public static void overrideFluidDistributionForTesting(FluidDistribution mode) {
        fluidDistributionOverride = mode;
    }

    /** Runtime tests only: override {@link Rule#TANKS_REQUIRE_FLUID_TOOLS} without rewriting config files. */
    public static void overrideTanksRequireFluidToolsForTesting(Boolean enabled) {
        tanksRequireFluidToolsOverride = enabled;
    }

    /** Runtime tests only: override {@link Rule#TOOL_MERGING} without rewriting config files; {@code null} clears it. */
    public static void overrideToolMergingForTesting(Boolean enabled) {
        toolMergingOverride = enabled;
    }

    /** Runtime tests only: override all eight machine environmental rules without rewriting config files; {@code null} clears it. */
    public static void overrideEnvironmentRulesForTesting(Boolean enabled) {
        environmentalRulesOverride = enabled == null
                ? null
                : new MachineEnvironmentalRules.RuleState(
                        enabled, enabled, enabled, enabled, enabled, enabled, enabled, enabled);
    }

    /** Runtime tests only: override individual machine environmental rules without rewriting config files; {@code null} clears it. */
    public static void overrideEnvironmentRuleStateForTesting(MachineEnvironmentalRules.RuleState rules) {
        environmentalRulesOverride = rules;
    }

    private static Boolean environmentalRuleOverride(Rule rule) {
        MachineEnvironmentalRules.RuleState override = environmentalRulesOverride;
        if (override == null) return null;
        return switch (rule) {
            case FIRE_EXPLOSIONS -> override.fireExplosion();
            case FIRE_BREAKING -> override.fireBreaking();
            case RAIN_EXPLOSIONS -> override.rainExplosion();
            case RAIN_BREAKING -> override.rainBreaking();
            case WATER_EXPLOSIONS -> override.waterExplosion();
            case WATER_BREAKING -> override.waterBreaking();
            case THUNDER_EXPLOSIONS -> override.thunderExplosion();
            case THUNDER_BREAKING -> override.thunderBreaking();
            default -> null;
        };
    }

    /** Effective values of the eight machine environmental hazard rules. */
    public static MachineEnvironmentalRules.RuleState environmentalRules() {
        return new MachineEnvironmentalRules.RuleState(
                Rule.FIRE_EXPLOSIONS.enabled(),
                Rule.FIRE_BREAKING.enabled(),
                Rule.RAIN_EXPLOSIONS.enabled(),
                Rule.RAIN_BREAKING.enabled(),
                Rule.WATER_EXPLOSIONS.enabled(),
                Rule.WATER_BREAKING.enabled(),
                Rule.THUNDER_EXPLOSIONS.enabled(),
                Rule.THUNDER_BREAKING.enabled());
    }

    /** Entry guard for periodic environmental checks; avoids touching the world while all eight rules are disabled. */
    public static boolean anyEnvironmentalRuleEnabled() {
        return Rule.FIRE_EXPLOSIONS.enabled()
                || Rule.FIRE_BREAKING.enabled()
                || Rule.RAIN_EXPLOSIONS.enabled()
                || Rule.RAIN_BREAKING.enabled()
                || Rule.WATER_EXPLOSIONS.enabled()
                || Rule.WATER_BREAKING.enabled()
                || Rule.THUNDER_EXPLOSIONS.enabled()
                || Rule.THUNDER_BREAKING.enabled();
    }

    private static boolean isEnvironmentalRule(Rule rule) {
        return switch (rule) {
            case FIRE_EXPLOSIONS,
                    FIRE_BREAKING,
                    RAIN_EXPLOSIONS,
                    RAIN_BREAKING,
                    WATER_EXPLOSIONS,
                    WATER_BREAKING,
                    THUNDER_EXPLOSIONS,
                    THUNDER_BREAKING -> true;
            default -> false;
        };
    }

    /** Runtime tests only: override overload breaking/explosion rules without rewriting config files; {@code null} clears each flag. */
    public static void overrideOverloadRulesForTesting(Boolean breaking, Boolean exploding) {
        overloadBreakingOverride = breaking;
        overloadExplosionsOverride = exploding;
    }

    public static boolean explodeByOverload() {
        Boolean override = overloadExplosionsOverride;
        return override != null ? override : OVERLOAD_EXPLOSIONS.getAsBoolean();
    }

    public static boolean breakByOverload() {
        Boolean override = overloadBreakingOverride;
        return explodeByOverload() || (override != null ? override : OVERLOAD_BREAKING.getAsBoolean());
    }

    /** Loader-exposed common-config value, read by the one-time machine-recipe bootstrap.
     * This accessor is not a live recipe toggle; existing startup rows survive datapack reloads.
     */
    public static boolean easyU235Extraction() {
        return EASY_U235_EXTRACTION.getAsBoolean();
    }

    public static boolean chemicalFormulas() {
        return CHEMICAL_FORMULAS.getAsBoolean();
    }

    public static boolean materialDetails() {
        return MATERIAL_DETAILS.getAsBoolean();
    }

    public static boolean fluidInMillibuckets() {
        return FLUID_MILLIBUCKETS.getAsBoolean();
    }

    public static boolean massStorageLeadingZeroes() {
        return STORAGE_LEADING_ZEROES.getAsBoolean();
    }

    /** Runtime tests only: override {@code compat.emi_focus_lookup} without rewriting config files; {@code null} clears it. */
    public static void overrideEmiFocusLookupForTesting(Boolean enabled) {
        emiFocusLookupOverride = enabled;
    }

    /** Client escape hatch for the optional EMI dynamic focus lookup hook. */
    public static boolean emiFocusLookup() {
        Boolean override = emiFocusLookupOverride;
        return override != null ? override : EMI_FOCUS_LOOKUP.getAsBoolean();
    }

    private GregTechConfig() {}
}
