package gregtech.gametest;

import java.lang.annotation.ElementType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
//? if >=1.21.1 {
/*import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.modscan.ModAnnotation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.loading.moddiscovery.ModAnnotation;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * The MOD bus may only auto-subscribe the classes that do not take part in startup ordering.
 * Every other startup listener is attached explicitly by the orchestrator or a platform adapter.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ModBusSubscriberTests {
    private ModBusSubscriberTests() {}

    @GameTest(template = "test_empty", timeoutTicks = 200)
    public static void modBusSubscribersMatchTheWhitelist(GameTestHelper helper) {
        var modFile = ModList.get().getModFileById("gt6ce");
        helper.assertTrue(modFile != null, "the gt6ce mod file is not available");
        var scan = modFile.getFile().getScanResult();

        Set<String> actual = new TreeSet<>();
        for (var data : scan.getAnnotations()) {
            if (data.targetType() != ElementType.TYPE) continue;
            if (!data.annotationType().getClassName().equals(EventBusSubscriber.class.getName())) continue;
            Map<String, Object> attributes = data.annotationData();
            if (!"MOD".equals(enumName(attributes.get("bus")))) continue;
            if (attributes.get("value") instanceof List<?> dists
                    && dists.size() == 1
                    && "CLIENT".equals(enumName(dists.get(0)))) continue;
            actual.add(data.clazz().getClassName());
        }

        Set<String> expected = whitelist();
        helper.assertTrue(
                actual.equals(expected),
                "MOD bus subscribers changed; expected " + expected + " but found " + actual);
        helper.succeed();
    }

    //? if >=1.21.1 {
    /*private static String enumName(Object value) {
        return value instanceof ModAnnotation.EnumHolder holder ? holder.value() : null;
    }
    *///?} else {
    private static String enumName(Object value) {
        return value instanceof ModAnnotation.EnumHolder holder ? holder.getValue() : null;
    }
    //?}

    private static Set<String> whitelist() {
        Set<String> names = new TreeSet<>();
        names.add("gregtech.ConfigFileFormatting");
        names.add("gregtech.bootstrap.registration.CreativeTabBootstrap");
        names.add("gregtech.content.data.BlockLootPack");
        names.add("gregtech.content.data.MaterialTagPack");
        names.add("gregtech.content.data.RecipePublishing");
        //? if >=1.21.1 {
        /*names.add("gregtech.platform.neoforge.registry.LegacyWaterAliases");
        names.add("gregtech.platform.neoforge.registry.RetiredStoneAliases");
        *///?}
        return names;
    }
}
