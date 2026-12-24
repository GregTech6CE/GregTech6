package gregtech.content.item;

import gregtech.content.food.DrinkNutritionRows;
import gregtech.engine.effect.MobEffectCompat;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/**
 * GT6 bottle rows whose fluids are no longer registered. The bottle item stays, and this table keeps its
 * original drink values so removing the fluid does not turn the item into an inert shell.
 *
 * <p>The table is keyed by {@link BottleItem#fluidKey()} (GT6's {@code FL} expression), not by the drink
 * row's registry field.
 */
final class BottleDrinkFallback {
    private static final Map<String, DrinkNutritionRows.Row> ROWS = Map.ofEntries(
            Map.entry(
                    "Med_Laxative",
                    new DrinkNutritionRows.Row(
                            "medicine.laxative",
                            0,
                            0.0f,
                            0,
                            true,
                            false,
                            "drink",
                            false,
                            false,
                            false,
                            List.of(new DrinkNutritionRows.Effect("Potion.hunger.id", 300, 10, 100)))),
            Map.entry(
                    "Med_Heal",
                    new DrinkNutritionRows.Row(
                            "medicine.heal",
                            0,
                            0.0f,
                            0,
                            true,
                            false,
                            "drink",
                            false,
                            false,
                            false,
                            List.of(new DrinkNutritionRows.Effect("Potion.regeneration.id", 120, 4, 100)))));

    private BottleDrinkFallback() {}

    static DrinkNutritionRows.Row row(String fluidKey) {
        return fluidKey == null ? null : ROWS.get(fluidKey);
    }

    static void drink(Player player, DrinkNutritionRows.Row row) {
        player.getFoodData().eat(row.foodLevel(), row.saturation());
        for (var effect : row.effects()) {
            var id = effectId(effect.sourceId());
            if (id == null || player.getRandom().nextInt(100) >= effect.chance()) continue;
            MobEffectCompat.applyOrTrigger(
                    player, id, effect.duration(), effect.amplifier(), false, !row.invisibleParticles());
        }
        player.level()
                .playSound(
                        null,
                        player.blockPosition(),
                        SoundEvents.GENERIC_DRINK,
                        SoundSource.PLAYERS,
                        0.5F,
                        0.4F / (player.level().random.nextFloat() * 0.4F + 0.8F));
    }

    private static ResourceLocation effectId(String source) {
        return switch (source) {
            case "Potion.hunger.id" -> MobEffectCompat.vanillaId("hunger");
            case "Potion.regeneration.id" -> MobEffectCompat.vanillaId("regeneration");
            default -> null;
        };
    }
}
