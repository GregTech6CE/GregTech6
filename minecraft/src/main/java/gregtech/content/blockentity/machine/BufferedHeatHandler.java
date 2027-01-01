package gregtech.content.blockentity.machine;

import gregtech.api.machine.HeatHandler;
import gregtech.content.data.GregTechConstants;

/** Signed HU access for machines whose buffer does not model a tile temperature. */
interface BufferedHeatHandler extends HeatHandler {
    @Override
    default long temperatureK() {
        return GregTechConstants.DEF_ENV_TEMP;
    }
}
