package gregtech.content.recipe;

import gregtech.api.material.*;
import gregtech.content.data.*;
import gregtech.content.material.LensRoles.Color;
import gregtech.content.material.Materials;
import gregtech.content.registry.*;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.*;
import java.util.*;
import net.minecraft.world.item.ItemStack;

/** GT6 MultiItemTechnological circuit progression and Loader_Recipes_Other crystal growth.
 * Native source material groups and lens roles are used; external integrations remain separate work.
 */
public final class ElectronicsRecipes {
    public static final String[] TIERS = {"basic", "good", "advanced", "elite", "master", "ultimate"};

    private record CircuitCrystal(String name, GTMaterial group, List<String> variants) {}

    private static List<CircuitCrystal> circuitCrystals() {
        return List.of(
                new CircuitCrystal(
                        "Diamond",
                        MaterialGroups.Diamond,
                        List.of(
                                "Diamond",
                                "BlueDiamond",
                                "GreenDiamond",
                                "RedDiamond",
                                "YellowDiamond",
                                "PinkDiamond",
                                "DiamondIndustrial",
                                "ManaDiamond",
                                "Diamantine")),
                new CircuitCrystal(
                        "Emerald",
                        MaterialGroups.Emerald,
                        List.of(
                                "Emerald",
                                "Aquamarine",
                                "Morganite",
                                "Heliodor",
                                "Goshenite",
                                "Bixbite",
                                "Maxixe",
                                "Emeradic")),
                new CircuitCrystal(
                        "Sapphire",
                        MaterialGroups.Sapphire,
                        List.of(
                                "Sapphire",
                                "BlueSapphire",
                                "GreenSapphire",
                                "PurpleSapphire",
                                "YellowSapphire",
                                "OrangeSapphire")),
                new CircuitCrystal("Ruby", null, List.of("Ruby")));
    }

    /** Original reversing targets for the gem families accepted by the engraver. */
    public static Map<GTMaterial, GTMaterial> circuitCrystalRecoveryMaterials() {
        var result = new HashMap<GTMaterial, GTMaterial>();
        for (var family : circuitCrystals()) {
            var target = GTMaterialRegistry.get(family.name());
            for (var gem : circuitGems(family)) result.put(gem, target);
        }
        return result;
    }

    private static final List<Recipe> REGISTERED = new ArrayList<>();

    private ElectronicsRecipes() {}

    public static List<Recipe> recipes() {
        return Collections.unmodifiableList(REGISTERED);
    }

