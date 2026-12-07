/* SPDX-License-Identifier: LGPL-3.0-or-later */
/* Copyright (c) 2026 GregTech-6 Team */
package gregtech.content.recipe;

import gregtech.api.material.GTValues;
import gregtech.content.data.GregTechConstants;
import gregtech.engine.machine.crucible.CrucibleMath;
import java.util.List;

/**
 * Original GT6 Loader_Fuels fluidized-bed fuel list and form matrix.
 * Burn time and ash residue are read from each material's canonical {@code MaterialProcessKeys.FUEL} rule.
 */
public final class OriginalFluidBedFuelRows {
    private OriginalFluidBedFuelRows() {}

    public record Form(String prefix, long materialAmount, int calcite) {}

    private static final long U = GTValues.U;

    public static final List<String> FUELS =
            List.of("Charcoal", "Coal", "CoalCoke", "Lignite", "LigniteCoke", "PetroleumCoke", "Peat");

    public static final List<Form> FORMS = List.of(
            new Form("blockDust", U * 9, 648),
            new Form("dust", U, 72),
            new Form("dustSmall", U / 4, 18),
            new Form("dustTiny", U / 9, 8),
            new Form("dustDiv72", U / 72, 1));

    /** Original negative-one EU/t recipes encode the whole charge in their duration. */
    public static long heatUnits(long furnaceBurnTime, Form form) {
        long unitHeat = furnaceBurnTime * 3 * GregTechConstants.EU_PER_FURNACE_TICK;
        return CrucibleMath.units(unitHeat, U, form.materialAmount(), false);
    }

    /** Original OM.dust chooses the actual representable dust stack after this calculation. */
    public static long ashUnits(long ashAmount, Form form) {
        return CrucibleMath.units(ashAmount, U * 2, form.materialAmount(), false);
    }
}
