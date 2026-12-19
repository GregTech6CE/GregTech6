package gregtech.compat.jade;

import net.minecraft.resources.ResourceLocation;

/** Shared Jade built-in provider identifiers across Jade 11 (1.20.1) and Jade 15 (1.21.1). */
final class JadeCompatIds {
    private JadeCompatIds() {}

//? if >=1.21.1 {
    /*static final ResourceLocation UNIVERSAL_ITEM_STORAGE = snownee.jade.api.JadeIds.UNIVERSAL_ITEM_STORAGE;
    static final ResourceLocation UNIVERSAL_FLUID_STORAGE = snownee.jade.api.JadeIds.UNIVERSAL_FLUID_STORAGE;
    static final ResourceLocation CORE_OBJECT_NAME = snownee.jade.api.JadeIds.CORE_OBJECT_NAME;
*///?} else {
    static final ResourceLocation UNIVERSAL_ITEM_STORAGE = snownee.jade.api.Identifiers.UNIVERSAL_ITEM_STORAGE;
    static final ResourceLocation UNIVERSAL_FLUID_STORAGE = snownee.jade.api.Identifiers.UNIVERSAL_FLUID_STORAGE;
    static final ResourceLocation CORE_OBJECT_NAME = snownee.jade.api.Identifiers.CORE_OBJECT_NAME;
//?}
}