    public static int register() {
        if (!REGISTERED.isEmpty()) throw new IllegalStateException("Electronics recipes registered twice");
        for (String quartz : new String[] {"NetherQuartz", "CertusQuartz", "MilkyQuartz"})
            press(
                    64,
                    tech("circuit_plate", 1),
                    mat(MaterialPrefix.plate, "Plastic", 1),
                    mat(MaterialPrefix.dust, quartz, 1));
        String[] conductors = {"Copper", "Gold", "Platinum"};
        String[] wiring = {"circuit_wiring_copper", "circuit_wire_gold", "circuit_wire_platinum"};
        for (int i = 0; i < 3; i++) {
            if (i == 0) {
                var copper = new LinkedHashSet<GTMaterial>();
                copper.add(Materials.Copper);
                copper.addAll(MaterialGroups.members(MaterialGroups.Cu));
                for (var material : copper)
                    if (material != null && material.isValid()) engrave(wiring[i], material.getName());
            } else engrave(wiring[i], conductors[i]);
            press(
                    64,
                    tech("circuit_plate_" + conductors[i].toLowerCase(Locale.ROOT), 1),
                    tech("circuit_plate", 1),
                    tech(wiring[i], 1));
        }
        for (String semiconductor : new String[] {"Silicon", "Germanium", "RedstoneAlloy"}) {
            var crystal = mat(MaterialPrefix.plateGemTiny, semiconductor, 1);
            press(
                    16,
                    tech("circuit_part_basic", 1),
                    mat(MaterialPrefix.wireFine, "Copper", 1),
                    mat(MaterialPrefix.dustTiny, "Redstone", 1),
                    crystal);
            press(
                    16,
                    tech("circuit_part_basic", 9),
                    mat(MaterialPrefix.wireFine, "Copper", 9),
                    mat(MaterialPrefix.dust, "Redstone", 1),
                    mat(MaterialPrefix.plateGemTiny, semiconductor, 9));
            for (String redWire : new String[] {"Signalum", "RedAlloy"})
                press(
                        16,
                        tech("circuit_part_good", 1),
                        mat(MaterialPrefix.wireFine, "Copper", 1),
                        mat(MaterialPrefix.wireFine, redWire, 1),
                        crystal.copy());
            boolean alloy = semiconductor.equals("RedstoneAlloy");
            press(
                    16,
                    tech("circuit_part_" + (alloy ? "elite" : "advanced"), 1),
                    mat(MaterialPrefix.wireFine, "Gold", 1),
                    mat(MaterialPrefix.wireFine, "Signalum", 1),
                    crystal.copy());
            press(
                    16,
                    tech("circuit_part_" + (alloy ? "ultimate" : "master"), 1),
                    mat(MaterialPrefix.wireFine, "Platinum", 1),
                    mat(MaterialPrefix.wireFine, "Signalum", 1),
                    crystal.copy());
        }
        for (int metal = 0; metal < 3; metal++)
            for (int tier = 0; tier < 6; tier++) {
                int capped = Math.min(tier, metal * 2 + 1);
                press(
                        64,
                        tech("circuit_board_" + TIERS[capped], 1),
                        tech("circuit_plate_" + conductors[metal].toLowerCase(Locale.ROOT), 1),
                        tech("circuit_part_" + TIERS[tier], 4));
            }
        String[] solders = {"Lead", "Tin", "SolderingAlloy"};
        int[][] results = {{0, 0, 0, 1, 2, 3}, {0, 1, 1, 2, 3, 4}, {0, 1, 2, 3, 4, 5}};
        for (int solder = 0; solder < 3; solder++)
            for (int tier = 0; tier < 6; tier++)
                add(
                        MachineRecipeMaps.Bath,
                        new Recipe(
                                new ItemStack[] {tech("circuit_board_" + TIERS[tier], 1)},
                                new ItemStack[] {tech("circuit_" + TIERS[results[solder][tier]], 1)},
                                null,
                                new FluidAmount[] {fluid("GenMolten_", solders[solder], 72)},
                                null,
                                64,
                                0,
                                0));
        for (String crystal : new String[] {"Silicon", "Germanium", "RedstoneAlloy", "NikolineAlloy"})
            for (String gas : new String[] {"Helium", "Neon", "Argon", "Krypton", "Xenon", "Radon"})
                for (int batch : new int[] {1, 9})
                    add(
                            MachineRecipeMaps.CrystallisationCrucible,
                            new Recipe(
                                    new ItemStack[] {
                                        mat(batch == 1 ? MaterialPrefix.dustTiny : MaterialPrefix.dust, crystal, 1)
                                    },
                                    new ItemStack[] {mat(MaterialPrefix.bouleGt, crystal, batch)},
                                    null,
                                    new FluidAmount[] {
                                        fluid("GenGas_", gas, 1000 * batch), fluid("GenMolten_", crystal, 560 * batch)
                                    },
                                    null,
                                    72000L * batch,
                                    16,
                                    0));
        sapphireBoules();
        REGISTERED.addAll(PolarizerMaterialRecipes.register());

        // GT6 MultiItemTechnological + — the magical/enderium/signalum branch of the
        // circuit chain. The rows above cover GT6's copper/gold/platinum ladder; these were the items the
        // port registered with no way to make them (see docs/items-without-recipes.json).
        String[] magicWires = {"Thaumium", "Manasteel", "Netherite"};
        for (String wire : magicWires) engrave("circuit_wire_magic", wire);
        engrave("circuit_wire_enderium", "Enderium");
        engrave("circuit_wire_signalum", "Signalum");

        press(64, tech("circuit_plate_magic", 1), tech("circuit_plate", 1), tech("circuit_wire_magic", 1));
        press(64, tech("circuit_plate_enderium", 1), tech("circuit_plate", 1), tech("circuit_wire_enderium", 1));
        press(64, tech("circuit_plate_signalum", 1), tech("circuit_plate", 1), tech("circuit_wire_signalum", 1));

        for (String semiconductor : new String[] {"Silicon", "Germanium", "RedstoneAlloy"}) {
            var crystal = mat(MaterialPrefix.plateGemTiny, semiconductor, 1);
            for (String wire : magicWires)
                press(
                        16,
                        tech("circuit_part_magic", 1),
                        mat(MaterialPrefix.wireFine, wire, 1),
                        mat(MaterialPrefix.wireFine, "Signalum", 1),
                        crystal.copy());
            press(
                    16,
                    tech("circuit_part_enderium", 1),
                    mat(MaterialPrefix.wireFine, "Enderium", 1),
                    mat(MaterialPrefix.wireFine, "Signalum", 1),
                    crystal.copy());
            press(
                    16,
                    tech("circuit_part_signalum", 1),
                    mat(MaterialPrefix.wireFine, "Signalum", 1),
                    mat(MaterialPrefix.dustTiny, "Redstone", 1),
                    crystal.copy());
            press(
                    16,
                    tech("circuit_part_signalum", 9),
                    mat(MaterialPrefix.wireFine, "Signalum", 9),
                    mat(MaterialPrefix.dust, "Redstone", 1),
                    mat(MaterialPrefix.plateGemTiny, semiconductor, 9));
        }

        press(64, tech("circuit_board_magic", 1), tech("circuit_plate_magic", 1), tech("circuit_part_magic", 4));
        press(
                64,
                tech("circuit_board_enderium", 1),
                tech("circuit_plate_enderium", 1),
                tech("circuit_part_enderium", 4));
        press(
                64,
                tech("circuit_board_signalum", 1),
                tech("circuit_plate_signalum", 1),
                tech("circuit_part_signalum", 4));

        bath("circuit_board_magic", "circuit_magic", "SolderingAlloy");
        bath("circuit_board_enderium", "circuit_enderium", "SolderingAlloy");
        for (String solder : new String[] {"Lead", "Tin", "SolderingAlloy"})
            bath("circuit_board_signalum", "circuit_signalum", solder);

        // GT6 Loader_Recipes_Other + MultiItemTechnological — the crystal branch:
        // a gem plate is engraved into a crystal circuit, the socket is crafted from a platinum circuit
        // plate, two ultimate circuits and two helium-neon laser emitters, and the Press turns
        // socket + circuit into a processor.
        // MT diamond/emerald/sapphire factories and ANY.init.
        // Keep explicit native factory members: not all port ANY groups carry their original registrations.
        for (var crystal : circuitCrystals()) crystal(crystal);
        for (String gem : new String[] {"Diamond", "Ruby", "Emerald", "Sapphire"}) {
            press(
                    16,
                    tech("crystal_processor_" + gem.toLowerCase(Locale.ROOT), 1),
                    tech("crystal_processor_socket", 1),
                    tech("crystal_circuit_" + gem.toLowerCase(Locale.ROOT), 1));
        }
        return REGISTERED.size();
    }

