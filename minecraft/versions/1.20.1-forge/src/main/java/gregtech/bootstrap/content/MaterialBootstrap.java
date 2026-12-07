package gregtech.bootstrap.content;

import gregtech.bootstrap.InitializationStep;
import gregtech.engine.addon.AddonMaterials;
import gregtech.engine.material.GTMaterialRegistry;

public record MaterialBootstrap() implements InitializationStep {
    @Override
    public void run() {
        AddonMaterials.collectContributors();
        GTMaterialRegistry.init();
    }
}
