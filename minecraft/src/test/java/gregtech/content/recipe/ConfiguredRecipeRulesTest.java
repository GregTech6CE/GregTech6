package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import gregtech.GregTechConfig;
import java.util.HashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConfiguredRecipeRulesTest {
    @ParameterizedTest
    @ValueSource(
            strings = {
                """
                {
                  "type": "tacz:gun_smith_table_crafting",
                  "result": {
                    "type": "custom",
                    "group": "tacz:misc",
                    "item": {"id": "minecraft:painting", "count": 1}
                  }
                }
                """,
                "{\"type\":\"minecraft:smelting\",\"result\":{\"id\":null}}",
                "{\"type\":{},\"result\":\"minecraft:charcoal\"}",
                "{\"type\":[\"minecraft:smelting\"],\"result\":\"minecraft:charcoal\"}"
            })
    void applyKeepsCustomRecipeIntact(String json) {
        var id = ResourceLocation.fromNamespaceAndPath("tacz", "misc/blood_strike_1");
        var recipes = new HashMap<ResourceLocation, JsonElement>();
        recipes.put(id, JsonParser.parseString(json));

        // Skip the unrelated tool repair serializer, which needs the game registries.
        GregTechConfig.overrideToolMergingForTesting(true);
        try {
            ConfiguredRecipeRules.apply(recipes, ResourceManager.Empty.INSTANCE);
        } finally {
            GregTechConfig.overrideToolMergingForTesting(null);
        }
        assertEquals(JsonParser.parseString(json), recipes.get(id));
    }

    @ParameterizedTest
    @ValueSource(strings = {"""
                {
                  "type": "minecraft:crafting_shapeless",
                  "ingredients": [{"item": "minecraft:bone_meal"}],
                  "result": {"id": "minecraft:white_dye", "count": "1"}
                }
                """, """
                {
                  "type": "minecraft:crafting_shapeless",
                  "ingredients": [{"item": "minecraft:bone_meal"}],
                  "result": {"item": "minecraft:white_dye", "count": true}
                }
                """})
    void applyIgnoresNonNumericWhiteDyeCount(String json) {
        var id = ResourceLocation.fromNamespaceAndPath("minecraft", "white_dye");
        var recipes = new HashMap<ResourceLocation, JsonElement>();
        recipes.put(id, JsonParser.parseString(json));

        GregTechConfig.overrideToolMergingForTesting(true);
        try {
            ConfiguredRecipeRules.apply(recipes, ResourceManager.Empty.INSTANCE);
        } finally {
            GregTechConfig.overrideToolMergingForTesting(null);
        }
        assertEquals(JsonParser.parseString(json), recipes.get(id));
    }
}