    /** GT6 Loader_Recipes_Other: seven sapphire-family boules, six inert gases. */
    private static void sapphireBoules() {
        GTMaterial[] dopants = {
            Materials.Magnesium,
            Materials.Titanium,
            Materials.Copper,
            Materials.Iron,
            Materials.Vanadium,
            Materials.Chromium
        };
        GTMaterial[] crystals = {
            Materials.GreenSapphire,
            Materials.YellowSapphire,
            Materials.OrangeSapphire,
            Materials.BlueSapphire,
            Materials.PurpleSapphire,
            Materials.Ruby
        };
        for (String gas : new String[] {"Helium", "Neon", "Argon", "Krypton", "Xenon", "Radon"}) {
            sapphireBoule(gas, Materials.Alumina, MaterialPrefix.dustTiny, 1, Materials.Sapphire, 1, 1000, 1624, 18000);
            sapphireBoule(gas, Materials.Alumina, MaterialPrefix.dust, 1, Materials.Sapphire, 9, 9000, 14616, 156000);
            for (int i = 0; i < dopants.length; i++) {
                sapphireBoule(gas, dopants[i], MaterialPrefix.dustTiny, 6, crystals[i], 1, 1000, 1680, 18000);
                sapphireBoule(gas, dopants[i], MaterialPrefix.dust, 2, crystals[i], 3, 3000, 5040, 52000);
            }
        }
    }

    private static void sapphireBoule(
            String gas,
            GTMaterial seed,
            MaterialPrefix prefix,
            int seedCount,
            GTMaterial crystal,
            int outputCount,
            int gasAmount,
            int aluminaAmount,
            long ticks) {
        GTMaterial seedMaterial = sapphireMaterial(seed), crystalMaterial = sapphireMaterial(crystal);
        if (seedMaterial == null || crystalMaterial == null) return;
        ItemStack input = GTItems.getStack(prefix, seedMaterial, seedCount);
        ItemStack output = GTItems.getStack(MaterialPrefix.bouleGt, crystalMaterial, outputCount);
        FluidAmount atmosphere = GTFluids.amount("GenGas_" + gas, gasAmount);
        FluidAmount alumina = GTFluids.amount("GenMolten_Alumina", aluminaAmount);
        if (input.isEmpty() || output.isEmpty() || atmosphere.isEmpty() || alumina.isEmpty()) return;
        Recipe recipe = new Recipe(
                new ItemStack[] {input},
                new ItemStack[] {output},
                null,
                new FluidAmount[] {atmosphere, alumina},
                null,
                ticks,
                256,
                0);
        if (MachineRecipeMaps.CrystallisationCrucible.addRecipe(recipe) == recipe) REGISTERED.add(recipe);
    }

