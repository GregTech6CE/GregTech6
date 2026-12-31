package gregtech.client;

import gregtech.content.data.FuelRecipeMaps;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.recipe.CrucibleDisplayItems;
import gregtech.content.registry.GTFluids;
import gregtech.engine.energy.SteamTurbineConversion;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeCaptionVisibility;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.recipe.RecipePowerStats;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** One source-derived machine caption renderer shared by JEI and EMI. */
public final class RecipeDisplayCaptions {
    private static final String ENERGY_UNIT = "GU";

    private RecipeDisplayCaptions() {}

    public static int lineCount(RecipeMap map, Recipe recipe) {
        return visibility(map, recipe).count();
    }

    private record Lines(
            boolean cost,
            boolean usage,
            boolean tier,
            boolean power,
            boolean time,
            boolean startup,
            boolean special,
            boolean steamTurbine) {
        int count() {
            return (cost ? 1 : 0)
                    + (usage ? 1 : 0)
                    + (tier ? 1 : 0)
                    + (power ? 1 : 0)
                    + (time ? 1 : 0)
                    + (startup ? 1 : 0)
                    + (special ? 1 : 0)
                    + (steamTurbine ? 2 : 0);
        }
    }

    private static Lines visibility(RecipeMap map, Recipe recipe) {
        boolean informational = map == MachineRecipeMaps.DidYouKnow;
        boolean cost = recipe.energyPerTick != 0;
        boolean startup = map == MachineRecipeMaps.Fusion;
        var power = RecipeCaptionVisibility.of(recipe.energyPerTick, map.combinePower, map.showVoltageAmperage);
        return new Lines(
                cost,
                power.usage(),
                cost && !informational && !CrucibleDisplayItems.isCrucible(map) && power.tier(),
                power.power() && !startup,
                !map.instantRecipes && !informational,
                startup,
                !startup && map.hasSpecialValueLabel() && recipe.specialValue != 0,
                map == FuelRecipeMaps.Turbine
                        && recipe.fluidInputs.length == 1
                        && recipe.fluidInputs[0].fluid() == GTFluids.stillFluid("Steam"));
    }

    public static java.util.List<Component> lines(RecipeMap map, Recipe recipe) {
        var lines = new java.util.ArrayList<Component>();
        var stats = RecipePowerStats.of(recipe, map.powerMultiplier);
        var visibility = visibility(map, recipe);
        if (visibility.cost()) {
            lines.add(Component.translatable(
                    stats.generating() ? "gt6ce.jei.gain" : "gt6ce.jei.costs",
                    stats.costs().toString(),
                    ENERGY_UNIT));
        }
        if (visibility.usage())
            lines.add(Component.translatable(
                    stats.generating() ? "gt6ce.jei.output" : "gt6ce.jei.usage",
                    stats.usage().toString(),
                    ENERGY_UNIT));
        if (visibility.tier())
            lines.add(Component.translatable("gt6ce.jei.tier", stats.tier().toString(), ENERGY_UNIT));
        if (visibility.power()) lines.add(Component.translatable("gt6ce.jei.power", stats.power()));
        // Instant maps (the crucibles) convert on contact, so a duration line would be a lie.
        if (visibility.time()) lines.add(Component.translatable("gt6ce.jei.time_" + stats.timeUnit(), stats.time()));
        if (visibility.startup()) lines.add(Component.translatable("gt6ce.fusion.startup", recipe.specialValue));
        else if (visibility.special())
            // GT6 NEI special value, e.g. the crucible's "Temperature: 1811 K".
            lines.add(Component.translatable(
                    "gt6ce.jei.special_value",
                    recipe.specialValue * map.specialValueMultiplier,
                    map.specialValueSuffix.trim()));
        if (visibility.steamTurbine()) {
            lines.add(Component.translatable("gt6ce.jei.turbine_fuel_table"));
            lines.add(Component.translatable("gt6ce.jei.turbine_condensate", SteamTurbineConversion.STEAM_PER_WATER));
        }
        return java.util.List.copyOf(lines);
    }

    public static void draw(GuiGraphics graphics, RecipeMap map, Recipe recipe) {
        draw(graphics, lines(map, recipe), 4, 86, 168);
    }

    public static void draw(GuiGraphics graphics, java.util.List<Component> lines, int x, int y, int width) {
        for (var line : lines) {
            caption(graphics, line, x, y, width);
            y += 12;
        }
    }

    private static void caption(GuiGraphics graphics, Component text, int x, int y, int width) {
        var font = net.minecraft.client.Minecraft.getInstance().font;
        float scale = Math.min(1f, (float) width / Math.max(1, font.width(text)));
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, 0, 0, 0x555555, false);
        graphics.pose().popPose();
    }
}
