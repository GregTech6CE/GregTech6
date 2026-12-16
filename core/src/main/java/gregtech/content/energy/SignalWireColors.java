package gregtech.content.energy;

import gregtech.api.material.GTMaterial;

/** Signal-wire base tints; native alpha stays in their renderers. */
public final class SignalWireColors {
    private SignalWireColors() {}

    public static int tint(GTMaterial material, int layer) {
        return layer == 0 ? material.getColor() : layer == 1 ? 0x604040 : 0xFFFFFF;
    }
}