    private static GTMaterial sapphireMaterial(GTMaterial expected) {
        return expected != null && expected.isValid() ? expected.resolve() : null;
    }

    /**
     * GT6 {@code Loader_Recipes_Other}: the Laser Engraver burns a gem plate into a crystal
     * circuit with a lens as the (unconsumed) catalyst. GT6 loops over every material that re-registers
     * to the gem group ({@code ANY.Diamond.mToThis} and friends); the port names those materials
     * directly and adds the group's re-registrations on top.
     */
    private static Set<GTMaterial> circuitGems(CircuitCrystal crystal) {
        var gems = new LinkedHashSet<GTMaterial>();
        for (String name : crystal.variants()) {
            var material = GTMaterialRegistry.get(name);
            if (material != null && material.isValid()) gems.add(material.resolve());
        }
        if (crystal.group() != null) {
            var resolved = crystal.group().resolve();
            if (resolved.isValid()) gems.add(resolved);
            gems.addAll(MaterialGroups.members(crystal.group()));
        }
        if (crystal.group() == MaterialGroups.Sapphire) gems.remove(Materials.Ruby.resolve());
        return gems;
    }

    private static void crystal(CircuitCrystal crystal) {
        String circuit = "crystal_circuit_" + crystal.name().toLowerCase(Locale.ROOT);
        for (var gem : circuitGems(crystal)) {
            ItemStack plate = GTItems.getStack(MaterialPrefix.plateGem, gem, 1);
            if (plate.isEmpty()) continue;
            for (var lens : SourceLensRecipeItems.lenses(Color.GREEN))
                add(
                        MachineRecipeMaps.LaserEngraver,
                        new Recipe(
                                        new ItemStack[] {plate.copy(), lens},
                                        new ItemStack[] {tech(circuit, 1)},
                                        null,
                                        null,
                                        null,
                                        64,
                                        256,
                                        0)
                                .withCatalystInputs(1));
        }
    }

    /** GT6 {@code Loader_Recipes_Other}: four foils and a lens engrave a circuit wire. */
    private static void engrave(String wire, String foilMaterial) {
        var foil = GTItems.getStack(MaterialPrefix.foil, GTMaterialRegistry.get(foilMaterial), 4);
        if (foil.isEmpty()) return;
        for (var lens : SourceLensRecipeItems.lenses(Color.RED))
            add(
                    MachineRecipeMaps.LaserEngraver,
                    new Recipe(
                                    new ItemStack[] {foil.copy(), lens},
                                    new ItemStack[] {tech(wire, 1)},
                                    null,
                                    null,
                                    null,
                                    64,
                                    16,
                                    0)
                            .withCatalystInputs(1));
    }

    /** GT6 {@code MultiItemTechnological}: soldering a circuit board into a finished circuit. */
    private static void bath(String board, String circuit, String solder) {
        add(
                MachineRecipeMaps.Bath,
                new Recipe(
                        new ItemStack[] {tech(board, 1)},
                        new ItemStack[] {tech(circuit, 1)},
                        null,
                        new FluidAmount[] {fluid("GenMolten_", solder, 72)},
                        null,
                        64,
                        0,
                        0));
    }

    private static void press(long ticks, ItemStack output, ItemStack... inputs) {
        add(MachineRecipeMaps.Press, new Recipe(inputs, new ItemStack[] {output}, null, null, null, ticks, 16, 0));
    }

    private static void add(RecipeMap map, Recipe recipe) {
        if (map.addRecipe(recipe) == null) throw new IllegalStateException("Rejected electronics recipe in " + map);
        REGISTERED.add(recipe);
    }

    private static ItemStack tech(String id, int count) {
        var item = GTTechnological.get(id);
        if (item == null) throw new IllegalStateException("Missing electronics item: " + id);
        return new ItemStack(item, count);
    }

    private static ItemStack mat(MaterialPrefix prefix, String material, int count) {
        var stack = GTItems.getStack(prefix, GTMaterialRegistry.get(material), count);
        if (stack.isEmpty())
            throw new IllegalStateException("Missing electronics material: " + prefix.getName() + "/" + material);
        return stack;
    }

    private static FluidAmount fluid(String prefix, String material, int amount) {
        var fluid = GTFluids.still(prefix + GTMaterialRegistry.get(material).getName());
        if (fluid == null || !GTFluids.isPresent(fluid))
            throw new IllegalStateException("Missing electronics fluid: " + prefix + material);
        return FluidAmount.of(fluid.get(), amount);
    }
}
