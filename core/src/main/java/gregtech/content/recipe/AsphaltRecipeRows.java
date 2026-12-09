/* GregTech-6 Team, Loader_Recipes_Other; LGPL-3.0-or-later. */
package gregtech.content.recipe;

import java.util.*;

public final class AsphaltRecipeRows {
    private AsphaltRecipeRows() {}

    public static final Map<String, List<String>> STONES = Map.ofEntries(
            Map.entry("DyeGray", List.of("Stone", "Concrete", "Talc", "Shale", "Oilshale", "Chert")),
            Map.entry("DyeBlack", List.of("Basalt", "GraniteBlack", "Deepslate")),
            Map.entry("DyeWhite", List.of("Diorite", "Marble", "Calcite", "Endstone", "Livingrock")),
            Map.entry("DyeGray2", List.of("Slate")),
            Map.entry("DyeLightGray", List.of("Andesite", "Dacite")),
            Map.entry("DyeLightBlue", List.of("Blueschist")),
            Map.entry("DyeLime", List.of("Greenschist", "Prismarine")),
            Map.entry("DyeGreen", List.of("PrismarineDark")),
            Map.entry("DyeOrange", List.of("Limestone")),
            Map.entry("DyeYellow", List.of("Komatiite")),
            Map.entry("DyePink", List.of("Quartzite")),
            Map.entry("DyeBrown", List.of("Kimberlite")),
            Map.entry("DyeRed", List.of("MarsSand", "Netherrack", "GraniteRed", "Granite")));
}
