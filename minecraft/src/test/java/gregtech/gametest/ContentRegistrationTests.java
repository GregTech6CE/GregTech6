package gregtech.gametest;

import gregtech.bootstrap.ContentRegistration;
import gregtech.content.registry.ContentRegistrar;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}
import net.minecraft.world.item.Items;

/** Contracts of the content-family ledger and the post-SUBMIT seal. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ContentRegistrationTests {
    private static final String BATCH = "content_registration";
    /** Families whose content comes only from installed addons; zero is valid when none contributed. */
    private static final Set<String> ADDON_ONLY = Set.of("AddonSensorRegistration");

    private ContentRegistrationTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void ledgerIsUniqueAndEveryFamilyQueued(GameTestHelper helper) {
        var records = ContentRegistration.ledger();
        helper.assertTrue(!records.isEmpty(), "no content families were recorded");

        Set<String> names = new HashSet<>();
        for (var record : records)
            helper.assertTrue(names.add(record.name()), "duplicate content family: " + record.name());

        for (var record : records)
            helper.assertTrue(
                    record.queued() > 0 || mayBeEmptyAddonFamily(record.name()),
                    "content family queued nothing: " + record.name());

        Set<String> executedPlatform = new HashSet<>();
        for (var record : records)
            if (record.platform()) executedPlatform.add(record.name());
        helper.assertTrue(
                executedPlatform.equals(ContentRegistration.platformFamilies()),
                "platform families declared=" + ContentRegistration.platformFamilies() + " executed=" + executedPlatform);

        helper.succeed();
    }

    private static boolean mayBeEmptyAddonFamily(String name) {
        if (ADDON_ONLY.contains(name)) return true;
        return name.equals("GTMultiblocksAddonParts")
                && gregtech.engine.addon.AddonMachines.structureParts().isEmpty();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void sealedRegistrarRejectsLateContent(GameTestHelper helper) {
        try {
            ContentRegistrar.shared().item("gt6ce", "boot_seal_probe", () -> Items.AIR);
            helper.fail("content queued after SUBMIT");
        } catch (IllegalStateException expected) {
            helper.assertTrue(
                    expected.getMessage().contains("gt6ce:boot_seal_probe"),
                    "seal error does not name the rejected id: " + expected.getMessage());
        }
        helper.succeed();
    }
}
