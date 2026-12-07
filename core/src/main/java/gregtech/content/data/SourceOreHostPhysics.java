package gregtech.content.data;

import java.util.Map;
import java.util.Optional;

/** GT6 ore-host hardness, explosion resistance, harvest level, and effective tool lookup. */
public final class SourceOreHostPhysics {
    private SourceOreHostPhysics() {}

    public enum Mode {
        NORMAL,
        SMALL
    }

    public record Params(float hardness, float resistance, int harvest, String tool) {
        /** Shovel-mined sediment hosts (sand/red_sand/gravel/mud) do not require a tool for drops. */
        public boolean requiresToolForDrops() {
            return !tool.equals("SHOVEL");
        }
    }

    private record Tuple(float hardness, float resistance, int minimum, String tool) {}

    private static final Map<String, Tuple> HOSTS = Map.ofEntries(
            // Loader_Rocks
            Map.entry("stone_granite_black", new Tuple(3.0F, 6.0F, 3, "PICKAXE")),
            Map.entry("stone_granite_red", new Tuple(3.0F, 6.0F, 3, "PICKAXE")),
            Map.entry("stone_basalt", new Tuple(2.0F, 3.0F, 2, "PICKAXE")),
            Map.entry("stone_marble", new Tuple(0.5F, 0.75F, 0, "PICKAXE")),
            Map.entry("stone_limestone", new Tuple(0.5F, 0.75F, 0, "PICKAXE")),
            Map.entry("stone_granite", new Tuple(1.0F, 1.5F, 1, "PICKAXE")),
            Map.entry("stone_diorite", new Tuple(0.5F, 0.75F, 0, "PICKAXE")),
            Map.entry("stone_andesite", new Tuple(0.5F, 0.75F, 0, "PICKAXE")),
            Map.entry("stone_komatiite", new Tuple(2.0F, 3.0F, 2, "PICKAXE")),
            Map.entry("stone_greenschist", new Tuple(0.5F, 0.75F, 0, "PICKAXE")),
            Map.entry("stone_blueschist", new Tuple(0.5F, 0.75F, 0, "PICKAXE")),
            Map.entry("stone_kimberlite", new Tuple(2.0F, 3.0F, 2, "PICKAXE")),
            Map.entry("stone_quartzite", new Tuple(0.5F, 0.75F, 0, "PICKAXE")),
            Map.entry("stone_prismarine_light", new Tuple(0.5F, 0.75F, 0, "PICKAXE")),
            Map.entry("stone_prismarine_dark", new Tuple(0.5F, 0.75F, 1, "PICKAXE")),
            Map.entry("stone_slate", new Tuple(0.5F, 0.75F, 1, "PICKAXE")),
            Map.entry("stone_shale", new Tuple(0.5F, 0.75F, 0, "PICKAXE")),
            // Loader_Ores direct
            Map.entry("stone", new Tuple(1F, 1F, 0, "PICKAXE")),
            Map.entry("netherrack", new Tuple(0.5F, 0.5F, 0, "PICKAXE")),
            Map.entry("end_stone", new Tuple(1F, 2F, 0, "PICKAXE")),
            Map.entry("sandstone", new Tuple(0.60F, 0.80F, 0, "PICKAXE")),
            Map.entry("sand", new Tuple(0.4F, 0.6F, 0, "SHOVEL")),
            Map.entry("red_sand", new Tuple(0.4F, 0.6F, 0, "SHOVEL")),
            Map.entry("gravel", new Tuple(0.6F, 0.8F, 0, "SHOVEL")),
            Map.entry("mud", new Tuple(0.3F, 0.5F, 0, "SHOVEL")),
            Map.entry("granite", new Tuple(1F, 1F, 0, "PICKAXE")),
            Map.entry("diorite", new Tuple(1F, 1F, 0, "PICKAXE")),
            Map.entry("andesite", new Tuple(1F, 1F, 0, "PICKAXE")));

    public static Optional<Params> lookup(String host, Mode mode, int quality) {
        if (host == null || mode == null) return Optional.empty();
        Tuple tuple = HOSTS.get(host);
        if (tuple == null) return Optional.empty();
        int boundedQuality = Math.max(0, Math.min(15, quality));
        int offset = mode == Mode.SMALL ? -1 : 0;
        int harvest = Math.max(tuple.minimum(), Math.min(999, offset + boundedQuality));
        float base = tuple.hardness();
        float hardness = base < 0 ? -1 : base == 0 ? 0 : Math.max(1, base * (1 + harvest));
        return Optional.of(new Params(hardness, tuple.resistance() * (1 + harvest), harvest, tuple.tool()));
    }
}
