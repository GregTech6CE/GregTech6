package gregtech.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.content.material.MaterialCatalogSupport;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.OreMaterials;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.OreGenerationSummary;
import gregtech.content.worldgen.OreSourceCatalog;
import gregtech.content.worldgen.OreSourceCatalog.Kind;
import io.netty.buffer.Unpooled;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PacketSyncOreGenerationTest {
    @BeforeAll
    static void initMaterials() {
        MaterialCatalogSupport.ensureInitialized();
    }

    @Test
    void roundTripsSpecialDepositsIncludingBlackSandAndNetherDeposits() {
        var special = new EnumMap<Kind, HeightRange>(Kind.class);
        special.put(Kind.COLTAN_FIELD, new HeightRange(5, 35));
        special.put(Kind.COLTAN_BEDROCK, new HeightRange(-64, -64));
        special.put(Kind.DUNGEON_BEDROCK, new HeightRange(-64, -64));
        special.put(Kind.BLACK_SAND, new HeightRange(51, 64));
        special.put(Kind.NETHER_QUARTZ, new HeightRange(40, 127));
        special.put(Kind.NETHER_CRYSTALS, new HeightRange(32, 126));

        var summary = new OreGenerationSummary(
                Map.of(
                        OreVeinDeclaration.OVERWORLD,
                        new OreGenerationSummary.Dimension(new HeightRange(-64, 319), true, true, true),
                        OreVeinDeclaration.NETHER,
                        new OreGenerationSummary.Dimension(new HeightRange(0, 127), false, true, false)),
                100,
                Map.of(OreVeinDeclaration.OVERWORLD, new OreGenerationSummary.BedrockTable(-64, Map.of("iron", 2000))),
                100,
                Set.of("minecraft:iron_ore"),
                special);

        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            PacketSyncOreGeneration.encode(new PacketSyncOreGeneration(summary), buffer);
            var decoded = PacketSyncOreGeneration.decode(buffer).summary();
            assertEquals(summary, decoded);

            var catalog = OreSourceCatalog.current();
            assertTrue(catalog.sources(OreMaterials.BasalticMineralSand).stream()
                    .anyMatch(source -> source.kind() == Kind.BLACK_SAND && decoded.includes(source)));
            assertTrue(catalog.sources(Materials.NetherQuartz).stream()
                    .anyMatch(source -> source.kind() == Kind.NETHER_QUARTZ && decoded.includes(source)));
            assertTrue(catalog.sources(OreMaterials.Arsenopyrite).stream()
                    .anyMatch(source -> source.kind() == Kind.NETHER_CRYSTALS && decoded.includes(source)));
        } finally {
            buffer.release();
        }
    }

    @Test
    void decodeSkipsRetiredDeepOceanDepositId() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeVarInt(100);
            buffer.writeVarInt(0);
            buffer.writeVarInt(0);
            buffer.writeVarInt(0);
            buffer.writeVarInt(0);
            buffer.writeVarInt(2);
            buffer.writeVarInt(9);
            buffer.writeVarInt(30);
            buffer.writeVarInt(62);
            buffer.writeVarInt(11);
            buffer.writeVarInt(51);
            buffer.writeVarInt(64);

            var decoded = PacketSyncOreGeneration.decode(buffer).summary();
            assertEquals(Map.of(Kind.BLACK_SAND, new HeightRange(51, 64)), decoded.specialDeposits());
        } finally {
            buffer.release();
        }
    }
}
